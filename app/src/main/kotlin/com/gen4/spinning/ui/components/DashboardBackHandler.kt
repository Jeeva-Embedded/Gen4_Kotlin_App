package com.gen4.spinning.ui.components

import android.app.Activity
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

private const val EXIT_WINDOW_MS = 2_000L

/**
 * Swiping between motor pages near the screen edge is also Android's Back gesture, so a single Back
 * must not throw the operator out of a running machine's screen.
 */
@Composable
fun DashboardBackHandler(drawerState: DrawerState, onStatusTab: Boolean, onGoToStatus: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lastBackMs by remember { mutableLongStateOf(-EXIT_WINDOW_MS) }

    BackHandler {
        val now = SystemClock.elapsedRealtime()
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            !onStatusTab -> onGoToStatus()
            now - lastBackMs < EXIT_WINDOW_MS -> (context as? Activity)?.finish()
            else -> {
                lastBackMs = now
                Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
