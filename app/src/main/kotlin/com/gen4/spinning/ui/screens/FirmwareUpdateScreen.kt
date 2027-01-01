package com.gen4.spinning.ui.screens

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gen4.spinning.core.bt.BtSessionRepository
import com.gen4.spinning.ui.components.GradientAppBar
import com.gen4.spinning.ui.components.GradientButton
import com.gen4.spinning.ui.theme.SpinColors

private fun nameOf(d: BluetoothDevice): String = try { d.name } catch (e: SecurityException) { null } ?: d.address

@Composable
fun FirmwareUpdateScreen(repository: BtSessionRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm: FirmwareViewModel = viewModel(factory = FirmwareViewModel.factory(app, repository))
    val s by vm.state.collectAsState()

    var devices by remember { mutableStateOf(emptyList<BluetoothDevice>()) }
    var noDevices by remember { mutableStateOf("") }
    LifecycleResumeEffect(Unit, lifecycleOwner = LocalLifecycleOwner.current) {          // again after the user has been to the phone's Bluetooth settings
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        try {
            devices = adapter?.bondedDevices?.toList().orEmpty()
            noDevices = if (adapter?.isEnabled == true) "No paired devices. Pair the machine in the phone's Bluetooth settings first."
                        else "Bluetooth is off. Switch it on in the phone's settings."
        } catch (e: SecurityException) {
            devices = emptyList()
            noDevices = "Allow Bluetooth for this app in the phone settings."
        }
        onPauseOrDispose { }
    }
    var device by remember { mutableStateOf<BluetoothDevice?>(null) }
    var lampBlinks by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.select(it) } }

    val view = LocalView.current
    DisposableEffect(s.installing) {
        view.keepScreenOn = s.installing
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { if (!s.installing) onBack() }     // leaving would break the update off

    Scaffold(
        topBar = {
            GradientAppBar(title = "Firmware Update", actions = {
                IconButton(onClick = onBack, enabled = !s.installing) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            })
        },
        containerColor = Color.White,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Heading("1. Choose the firmware")
            s.listMessage?.let { Text(it, color = Color.Gray, fontSize = 14.sp) }
            s.entries.forEach { e ->
                val chosen = s.selected?.let { it.machine == e.machine && it.hwRev == e.hwRev && it.versionText == e.version } == true
                Choice(chosen, !s.busy, "${e.machine}  version ${e.version}", e.notes) { vm.select(e) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }, enabled = !s.busy) { Text("Choose file") }
                OutlinedButton(onClick = { vm.refresh() }, enabled = !s.busy) { Text("Refresh") }
            }
            s.selected?.let { Text("Ready: ${it.machine} version ${it.versionText}", color = SpinColors.LightGreenDark, fontWeight = FontWeight.SemiBold) }

            HorizontalDivider()
            Heading("2. Put the machine in update mode")
            Text("Stop the machine and switch it off.\nHold the RED button and switch it on.\nKeep holding until the amber lamp blinks.", fontSize = 15.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(enabled = !s.busy) { lampBlinks = !lampBlinks },
            ) {
                Checkbox(checked = lampBlinks, onCheckedChange = { lampBlinks = it }, enabled = !s.busy)
                Text("The amber lamp is blinking")
            }

            HorizontalDivider()
            Heading("3. Choose the machine's Bluetooth")
            if (devices.isEmpty()) Text(noDevices, color = Color.Gray)
            devices.forEach { d -> Choice(device?.address == d.address, !s.busy, nameOf(d), d.address) { device = d } }

            HorizontalDivider()
            s.message?.let {
                Text(it, fontWeight = FontWeight.SemiBold, color = when {
                    s.success -> SpinColors.LightGreenDark
                    s.busy -> SpinColors.Blue
                    else -> Color.Red
                })
            }
            if (s.installing) {
                val p = s.progress
                if (p == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else {
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    Text("${(p * 100).toInt()}%")
                }
            }
            GradientButton(
                text = "Install",
                onClick = { confirm = true },
                enabled = !s.busy && s.selected != null && device != null && lampBlinks,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val pkg = s.selected
    val target = device
    if (confirm && pkg != null && target != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Install version ${pkg.versionText}?") },
            text = { Text("On ${nameOf(target)} (${pkg.machine}). The machine cannot run until the update is finished.") },
            confirmButton = { TextButton(onClick = { confirm = false; lampBlinks = false; vm.install(target) }) { Text("Install") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Heading(text: String) = Text(text, color = SpinColors.Blue, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Choice(selected: Boolean, enabled: Boolean, title: String, detail: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Column {
            Text(title, fontSize = 16.sp)
            if (detail.isNotEmpty()) Text(detail, fontSize = 13.sp, color = Color.Gray)
        }
    }
}
