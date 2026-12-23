package com.gen4.spinning.core.bt

/**
 * Cuts the raw Bluetooth character stream into frames.
 *
 * SOF and EOF are both "7E" and data can contain "7E" too, so after a lost or partial frame an EOF
 * can look like the start of the next frame. Every candidate is therefore fully validated (length,
 * EOF position, TLV walk); a bad one skips only that "7E", never the good frames behind it.
 */
class FrameStreamParser {

    sealed class Event {
        data class Frame(val frame: BtFrame) : Event()
        data class SaveAck(val ok: Boolean) : Event()
    }

    private sealed class Attempt {
        data class Match(val event: Event, val length: Int) : Attempt()
        data object Incomplete : Attempt()
        data object Invalid : Attempt()
    }

    private val buffer = StringBuilder()

    fun feed(chunk: String): List<Event> {
        buffer.append(chunk)
        val events = mutableListOf<Event>()
        var pos = 0
        while (true) {
            val sof = buffer.indexOf(DELIMITER, pos)
            if (sof == -1) {
                // Keep a trailing "7": its "E" may arrive in the next chunk.
                pos = if (buffer.endsWith("7")) maxOf(pos, buffer.length - 1) else buffer.length
                break
            }
            pos = sof
            when (val attempt = attemptAt(sof)) {
                is Attempt.Match -> { events += attempt.event; pos = sof + attempt.length }
                Attempt.Invalid -> pos = sof + DELIMITER.length
                Attempt.Incomplete -> {
                    // Either a frame still arriving, or a stray "7E" with a made-up length. A complete
                    // valid frame further on proves it was stray.
                    val later = findLater(sof) ?: break
                    events += later.second.event
                    pos = later.first + later.second.length
                }
            }
        }
        buffer.delete(0, pos)
        return events
    }

    private fun findLater(sof: Int): Pair<Int, Attempt.Match>? {
        var at = buffer.indexOf(DELIMITER, sof + DELIMITER.length)
        while (at != -1) {
            val attempt = attemptAt(at)
            // The 3-byte save ack is too short to trust in the middle of data, only right after a stray EOF.
            if (attempt is Attempt.Match && (attempt.event is Event.Frame || at == sof + DELIMITER.length)) {
                return at to attempt
            }
            at = buffer.indexOf(DELIMITER, at + DELIMITER.length)
        }
        return null
    }

    private fun attemptAt(sof: Int): Attempt {
        val available = buffer.length - sof
        val head = buffer.substring(sof, sof + minOf(available, ACK_LENGTH))
        if (head == SAVE_RESPONSE_SUCCESS) return Attempt.Match(Event.SaveAck(true), ACK_LENGTH)
        if (head == SAVE_RESPONSE_FAILURE) return Attempt.Match(Event.SaveAck(false), ACK_LENGTH)
        if (available < ACK_LENGTH &&
            (SAVE_RESPONSE_SUCCESS.startsWith(head) || SAVE_RESPONSE_FAILURE.startsWith(head))
        ) return Attempt.Incomplete
        if (available < 4) return Attempt.Incomplete

        val length = head.substring(2, 4).toIntOrNull(16) ?: return Attempt.Invalid
        if (length < MIN_BODY_LENGTH) return Attempt.Invalid
        val total = 4 + length
        if (available < total) return Attempt.Incomplete
        return when (val result = FrameCodec.parse(buffer.substring(sof, sof + total))) {
            is FrameCodec.ParseResult.Ok -> Attempt.Match(Event.Frame(result.frame), total)
            else -> Attempt.Invalid
        }
    }

    private companion object {
        const val DELIMITER = "7E"
        const val ACK_LENGTH = 6
        const val MIN_BODY_LENGTH = 8   // INFO + SUBSTATE + ATTR_COUNT + EOF
    }
}
