package com.gen4.spinning.core.bt

import com.gen4.spinning.core.bt.FrameStreamParser.Event
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class FrameStreamParserTest {

    // RPM 126 is 0x007E: the delimiter appears inside the data.
    private fun status(rpm: Int) = FrameCodec.build(0x06u, 0x01u, listOf(
        FrameCodec.buildTlvCompact(0x05u, 0x02u), FrameCodec.buildTlvInt(0x0Bu, rpm.toUShort()),
    ))
    private fun rpms(events: List<Event>) =
        events.filterIsInstance<Event.Frame>().map { it.frame.tlvs.last().valueAsUInt16().toInt() }

    @Test fun `every split point gives the same frames`() {
        val stream = status(126) + SAVE_RESPONSE_SUCCESS + status(1000) + SAVE_RESPONSE_FAILURE + status(32382)
        for (cut in 0..stream.length) {
            val parser = FrameStreamParser()
            val events = parser.feed(stream.take(cut)) + parser.feed(stream.drop(cut))
            assertEquals("cut at $cut", listOf(126, 1000, 32382), rpms(events))
            assertEquals("cut at $cut", listOf(true, false), events.filterIsInstance<Event.SaveAck>().map { it.ok })
        }
    }

    @Test fun `one character at a time`() {
        val parser = FrameStreamParser()
        assertEquals(listOf(5, 126, 7), rpms((status(5) + status(126) + status(7)).flatMap { parser.feed(it.toString()) }))
    }

    @Test fun `joining mid-frame does not lose the frames that follow`() {
        val first = status(1)
        for (cut in 1 until first.length) {
            val parser = FrameStreamParser()
            val events = parser.feed(first.drop(cut)) + (2..4).flatMap { parser.feed(status(it)) }
            assertEquals("joined at $cut", listOf(2, 3, 4), rpms(events))
        }
    }

    @Test fun `a frame with lost characters costs only itself`() {
        val damaged = status(50)
        for (at in damaged.indices) {
            val parser = FrameStreamParser()
            val events = parser.feed(damaged.removeRange(at, at + 1)) + (2..4).flatMap { parser.feed(status(it)) }
            assertEquals("lost char $at", listOf(2, 3, 4), rpms(events).takeLast(3))
        }
    }

    @Test fun `text and noise between frames is ignored`() {
        val random = Random(1)
        repeat(300) { round ->
            val noise = (0 until random.nextInt(40)).map { "0123456789ABCDEFxyz\r\n"[random.nextInt(21)] }.joinToString("")
            val parser = FrameStreamParser()
            val events = parser.feed(noise) + parser.feed("DISCONN") + (2..4).flatMap { parser.feed(status(it)) }
            assertEquals("round $round noise=$noise", listOf(2, 3, 4), rpms(events).takeLast(3))
        }
    }
}
