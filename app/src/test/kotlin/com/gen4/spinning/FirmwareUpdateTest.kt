package com.gen4.spinning

import android.app.Application
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.gen4.spinning.core.bt.BtLink
import com.gen4.spinning.core.bt.BtSessionRepository
import com.gen4.spinning.core.ota.FakeBootloader
import com.gen4.spinning.core.ota.firmwareFile
import com.gen4.spinning.core.ota.testImage
import com.gen4.spinning.ui.screens.FirmwareViewModel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBluetoothDevice
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class FirmwareUpdateTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val uri = Uri.parse("content://files/fw")
    private val image = testImage(3_000)

    private fun viewModel(link: () -> BtLink) = FirmwareViewModel(app, BtSessionRepository(null)) { link() }

    private fun FirmwareViewModel.choose(data: InputStream) {
        shadowOf(app.contentResolver).registerInputStream(uri, data)
        select(uri)
        waitUntil { !state.value.busy }
    }

    private fun FirmwareViewModel.installAndWait() {
        install(ShadowBluetoothDevice.newInstance("00:11:22:33:44:55"))
        waitUntil(20_000) { !state.value.busy }
    }

    @Test fun `chosen file is installed`() {
        val board = FakeBootloader(dropLinkOnBoot = true)
        val vm = viewModel { board }
        vm.choose(firmwareFile(image).inputStream())
        vm.installAndWait()
        assertTrue(vm.state.value.message, vm.state.value.success)
        assertArrayEquals(image, board.flash.toByteArray())
        assertTrue(board.closed)
    }

    @Test fun `after a broken update the same file can be installed again`() {
        var board: FakeBootloader? = null
        board = FakeBootloader { type, n, r -> if (type == 3 && n == 2) { board!!.close(); null } else r }
        val vm = viewModel { board!! }
        vm.choose(firmwareFile(image).inputStream())
        vm.installAndWait()
        assertFalse(vm.state.value.success)
        assertTrue(vm.state.value.message!!.contains("stays in update mode"))
        board = FakeBootloader()
        vm.installAndWait()
        assertTrue(vm.state.value.success)
    }

    @Test fun `a file that is not firmware is refused, however long`() {
        val vm = viewModel { error("must not connect") }
        vm.choose(object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int) = len
        })
        assertEquals("This is not a GEN4 firmware file", vm.state.value.message)
        assertNull(vm.state.value.selected)
    }

    @Test fun `the screen opens from the menu, cannot install yet, and Back returns`() {
        rule.setContent { AppNavHost(BtSessionRepository(null)) }
        rule.mainClock.advanceTimeBy(2_500)
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Select Machine").fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasContentDescription("Menu")).performClick()
        rule.onNodeWithText("Firmware Update").performClick()
        rule.waitUntil(8_000) { rule.onAllNodesWithText("1. Choose the firmware").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("No firmware server is set up yet. Choose a file from the phone.").assertExists()
        rule.onNodeWithText("Install").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Select Machine").fetchSemanticsNodes().isNotEmpty() }
    }
}
