package com.gen4.spinning.core.ota

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaClientTest {
    private val image = testImage(5_003)            // the last block is short
    private val pkg = FirmwarePackage.parse(firmwareFile(image))

    private fun failure(board: FakeBootloader, pkg: FirmwarePackage = this.pkg): String =
        assertThrows(OtaException::class.java) { OtaClient(board).install(pkg) {} }.message!!

    @Test fun `installs the whole image and reports progress`() {
        val board = FakeBootloader()
        val progress = mutableListOf<Float>()
        OtaClient(board).run { install(pkg) { progress += it }; restartBoard() }
        assertArrayEquals(image, board.flash.toByteArray())
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())
        assertEquals(5, board.commands.last())
    }

    @Test fun `a lost reply does not damage the image`() {
        val board = FakeBootloader { type, count, r -> if (type == 3 && count == 4) null else r }
        OtaClient(board).install(pkg) {}
        assertArrayEquals(image, board.flash.toByteArray())
    }

    @Test fun `the link dropping during the restart is not a failed update`() {
        val client = OtaClient(FakeBootloader(dropLinkOnBoot = true))
        client.install(pkg) {}
        client.restartBoard()
    }

    @Test fun `the link already gone before the restart is not a failed update`() {
        val board = FakeBootloader()
        val client = OtaClient(board)
        client.install(pkg) {}
        board.close()
        client.restartBoard()
    }

    @Test fun `firmware for another machine is never sent`() {
        val board = FakeBootloader(machine = "CARDING")
        assertEquals("This firmware is for DF, but the board is CARDING", failure(board))
        assertEquals(listOf(1), board.commands.toList())
    }

    @Test fun `every refusal has a plain message`() {
        for (status in listOf(2, 3, 4, 5, 6, 7, 8)) {
            val text = failure(FakeBootloader { type, _, r -> if (type == 2) byteArrayOf(status.toByte()) else r })
            assertFalse("$status: $text", text.contains("code"))
        }
        for (status in listOf(8, 9, 10)) {
            val text = failure(FakeBootloader { type, _, r -> if (type == 4) byteArrayOf(status.toByte()) else r })
            assertFalse("$status: $text", text.contains("code"))
        }
    }

    @Test fun `a lost connection is explained in plain words`() {
        var board: FakeBootloader? = null
        board = FakeBootloader { type, count, r -> if (type == 3 && count == 3) { board!!.close(); null } else r }
        assertTrue(failure(board).startsWith("Bluetooth connection lost"))
        val dead = FakeBootloader().apply { close() }
        assertTrue(failure(dead).startsWith("Bluetooth connection lost"))
    }
}
