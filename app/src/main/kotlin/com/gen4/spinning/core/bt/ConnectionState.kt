package com.gen4.spinning.core.bt

/** Every live state carries the machine it was opened for, so one machine's screens never adopt another's link. */
sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data class Connecting(val deviceName: String, val deviceAddress: String, override val machine: String) : ConnectionState()
    data class Connected(val deviceName: String, val deviceAddress: String, override val machine: String) : ConnectionState()
    data class Reconnecting(val deviceName: String, val deviceAddress: String, override val machine: String) : ConnectionState()
    data class Lost(val deviceName: String, val deviceAddress: String, override val machine: String) : ConnectionState()

    open val machine: String? get() = null
}

const val RECONNECT_WARN_TIMEOUT_MS = 3_000L
const val RECONNECT_LOST_TIMEOUT_MS = 15_000L
const val CONNECT_TIMEOUT_MS = 12_000L
const val FIRST_FRAME_TIMEOUT_MS = 5_000L
