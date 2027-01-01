package com.gen4.spinning.ui.screens

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gen4.spinning.core.bt.BtLink
import com.gen4.spinning.core.bt.BtSessionRepository
import com.gen4.spinning.core.ota.FirmwareEntry
import com.gen4.spinning.core.ota.FirmwarePackage
import com.gen4.spinning.core.ota.FirmwareServer
import com.gen4.spinning.core.ota.OtaClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

data class FirmwareUiState(
    val entries: List<FirmwareEntry> = emptyList(),
    val listMessage: String? = null,
    val selected: FirmwarePackage? = null,
    val busy: Boolean = false,          // downloading or installing
    val installing: Boolean = false,
    val progress: Float? = null,
    val message: String? = null,
    val success: Boolean = false,
)

class FirmwareViewModel(private val app: Application, private val repository: BtSessionRepository) : ViewModel() {

    private val server = FirmwareServer(File(app.filesDir, "firmware"))
    private val _state = MutableStateFlow(FirmwareUiState())
    val state: StateFlow<FirmwareUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        if (!server.isConfigured) {
            _state.update { it.copy(listMessage = "No firmware server is set up yet. Choose a file from the phone.") }
            return
        }
        _state.update { it.copy(listMessage = "Checking for firmware…") }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val list = server.list()
                _state.update { it.copy(entries = list, listMessage = if (list.isEmpty()) "No firmware on the server" else null) }
            } catch (e: Exception) {
                _state.update { it.copy(listMessage = "Cannot reach the firmware server. Check the internet connection.") }
            }
        }
    }

    fun select(entry: FirmwareEntry) = load { server.fetch(entry) }

    fun select(uri: Uri) = load {
        app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalArgumentException("Cannot open the file")
    }

    private fun load(read: () -> ByteArray) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, selected = null, message = "Getting the firmware…", success = false) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pkg = FirmwarePackage.parse(read())
                _state.update { it.copy(busy = false, selected = pkg, message = null) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = e.message ?: "Cannot get the firmware") }
            }
        }
    }

    fun install(device: BluetoothDevice) {
        val pkg = _state.value.selected ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, installing = true, progress = null, message = "Connecting…", success = false) }
        repository.disconnect()          // the module takes one connection at a time
        viewModelScope.launch(Dispatchers.IO) {
            var link: BtLink? = null
            try {
                link = connect(device)
                val client = OtaClient(link)
                _state.update { it.copy(message = "Installing. Keep the machine switched on and stay near it.") }
                client.install(pkg) { p -> _state.update { it.copy(progress = p) } }
                client.restartBoard()
                _state.update { it.copy(message = "Version ${pkg.versionText} is installed. The machine is restarting.", success = true) }
            } catch (e: SecurityException) {
                _state.update { it.copy(message = "Allow Bluetooth for this app in the phone settings") }
            } catch (e: Exception) {
                _state.update { it.copy(message = e.message ?: "The update failed. Try again.") }
            } finally {
                try { link?.close() } catch (_: Exception) {}
                _state.update { it.copy(busy = false, installing = false, progress = null) }
            }
        }
    }

    private fun connect(device: BluetoothDevice): BtLink {
        val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        try { adapter?.cancelDiscovery() } catch (_: SecurityException) {}
        Thread.sleep(500)                // let the previous connection close
        val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
        val link = object : BtLink {
            override val input: InputStream get() = socket.inputStream
            override val output: OutputStream get() = socket.outputStream
            override fun connect() = socket.connect()
            override fun close() = socket.close()
        }
        try { link.connect() } catch (e: java.io.IOException) {
            try { link.close() } catch (_: Exception) {}
            throw java.io.IOException("Cannot connect. Is the machine switched on, and no other phone connected to it?")
        }
        return link
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        fun factory(app: Application, repository: BtSessionRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = FirmwareViewModel(app, repository) as T
        }
    }
}
