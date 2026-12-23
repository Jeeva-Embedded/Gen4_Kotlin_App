package com.gen4.spinning.core.bt

import com.gen4.spinning.FakeBoard
import com.gen4.spinning.waitUntil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
class BtSessionRepositoryTest {

    private val repo = BtSessionRepository(null)
    private val scope = CoroutineScope(Dispatchers.IO)
    private val state get() = repo.connectionState.value

    @After fun stop() { scope.cancel(); repo.onDestroy() }

    private fun open(machine: String, board: FakeBoard, address: String = machine) =
        repo.open(machine, address, machine, ConnectionState.Disconnected) { board }

    private fun connected(machine: String) = state.let { it is ConnectionState.Connected && it.machine == machine }

    @Test fun `choosing another machine replaces the old link`() {
        val df = FakeBoard(); val flyer = FakeBoard()
        open("df", df); waitUntil { connected("df") }
        open("flyer", flyer); waitUntil { connected("flyer") }
        assertTrue(df.closed)
        assertFalse(flyer.closed)
        Thread.sleep(300)   // the old link's failure must not disturb the new one
        assertTrue(connected("flyer"))
    }

    @Test fun `a slow Draw Frame connection cannot take over from the Flyer`() {
        val gate = CountDownLatch(1)
        val df = FakeBoard(connectGate = gate); val flyer = FakeBoard()
        open("df", df)
        open("flyer", flyer); waitUntil { connected("flyer") }
        gate.countDown()
        Thread.sleep(300)
        assertTrue(connected("flyer"))
        waitUntil { df.closed }
    }

    @Test fun `disconnect while connecting stays disconnected and closes the link`() {
        val gate = CountDownLatch(1)
        val board = FakeBoard(connectGate = gate)
        open("flyer", board); Thread.sleep(50)
        repo.disconnect()
        gate.countDown()
        waitUntil { board.closed }
        Thread.sleep(200)
        assertEquals(ConnectionState.Disconnected, state)
    }

    @Test fun `commands queued for one machine never reach the next`() {
        val df = FakeBoard(); val flyer = FakeBoard()
        open("df", df); waitUntil { connected("df") }
        repeat(10) { repo.sendFrame(FrameCodec.buildCarouselRequest(0x02u)) }
        open("flyer", flyer); waitUntil { connected("flyer") }
        Thread.sleep(700)
        assertEquals(emptyList<String>(), flyer.received.filter { it != FrameCodec.buildPairedFromPhone() })
    }

    @Test fun `a dropped link reports the machine it belonged to`() {
        val board = FakeBoard()
        open("flyer", board); waitUntil { connected("flyer") }
        board.close()
        waitUntil { state is ConnectionState.Lost }
        assertEquals("flyer", state.machine)
    }

    @Test fun `silence shows Reconnecting and data brings it back`() {
        val board = FakeBoard(replyWhenPaired = false)
        open("flyer", board)
        waitUntil { board.received.isNotEmpty() }
        board.sendStatus(0x01)
        waitUntil { connected("flyer") }
        waitUntil(7_000) { state is ConnectionState.Reconnecting }
        board.sendStatus(0x01)
        waitUntil { connected("flyer") }
    }

    @Test fun `every running frame is delivered in order`() {
        val board = FakeBoard(); val rpms = CopyOnWriteArrayList<Int>()
        open("flyer", board); waitUntil { connected("flyer") }
        scope.launch {
            repo.inboundFrames.collect { f -> f.tlvs.firstOrNull()?.let { rpms += it.valueAsUInt16().toInt() } }
        }
        Thread.sleep(200)
        val sent = (100..400).toList()
        sent.forEach { board.sendStatus(0x01, FrameCodec.buildTlvInt(0x0Bu, it.toUShort())); Thread.sleep(2) }
        waitUntil { rpms.size == sent.size }
        assertEquals(sent, rpms.toList())
    }
}
