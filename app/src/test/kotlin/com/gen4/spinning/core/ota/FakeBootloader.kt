package com.gen4.spinning.core.ota

import com.gen4.spinning.core.bt.BtLink
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.zip.CRC32

private fun le(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)

/** A .g4fw file like tools/gen4_ota.py makes, with an empty signature. */
fun firmwareFile(image: ByteArray, machine: String = "DF", hw: Int = 1, version: Int = 0x080001): ByteArray =
    le(128 + image.size).apply {
        put("G4FW".toByteArray()).putShort(1).putShort(0).put(machine.toByteArray().copyOf(8))
        putInt(hw).putInt(0x08004000).putInt(image.size).putInt(version)
        put(MessageDigest.getInstance("SHA-256").digest(image))
        position(128)
        put(image)
    }.array()

fun testImage(size: Int) = ByteArray(size) { (it * 31 + it / 256).toByte() }

/** Answers like bootloader/src/main.c. [answer] may replace a reply, or return null to lose it. */
class FakeBootloader(
    private val machine: String = "DF",
    private val dropLinkOnBoot: Boolean = false,
    private val answer: (type: Int, count: Int, reply: ByteArray) -> ByteArray? = { _, _, r -> r },
) : BtLink {
    val flash = ByteArrayOutputStream()
    val commands = CopyOnWriteArrayList<Int>()
    @Volatile var closed = false
    private var size = 0
    private val toApp = LinkedBlockingQueue<ByteArray>()

    override fun connect() {}
    override fun close() { closed = true; toApp.put(ByteArray(0)) }

    override val output = object : OutputStream() {
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed) throw IOException("Broken pipe")
            handle(b.copyOfRange(off, off + len))
        }
    }
    override val input = object : InputStream() {
        private var rest = ByteArray(0)
        override fun read(): Int = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (rest.isEmpty()) rest = toApp.take()
            if (closed) throw IOException("bt socket closed, read return: -1")
            val n = minOf(7, len, rest.size)            // small pieces, as Bluetooth delivers them
            rest.copyInto(b, off, 0, n)
            rest = rest.copyOfRange(n, rest.size)
            return n
        }
    }

    private fun handle(f: ByteArray) {
        val b = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN)
        check(f[0] == 0xA5.toByte() && f[1] == 0x5A.toByte() && b.getShort(4).toInt() == f.size - 10)
        check(b.getInt(f.size - 4) == crc(f, f.size - 6))
        val type = f[2].toInt()
        commands += type
        if (type == 5 && dropLinkOnBoot) { close(); return }
        val p = f.copyOfRange(6, f.size - 4)
        val reply = when (type) {
            1 -> le(27).put(0).put(1).put(1).putShort(0x0100).put(machine.toByteArray().copyOf(8))
                .putInt(1).putInt(0x080000).putInt(112_640).putShort(512).array()
            2 -> { size = ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN).getInt(24); flash.reset(); byteArrayOf(0) }
            3 -> {
                val off = ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN).getInt()
                val n = p.size - 4
                val status = when {
                    off + n == flash.size() -> 0
                    off != flash.size() -> 9
                    else -> { flash.write(p, 4, n); 0 }
                }
                le(5).put(status.toByte()).putInt(flash.size()).array()
            }
            4 -> byteArrayOf(if (flash.size() == size) 0 else 9)
            else -> byteArrayOf(0)
        }
        val r = answer(type, commands.count { it == type }, reply) ?: return
        val out = le(10 + r.size).put(0xA5.toByte()).put(0x5A.toByte()).put((type or 0x80).toByte()).put(f[3]).putShort(r.size.toShort()).put(r)
        out.putInt(crc(out.array(), 4 + r.size))
        toApp.put("\r\n+CONNECTED\r\n".toByteArray() + out.array())
    }

    private fun crc(d: ByteArray, count: Int) = CRC32().apply { update(d, 2, count) }.value.toInt()
}
