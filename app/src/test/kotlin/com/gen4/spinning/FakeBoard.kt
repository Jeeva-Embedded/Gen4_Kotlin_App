package com.gen4.spinning

import com.gen4.spinning.core.bt.BtLink
import com.gen4.spinning.core.bt.FrameCodec
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue

/** A board on the other end of the link: records what the app sends, sends what the test tells it to. */
class FakeBoard(private val replyWhenPaired: Boolean = true, private val connectGate: CountDownLatch? = null) : BtLink {
    val received = CopyOnWriteArrayList<String>()
    @Volatile var closed = false
    private val incoming = LinkedBlockingQueue<ByteArray>()

    fun send(text: String) { incoming.put(text.toByteArray()) }
    fun sendStatus(subState: Int, vararg tlvs: String) = send(FrameCodec.build(0x06u, subState.toUByte(), tlvs.toList()))

    override fun connect() {
        while (connectGate != null && connectGate.count > 0) {
            if (closed) throw IOException("closed while connecting")
            Thread.sleep(5)
        }
        if (closed) throw IOException("closed")
    }

    override fun close() { closed = true; incoming.put(ByteArray(0)) }

    override val output = object : OutputStream() {
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed) throw IOException("closed")
            val frame = String(b, off, len)
            received += frame
            if (replyWhenPaired && frame == FrameCodec.buildPairedFromPhone()) sendStatus(0x00)
        }
    }

    override val input = object : InputStream() {
        override fun read(): Int = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val chunk = incoming.take()
            if (closed) throw IOException("closed")
            chunk.copyInto(b, off)
            return chunk.size
        }
    }
}

fun waitUntil(timeoutMs: Long = 4_000, condition: () -> Boolean) {
    val end = System.nanoTime() + timeoutMs * 1_000_000
    while (!condition()) {
        check(System.nanoTime() < end) { "condition not met in $timeoutMs ms" }
        Thread.sleep(10)
    }
}
