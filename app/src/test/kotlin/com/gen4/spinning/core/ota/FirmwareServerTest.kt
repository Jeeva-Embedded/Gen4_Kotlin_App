package com.gen4.spinning.core.ota

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)      // for org.json
class FirmwareServerTest {
    @get:Rule val folder = TemporaryFolder()

    private val file = firmwareFile(testImage(1_000))
    private val sha = MessageDigest.getInstance("SHA-256").digest(file).joinToString("") { "%02x".format(it) }
    private val manifest = """{"firmware":[{"machine":"DF","hw":1,"version":"8.0.1","file":"DF-8.0.1.g4fw","size":1128,"sha256":"$sha","notes":"n"}]}"""
    private var online = true
    private val files = mutableMapOf("https://x.test/fw/manifest.json" to manifest.toByteArray(), "https://x.test/fw/DF-8.0.1.g4fw" to file)

    private fun server() = FirmwareServer(folder.root, "https://x.test/fw/manifest.json") {
        if (online) files.getValue(it) else throw OtaException("offline")
    }

    @Test fun `lists and downloads, and both still work without internet afterwards`() {
        val entry = server().list().single()
        assertEquals(listOf("DF", 1, "8.0.1"), listOf(entry.machine, entry.hwRev, entry.version))
        assertArrayEquals(file, server().fetch(entry))
        online = false
        assertArrayEquals(file, server().fetch(server().list().single()))
    }

    @Test fun `a damaged download is refused and not kept`() {
        val entry = server().list().single()
        files["https://x.test/fw/DF-8.0.1.g4fw"] = file.copyOf().also { it[300]++ }
        assertThrows(OtaException::class.java) { server().fetch(entry) }
        files["https://x.test/fw/DF-8.0.1.g4fw"] = file
        assertArrayEquals(file, server().fetch(entry))
    }

    @Test fun `a broken list does not replace the saved one`() {
        server().list()
        files["https://x.test/fw/manifest.json"] = "<html>".toByteArray()
        assertEquals("8.0.1", server().list().single().version)
    }

    @Test fun `no address means not configured`() = assertFalse(FirmwareServer(folder.root, "").isConfigured)
}
