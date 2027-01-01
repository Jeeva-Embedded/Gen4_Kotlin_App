package com.gen4.spinning

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.gen4.spinning.core.bt.BtSessionRepository
import com.gen4.spinning.core.bt.ConnectionState
import com.gen4.spinning.core.bt.FrameCodec
import com.gen4.spinning.core.protocol.CardingProtocol
import com.gen4.spinning.core.protocol.DfProtocol
import com.gen4.spinning.core.protocol.FlyerProtocol
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Drives the real screens and navigation; only the Bluetooth socket is fake. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class WrongMachineScreenTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val repository = BtSessionRepository(null)

    @Before fun start() {
        rule.setContent { AppNavHost(repository) }
        rule.mainClock.advanceTimeBy(2_500)
        waitFor("Select Machine")
    }

    @After fun stop() = repository.onDestroy()

    private fun shown(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = rule.waitUntil(8_000) { shown(text) }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }

    private fun connect(tile: String, machine: String, address: String): FakeBoard {
        val board = FakeBoard()
        rule.onNodeWithText(tile).performClick()
        waitFor("Paired Devices")
        repository.open(tile, address, machine, ConnectionState.Disconnected) { board }
        waitFor("Status")
        return board
    }

    @Test fun `back on the Flyer screen never shows the old Draw Frame screen`() {
        connect("Draw Frame", "df", "D1").close()
        waitFor("Back to machine selection")
        rule.onNodeWithText("Back to machine selection").performClick()
        waitFor("Select Machine")

        connect("Flyer Frame", "flyer", "F1")
        rule.onNodeWithText("Flyer Frame").assertExists()
        back()

        rule.onAllNodesWithText("Draw Frame").assertCountEquals(0)
    }

    @Test fun `an earlier Carding screen does not keep changing the Flyer motor page`() {
        connect("Carding", "carding", "C1").close()
        waitFor("Back to machine selection")
        rule.onNodeWithText("Back to machine selection").performClick()
        waitFor("Select Machine")

        val flyer = connect("Flyer Frame", "flyer", "F1")
        rule.onNodeWithText("Settings").performClick()   // Flyer carousel off screen: nothing should ask for a page
        rule.waitForIdle()
        flyer.sendStatus(0x01)
        Thread.sleep(300)
        flyer.received.clear()
        rule.mainClock.advanceTimeBy(4_000)
        ShadowLooper.idleMainLooper(4, TimeUnit.SECONDS)
        Thread.sleep(600)

        assertFalse(flyer.received.toString(), flyer.received.contains(FrameCodec.buildCarouselRequest(0x0Au)))
    }

    @Test fun `picking Flyer while a Draw Frame link is open does not open the Flyer screen with it`() {
        repository.open("DF board", "D1", "df", ConnectionState.Disconnected) { FakeBoard() }
        waitUntil { repository.connectionState.value is ConnectionState.Connected }
        rule.onNodeWithText("Flyer Frame").performClick()
        waitFor("Paired Devices")
        rule.waitForIdle()
        rule.onNodeWithText("Disconnected").assertExists()
        rule.onAllNodesWithText("Status").assertCountEquals(0)
    }

    @Test fun `one accidental Back keeps the running screen, a second one exits`() {
        connect("Flyer Frame", "flyer", "F1")
        back()
        rule.onNodeWithText("Flyer Frame").assertExists()
        assertFalse(rule.activity.isFinishing)
        back()
        assertTrue(rule.activity.isFinishing)
    }

    @Test fun `Carding motor RPM follows every frame`() = rpmFollowsEveryFrame("Carding", "carding", CardingProtocol.TLV_WHAT_INFO, CardingProtocol.TLV_RPM)
    @Test fun `Draw Frame motor RPM follows every frame`() = rpmFollowsEveryFrame("Draw Frame", "df", DfProtocol.TLV_WHAT_INFO, DfProtocol.TLV_RPM)
    @Test fun `Flyer motor RPM follows every frame`() = rpmFollowsEveryFrame("Flyer Frame", "flyer", FlyerProtocol.TLV_WHAT_INFO, FlyerProtocol.TLV_RPM)

    @Test fun `Flyer lift faults name the lift, using the firmware's codes`() {
        val board = connect("Flyer Frame", "flyer", "F1")
        for ((code, name) in listOf(8 to "Lift Left", 9 to "Lift Right", 1 to "Flyer", 4 to "BR")) {
            board.sendStatus(0x03, FrameCodec.buildTlvInt(0x01u, 1024u), FrameCodec.buildTlvInt(0x02u, code.toUShort()))
            waitFor(name)
        }
    }

    private fun rpmFollowsEveryFrame(tile: String, machine: String, whatInfo: UByte, rpmType: UByte) {
        val board = connect(tile, machine, "X1")
        board.sendStatus(0x01, FrameCodec.buildTlvCompact(whatInfo, 0x0Au), FrameCodec.buildTlvFloat(0x08u, 12f))   // with run length
        waitFor("Production")
        rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeLeft() }
        val firstMotor = FrameCodec.buildCarouselRequest(0x01u)
        rule.waitUntil(8_000) { board.received.contains(firstMotor) }

        for (rpm in 1001..1020) {
            board.sendStatus(0x01, FrameCodec.buildTlvCompact(whatInfo, 0x01u), FrameCodec.buildTlvInt(rpmType, rpm.toUShort()))
            waitFor(rpm.toString())
        }

        // Left alone, the app keeps this page selected and never switches the board to another one.
        board.received.clear()
        rule.mainClock.advanceTimeBy(6_000)
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS)
        Thread.sleep(600)
        assertEquals(emptyList<String>(), board.received.filter { it != firstMotor })
    }
}
