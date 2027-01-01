package com.gen4.spinning.core.ota

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** A signed .g4fw file: 128-byte header, then the image. The board checks the signature; the app only
 *  checks that the file is complete and is meant for this machine, to give a clear message early. */
class FirmwarePackage private constructor(
    val header: ByteArray,
    val image: ByteArray,
    val machine: String,
    val hwRev: Int,
    val version: Int,
) {
    val versionText: String get() = versionText(version)

    companion object {
        const val HEADER_SIZE = 128
        private const val MAX_IMAGE = 112_640
        const val MAX_FILE = HEADER_SIZE + MAX_IMAGE

        fun parse(data: ByteArray): FirmwarePackage {
            require(data.size > HEADER_SIZE && String(data, 0, 4, Charsets.US_ASCII) == "G4FW") { "This is not a GEN4 firmware file" }
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val size = b.getInt(24)
            require(size in 1..MAX_IMAGE && data.size == HEADER_SIZE + size) { "The firmware file is incomplete" }
            val image = data.copyOfRange(HEADER_SIZE, data.size)
            val sha = MessageDigest.getInstance("SHA-256").digest(image)
            require(sha.contentEquals(data.copyOfRange(32, 64))) { "The firmware file is damaged" }
            return FirmwarePackage(
                header = data.copyOfRange(0, HEADER_SIZE),
                image = image,
                machine = String(data, 8, 8, Charsets.US_ASCII).trimEnd('\u0000'),
                hwRev = b.getInt(16),
                version = b.getInt(28),
            )
        }

        fun versionText(v: Int): String = "${v shr 16}.${v shr 8 and 255}.${v and 255}"
    }
}

/** The whole stream, or null when it is longer than [max]: a wrongly picked video must not fill the memory. */
fun InputStream.readUpTo(max: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > max) return null
    }
}
