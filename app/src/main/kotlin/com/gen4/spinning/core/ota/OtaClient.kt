package com.gen4.spinning.core.ota

import com.gen4.spinning.core.bt.BtLink
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import kotlin.concurrent.thread

class OtaException(message: String) : IOException(message)

data class BoardInfo(
    val appState: Int, val machine: String, val hwRev: Int,
    val version: Int, val maxImage: Int, val maxChunk: Int,
) {
    val hasValidFirmware: Boolean get() = appState == 1
}

/**
 * Talks to the mainboard bootloader over an already connected serial link. All calls block.
 * One request is outstanding at a time and is repeated until answered, so lost bytes only cost time.
 */
class OtaClient(private val link: BtLink) {

    private class Reply(val type: Int, val seq: Int, val payload: ByteArray)

    private val replies = LinkedBlockingQueue<Reply>()
    @Volatile private var linkLost = false

    /** True once the board has erased its old firmware: from then on it stays in update mode until an update succeeds. */
    @Volatile var boardErased = false
        private set
    private var seq = 0

    init { thread(isDaemon = true, name = "ota-rx") { readLoop() } }

    fun hello(): BoardInfo {
        val r = ask(HELLO, ByteArray(0), timeoutMs = 1_500, tries = 5, checkStatus = false)
            ?: throw OtaException("The board is not in update mode. Switch the machine off, hold RED, switch it on, and keep holding until the amber lamp blinks.")
        if (r.size < 27 || r[1].toInt() != PROTOCOL) throw OtaException("This board needs a newer version of the app")
        val b = ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN)
        return BoardInfo(
            appState = r[2].toInt(),
            machine = String(r, 5, 8, Charsets.US_ASCII).trimEnd('\u0000'),
            hwRev = b.getInt(13), version = b.getInt(17), maxImage = b.getInt(21),
            maxChunk = b.getShort(25).toInt(),
        )
    }

    /** Installs [pkg]. [onProgress] gets 0..1. On return the board has checked and accepted the firmware. */
    fun install(pkg: FirmwarePackage, onProgress: (Float) -> Unit) {
        val board = hello()
        if (pkg.machine != board.machine) throw OtaException("This firmware is for ${pkg.machine}, but the board is ${board.machine}")
        if (pkg.hwRev != board.hwRev) throw OtaException("This firmware does not fit this board version")
        if (pkg.image.size > board.maxImage) throw OtaException("The firmware is too big for this board")

        need(ask(BEGIN, pkg.header, timeoutMs = 15_000, tries = 2))
        boardErased = true
        val chunk = board.maxChunk
        var offset = 0
        var stuck = 0
        while (offset < pkg.image.size) {
            val end = minOf(offset + chunk, pkg.image.size)
            val body = ByteBuffer.allocate(4 + end - offset).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(offset).put(pkg.image, offset, end - offset).array()
            val r = need(ask(DATA, body, timeoutMs = 3_000, tries = 6, checkStatus = false))
            if (r[0].toInt() != OK && r[0].toInt() != BAD_OFFSET) fail(DATA, r[0].toInt())
            // The board says what it needs next, so both sides always agree on the position.
            val next = if (r.size >= 5) ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN).getInt(1) else -1
            if (next !in 0..pkg.image.size || next % 8 != 0 && next != pkg.image.size) throw OtaException("Unexpected answer from the board")
            stuck = if (next > offset) 0 else stuck + 1
            if (stuck > 5) throw OtaException("The board stopped accepting data")
            offset = next
            onProgress(offset.toFloat() / pkg.image.size)
        }
        need(ask(END, ByteArray(0), timeoutMs = 10_000, tries = 3))
    }

    /** Starts the installed firmware. The link may drop when the board restarts, so no answer is also fine. */
    fun restartBoard() {
        try { ask(BOOT, ByteArray(0), timeoutMs = 3_000, tries = 1) } catch (e: OtaException) { if (!linkLost) throw e }
    }

    private fun need(r: ByteArray?): ByteArray = r ?: throw OtaException("The board stopped answering. Move closer and try again.")

    private fun ask(type: Int, payload: ByteArray, timeoutMs: Long, tries: Int, checkStatus: Boolean = true): ByteArray? {
        repeat(tries) {
            seq = (seq + 1) and 0xFF
            try {
                link.output.write(frame(type, seq, payload))
                link.output.flush()
            } catch (e: IOException) { linkLost = true }
            val deadline = System.nanoTime() + timeoutMs * 1_000_000
            while (true) {
                if (linkLost) throw OtaException("Bluetooth connection lost. Stay near the machine and try again.")
                val left = deadline - System.nanoTime()
                if (left <= 0) break
                val r = replies.poll(minOf(left, 200_000_000L), TimeUnit.NANOSECONDS) ?: continue
                if (r.type != (type or 0x80) || r.seq != seq || r.payload.isEmpty()) continue   // late answer to an earlier try
                if (checkStatus && r.payload[0].toInt() != OK) fail(type, r.payload[0].toInt())
                return r.payload
            }
        }
        return null
    }

    private fun fail(type: Int, status: Int): Nothing = throw OtaException(
        when (status) {
            2 -> if (type == BEGIN) "This board is not prepared for Bluetooth updates. Program the factory file once with ST-Link."
                 else "The board restarted during the update. Try again."
            3 -> "This firmware file does not fit this board"
            4 -> "This firmware is for a different machine"
            5 -> "This firmware does not fit this board version"
            6 -> "The firmware is too big for this board"
            7 -> "The board refused this file: it is not signed by GEN4"
            8 -> "The board could not write its memory. Try again; if it repeats, the board needs service."
            BAD_OFFSET, 10 -> "The firmware arrived damaged. Try again."
            else -> "The board refused the update (code $status)"
        }
    )

    private fun readLoop() {
        val buf = ByteArray(512)
        var pending = ByteArray(0)
        try {
            while (true) {
                val n = link.input.read(buf)
                if (n < 0) break
                pending = extract(pending + buf.copyOf(n))
            }
        } catch (_: IOException) { /* closed or lost */ }
        linkLost = true
    }

    /** Queues every complete reply in [data] and returns the unfinished rest. Text from the Bluetooth module is skipped. */
    private fun extract(data: ByteArray): ByteArray {
        var i = 0
        while (i < data.size) {
            if (data[i] != 0xA5.toByte()) { i++; continue }
            if (i + 1 < data.size && data[i + 1] != 0x5A.toByte()) { i++; continue }
            if (data.size - i < 6) break
            val len = (data[i + 4].toInt() and 255) or (data[i + 5].toInt() and 255 shl 8)
            if (len > MAX_REPLY) { i++; continue }
            if (data.size - i < 10 + len) break
            val crc = ByteBuffer.wrap(data, i + 6 + len, 4).order(ByteOrder.LITTLE_ENDIAN).getInt()
            if (crc32(data, i + 2, 4 + len) != crc) { i++; continue }
            replies.put(Reply(data[i + 2].toInt() and 255, data[i + 3].toInt() and 255, data.copyOfRange(i + 6, i + 6 + len)))
            i += 10 + len
        }
        return data.copyOfRange(i, data.size)
    }

    private fun frame(type: Int, seq: Int, payload: ByteArray): ByteArray {
        val b = ByteBuffer.allocate(10 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0xA5.toByte()).put(0x5A.toByte()).put(type.toByte()).put(seq.toByte()).putShort(payload.size.toShort()).put(payload)
        b.putInt(crc32(b.array(), 2, 4 + payload.size))
        return b.array()
    }

    private fun crc32(data: ByteArray, from: Int, count: Int): Int = CRC32().apply { update(data, from, count) }.value.toInt()

    private companion object {
        const val HELLO = 1; const val BEGIN = 2; const val DATA = 3; const val END = 4; const val BOOT = 5
        const val OK = 0; const val BAD_OFFSET = 9
        const val PROTOCOL = 1
        const val MAX_REPLY = 54
    }
}
