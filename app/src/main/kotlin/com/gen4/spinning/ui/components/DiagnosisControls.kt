package com.gen4.spinning.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gen4.spinning.ui.theme.SpinColors
import kotlin.math.roundToInt

const val DIAG_MIN_RPM = 150
const val DIAG_MAX_RPM = 1350
const val DIAG_DEFAULT_RPM = 1000
private const val DIAG_FULL_SCALE_RPM = 1500

// Open loop firmware expects duty %, so the chosen RPM is converted back to a percent of 1500.
fun diagRpmToDutyPct(rpm: Int): Int = (rpm * 100 + DIAG_FULL_SCALE_RPM / 2) / DIAG_FULL_SCALE_RPM

// Shared by the Carding, Draw Frame and Flyer Tests screens so all three behave identically.
class DiagnosisInputState {
    var rpm by mutableIntStateOf(DIAG_DEFAULT_RPM)
        private set
    var rpmText by mutableStateOf(DIAG_DEFAULT_RPM.toString())
        private set
    var runSec by mutableFloatStateOf(20f)

    fun updateRpm(value: Int) {
        rpm = value
        rpmText = value.toString()
    }

    fun onRpmTyped(input: String) {
        rpmText = input.filter { it.isDigit() }.take(4)
        rpmText.toIntOrNull()?.let { if (it in DIAG_MIN_RPM..DIAG_MAX_RPM) rpm = it }
    }

    fun commitRpm(): Int {
        val value = rpmText.toIntOrNull()?.coerceIn(DIAG_MIN_RPM, DIAG_MAX_RPM) ?: rpm
        updateRpm(value)
        return value
    }

    // The slider's far end (310) means "infinity" to the old Flutter app and the firmware.
    fun commitRunSec(): Int = runSec.toInt()
}

@Composable
fun rememberDiagnosisInputState(): DiagnosisInputState = remember { DiagnosisInputState() }

@Composable
fun DiagnosisSpeedAndTimeControls(state: DiagnosisInputState, openLoop: Boolean) {
    val focusManager = LocalFocusManager.current

    Text("Target RPM", fontSize = 14.sp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = state.rpm.toFloat(),
            onValueChange = { state.updateRpm(it.roundToInt()) },
            valueRange = DIAG_MIN_RPM.toFloat()..DIAG_MAX_RPM.toFloat(),
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = SpinColors.LightGreen, activeTrackColor = SpinColors.LightGreen),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = state.rpmText,
            onValueChange = state::onRpmTyped,
            singleLine = true,
            isError = state.rpmText.toIntOrNull()?.let { it !in DIAG_MIN_RPM..DIAG_MAX_RPM } ?: true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { state.commitRpm(); focusManager.clearFocus() }),
            suffix = { Text("RPM") },
            modifier = Modifier.width(130.dp),
        )
    }
    Text(
        if (openLoop) "Range $DIAG_MIN_RPM–$DIAG_MAX_RPM RPM  •  sent as ${diagRpmToDutyPct(state.rpm)}% duty (open loop)"
        else "Range $DIAG_MIN_RPM–$DIAG_MAX_RPM RPM  •  sent as ${state.rpm} RPM (closed loop)",
        fontSize = 12.sp,
        color = SpinColors.TextSecondary,
    )

    Spacer(Modifier.height(8.dp))

    Text("Run Time (s)", fontSize = 14.sp)
    Slider(
        value = state.runSec,
        onValueChange = { state.runSec = it },
        valueRange = 20f..310f,
        steps = 28,
        colors = SliderDefaults.colors(thumbColor = SpinColors.Blue, activeTrackColor = SpinColors.Blue),
    )
    Text(
        "RunTime Seconds: ${if (state.runSec > 300f) "infinity" else state.runSec.toInt().toString()}",
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
    )
}
