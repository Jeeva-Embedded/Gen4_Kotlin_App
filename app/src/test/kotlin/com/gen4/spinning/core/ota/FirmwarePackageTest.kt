package com.gen4.spinning.core.ota

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.InputStream

class FirmwarePackageTest {
    private val file = firmwareFile(testImage(4_096), version = 0x080102)

    private fun refusal(data: ByteArray) = assertThrows(IllegalArgumentException::class.java) { FirmwarePackage.parse(data) }.message

    @Test fun `reads machine, hardware and version`() {
        val p = FirmwarePackage.parse(file)
        assertEquals(listOf("DF", 1, "8.1.2", 4_096), listOf(p.machine, p.hwRev, p.versionText, p.image.size))
    }

    @Test fun `refuses wrong, cut and damaged files`() {
        assertEquals("This is not a GEN4 firmware file", refusal(ByteArray(0)))
        assertEquals("This is not a GEN4 firmware file", refusal(ByteArray(5_000)))
        assertEquals("The firmware file is incomplete", refusal(file.copyOf(file.size - 1)))
        assertEquals("The firmware file is damaged", refusal(file.copyOf().also { it[200]++ }))
    }

    @Test fun `stops reading a file that is too long`() {
        val endless = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int) = len
        }
        assertNull(endless.readUpTo(FirmwarePackage.MAX_FILE))
        assertEquals(file.size, file.inputStream().readUpTo(file.size)!!.size)
    }
}
