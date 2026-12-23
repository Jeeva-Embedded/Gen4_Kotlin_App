package com.gen4.spinning.core.bt

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** The serial link to a board. An interface so the session logic can be tested without a phone. */
interface BtLink {
    val input: InputStream
    val output: OutputStream
    fun connect()
    fun close()
}

class BtSessionRepository(private val bluetoothAdapter: BluetoothAdapter?) {

    companion object {
        private const val TAG = "BtSession"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val RX_BUFFER_SIZE = 512
        // The boards parse one frame per UART burst; frames sent back to back lose all but the first.
        const val TX_GAP_MS = 50L
        private const val PAIR_RETRY_MS = 1_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _inboundFrames = MutableSharedFlow<BtFrame>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val inboundFrames: SharedFlow<BtFrame> = _inboundFrames.asSharedFlow()

    private val _saveResponse = MutableSharedFlow<Boolean>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val saveResponse: SharedFlow<Boolean> = _saveResponse.asSharedFlow()

    // Guards `current` together with _connectionState, so a finished session can never change the
    // state or feed frames after a newer one has replaced it.
    private val lock = Any()
    private var current: Session? = null

    fun connect(device: BluetoothDevice, machine: String) {
        val name = try { device.name } catch (e: SecurityException) { null } ?: device.address
        open(name, device.address, machine, ifFailed = ConnectionState.Disconnected) { rfcommLink(device) }
    }

    fun disconnect() {
        val old = synchronized(lock) {
            _connectionState.value = ConnectionState.Disconnected
            current.also { current = null }
        } ?: return
        scope.launch { old.close() }
    }

    fun reconnect() {
        val lost = _connectionState.value as? ConnectionState.Lost ?: return
        val device = try {
            bluetoothAdapter?.getRemoteDevice(lost.deviceAddress)
        } catch (e: SecurityException) { null } ?: return
        // Stay on "Lost" if this attempt fails, so the Reconnect button remains available.
        open(lost.deviceName, lost.deviceAddress, lost.machine, ifFailed = lost) { rfcommLink(device) }
    }

    fun sendFrame(frame: String): Boolean = synchronized(lock) {
        val state = _connectionState.value
        if (state !is ConnectionState.Connected && state !is ConnectionState.Reconnecting) return false
        current?.tx?.trySend(frame)?.isSuccess == true
    }

    fun drainTxQueue() {
        val tx = synchronized(lock) { current?.tx } ?: return
        while (tx.tryReceive().isSuccess) { /* drop stale queued frames */ }
    }

    fun onDestroy() {
        disconnect()
        scope.cancel()
    }

    internal fun open(
        name: String, address: String, machine: String,
        ifFailed: ConnectionState, openLink: () -> BtLink,
    ) {
        val session = Session(name, address, machine, ifFailed, openLink)
        val old = synchronized(lock) {
            val previous = current
            if (previous != null && previous.address == address && previous.machine == machine) return
            current = session
            _connectionState.value = ConnectionState.Connecting(name, address, machine)
            previous
        }
        scope.launch {
            old?.close()
            session.run()
        }
    }

    private fun rfcommLink(device: BluetoothDevice): BtLink {
        val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
        return object : BtLink {
            override val input: InputStream get() = socket.inputStream
            override val output: OutputStream get() = socket.outputStream
            override fun connect() {
                try { bluetoothAdapter?.cancelDiscovery() } catch (e: SecurityException) { /* ignore */ }
                socket.connect()
            }
            override fun close() = socket.close()
        }
    }

    private fun nowMs() = System.nanoTime() / 1_000_000   // monotonic: phone clock changes can't fake a timeout

    /** One connection attempt and everything it owns. Its TX queue dies with it, so commands meant
     *  for one machine can never be delivered to the next one. */
    private inner class Session(
        val name: String,
        val address: String,
        val machine: String,
        private val ifFailed: ConnectionState,
        private val openLink: () -> BtLink,
    ) {
        val tx = Channel<String>(capacity = 16)
        private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile private var link: BtLink? = null
        @Volatile private var closed = false
        @Volatile private var lastRxMs = 0L

        private fun lost() = ConnectionState.Lost(name, address, machine)

        suspend fun run() {
            val opened = try { openLink() } catch (e: Exception) { return end(ifFailed) }
            link = opened
            if (closed) { closeLink(); return }

            // connect() blocks and ignores cancellation; closing the socket is what aborts it.
            val timeout = sessionScope.launch { delay(CONNECT_TIMEOUT_MS); closeLink() }
            try { opened.connect() } catch (e: Exception) { return end(ifFailed) }
            timeout.cancel()
            if (closed) { closeLink(); return }

            sessionScope.launch { rxLoop(opened) }
            sessionScope.launch { txLoop(opened) }

            // Repeat the pairing frame until the board answers, in case the first one is lost.
            val deadline = nowMs() + FIRST_FRAME_TIMEOUT_MS
            var nextPairMs = nowMs()
            while (lastRxMs == 0L && !closed && nowMs() < deadline) {
                if (nowMs() >= nextPairMs) {
                    tx.trySend(FrameCodec.buildPairedFromPhone())
                    nextPairMs = nowMs() + PAIR_RETRY_MS
                }
                delay(50)
            }
            if (closed) return
            if (lastRxMs == 0L) return end(ifFailed)
            publish { ConnectionState.Connected(name, address, machine) }
            sessionScope.launch { watchdog() }
        }

        private fun publish(next: (ConnectionState) -> ConnectionState) = synchronized(lock) {
            if (current === this) _connectionState.value = next(_connectionState.value)
        }

        private fun end(state: ConnectionState) {
            synchronized(lock) {
                if (current === this) { current = null; _connectionState.value = state }
            }
            close()
        }

        fun close() {
            closed = true
            sessionScope.cancel()
            closeLink()
        }

        private fun closeLink() { try { link?.close() } catch (_: Exception) {} }

        private fun rxLoop(link: BtLink) {
            val buffer = ByteArray(RX_BUFFER_SIZE)
            val parser = FrameStreamParser()
            try {
                while (!closed) {
                    val count = link.input.read(buffer)
                    if (count < 0) break
                    parser.feed(String(buffer, 0, count, Charsets.US_ASCII)).forEach(::onEvent)
                }
            } catch (e: IOException) {
                Log.w(TAG, "RX ended: ${e.message}")
            }
            if (!closed) end(lost())
        }

        private fun onEvent(event: FrameStreamParser.Event) {
            // Any valid data proves the link is alive, not just the 0x06 status frame: during a
            // diagnosis the board sends 0x05 frames instead, and dropping the link then would leave
            // the motor running with no way to stop it.
            lastRxMs = nowMs()
            publish { if (it is ConnectionState.Reconnecting) ConnectionState.Connected(name, address, machine) else it }
            synchronized(lock) {
                if (current !== this) return
                when (event) {
                    is FrameStreamParser.Event.Frame   -> _inboundFrames.tryEmit(event.frame)
                    is FrameStreamParser.Event.SaveAck -> _saveResponse.tryEmit(event.ok)
                }
            }
        }

        private suspend fun txLoop(link: BtLink) {
            try {
                for (frame in tx) {
                    link.output.write(frame.toByteArray(Charsets.US_ASCII))
                    link.output.flush()
                    delay(TX_GAP_MS)
                }
            } catch (e: IOException) {
                if (!closed) end(lost())
            }
        }

        private suspend fun watchdog() {
            while (sessionScope.isActive) {
                delay(1_000)
                val silenceMs = nowMs() - lastRxMs
                val state = _connectionState.value
                when {
                    silenceMs > RECONNECT_LOST_TIMEOUT_MS && state is ConnectionState.Reconnecting -> return end(lost())
                    silenceMs > RECONNECT_WARN_TIMEOUT_MS && state is ConnectionState.Connected -> {
                        publish { ConnectionState.Reconnecting(name, address, machine) }
                        tx.trySend(FrameCodec.buildPairedFromPhone())
                    }
                }
            }
        }
    }
}
