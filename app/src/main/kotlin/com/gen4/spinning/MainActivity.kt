package com.gen4.spinning

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gen4.spinning.core.bt.BtSessionRepository
import com.gen4.spinning.machines.carding.CardingDashboard
import com.gen4.spinning.machines.df.DfDashboard
import com.gen4.spinning.machines.flyer.FlyerDashboard
import com.gen4.spinning.machines.ring.RingDashboard
import com.gen4.spinning.shared.PidScreen
import com.gen4.spinning.ui.screens.BluetoothScreen
import com.gen4.spinning.ui.screens.FirmwareUpdateScreen
import com.gen4.spinning.ui.screens.LogsScreen
import com.gen4.spinning.ui.screens.SelectDeviceScreen
import com.gen4.spinning.ui.screens.SelectMachineScreen
import com.gen4.spinning.ui.screens.SplashScreen
import com.gen4.spinning.ui.theme.Gen4SpinningTheme

sealed class Screen(val route: String) {
    data object Splash : Screen("splash")
    data object SelectMachine : Screen("select_machine")
    data object Bluetooth : Screen("bluetooth/{machine}") {
        fun go(machine: String) = "bluetooth/$machine"
    }
    data object SelectDevice : Screen("select_device/{machine}") {
        fun go(machine: String) = "select_device/$machine"
    }
    data object CardingDashboard : Screen("carding_dashboard")
    data object DfDashboard : Screen("df_dashboard")
    data object FlyerDashboard : Screen("flyer_dashboard")
    data object RingDashboard : Screen("ring_dashboard")
    data object Pid : Screen("pid/{machine}") {
        fun go(machine: String) = "pid/$machine"
    }
    data object Logs : Screen("logs")
    data object Firmware : Screen("firmware")
}

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* permissions handled gracefully inside each screen */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show previous crash info for diagnostics
        val crashPrefs = getSharedPreferences("gen4_crash", Context.MODE_PRIVATE)
        val lastCrash = crashPrefs.getString("last_crash", null)
        if (lastCrash != null) {
            crashPrefs.edit().remove("last_crash").apply()
            val shortMsg = lastCrash.lines().take(4).joinToString("\n")
            Toast.makeText(this, "Prev crash:\n$shortMsg", Toast.LENGTH_LONG).show()
        }

        val app = application as Gen4SpinningApp
        setContent {
            Gen4SpinningTheme {
                AppNavHost(app.repository)
            }
        }

        // Request Bluetooth permissions after UI is ready
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(perms)
    }
}

/**
 * Opens [route] with nothing behind it. Popping up to SelectMachine is not enough: a dashboard has
 * already removed it from the history, so the pop does nothing and the old dashboard stays alive
 * underneath, reappearing on Back and still sending page requests to whatever machine is connected.
 */
private fun NavController.navigateAsRoot(route: String) = navigate(route) {
    popUpTo(graph.id) { inclusive = true }
    launchSingleTop = true
}

@Composable
internal fun AppNavHost(repository: BtSessionRepository) {
    var splashDone by rememberSaveable { mutableStateOf(false) }
    val navController = rememberNavController()
    val machineArg = navArgument("machine") { type = NavType.StringType }

    if (!splashDone) {
        SplashScreen(onDone = { splashDone = true })
        return
    }

    NavHost(navController = navController, startDestination = Screen.SelectMachine.route) {

        composable(Screen.SelectMachine.route) {
            SelectMachineScreen(
                onMachineSelected = { machine ->
                    navController.navigate(Screen.Bluetooth.go(machine))
                },
                onNavigateLogs = { navController.navigate(Screen.Logs.route) },
                onNavigateFirmware = { navController.navigate(Screen.Firmware.route) },
            )
        }

        composable(Screen.Firmware.route) {
            FirmwareUpdateScreen(repository = repository, onBack = { navController.popBackStack() })
        }

        composable(Screen.Bluetooth.route, arguments = listOf(machineArg)) { back ->
            val machine = back.arguments?.getString("machine") ?: return@composable
            BluetoothScreen(
                machine = machine,
                repository = repository,
                onSelectDevice = { navController.navigate(Screen.SelectDevice.go(machine)) },
                onConnected = {
                    val dest = when (machine) {
                        "carding" -> Screen.CardingDashboard.route
                        "df"      -> Screen.DfDashboard.route
                        "flyer"   -> Screen.FlyerDashboard.route
                        "ring"    -> Screen.RingDashboard.route
                        else      -> Screen.SelectMachine.route
                    }
                    navController.navigateAsRoot(dest)
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Screen.SelectDevice.route, arguments = listOf(machineArg)) { back ->
            val machine = back.arguments?.getString("machine") ?: return@composable
            SelectDeviceScreen(
                machine = machine,
                repository = repository,
                onDeviceSelected = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
            )
        }

        composable(Screen.CardingDashboard.route) {
            CardingDashboard(
                repository = repository,
                onDisconnect = { navController.navigateAsRoot(Screen.SelectMachine.route) },
                onNavigatePid = { navController.navigate(Screen.Pid.go("carding")) },
                onNavigateLogs = { navController.navigate(Screen.Logs.route) },
            )
        }

        composable(Screen.DfDashboard.route) {
            DfDashboard(
                repository = repository,
                onDisconnect = { navController.navigateAsRoot(Screen.SelectMachine.route) },
                onNavigatePid = { navController.navigate(Screen.Pid.go("df")) },
                onNavigateLogs = { navController.navigate(Screen.Logs.route) },
            )
        }

        composable(Screen.FlyerDashboard.route) {
            FlyerDashboard(
                repository = repository,
                onDisconnect = { navController.navigateAsRoot(Screen.SelectMachine.route) },
                onNavigatePid = { navController.navigate(Screen.Pid.go("flyer")) },
                onNavigateLogs = { navController.navigate(Screen.Logs.route) },
            )
        }

        composable(Screen.RingDashboard.route) {
            RingDashboard(
                repository = repository,
                onDisconnect = { navController.navigateAsRoot(Screen.SelectMachine.route) },
                onNavigatePid = { navController.navigate(Screen.Pid.go("ring")) },
                onNavigateLogs = { navController.navigate(Screen.Logs.route) },
            )
        }

        composable(Screen.Logs.route) {
            LogsScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Pid.route, arguments = listOf(machineArg)) { back ->
            val machine = back.arguments?.getString("machine") ?: return@composable
            PidScreen(
                machine = machine,
                repository = repository,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
