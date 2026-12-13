package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.network.LocalNetworkManager
import com.example.ui.screens.ConnectionDoctorSheet
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.TrackpadScreen
import com.example.ui.theme.BeamRemoteTheme
import com.example.ui.viewmodel.BeamRemoteViewModel

enum class TopRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    REMOTE("remote", "Remote", Icons.Filled.SettingsRemote, Icons.Outlined.SettingsRemote),
    TRACKPAD("trackpad", "Trackpad", Icons.Filled.TouchApp, Icons.Outlined.TouchApp),
    DEVICES("devices", "Devices", Icons.Filled.Devices, Icons.Outlined.Devices)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: BeamRemoteViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            BeamRemoteTheme(dynamicColor = uiState.settings.useDynamicColors) {
                BeamRemoteApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun BeamRemoteApp(viewModel: BeamRemoteViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Version-aware runtime permission launcher for API 37+ ACCESS_LOCAL_NETWORK
    val localNetworkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val activity = context as? Activity
        val showRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                LocalNetworkManager.PERMISSION_ACCESS_LOCAL_NETWORK
            )
        viewModel.onLocalNetworkPermissionResult(granted, showRationale)
    }

    // Lifecycle awareness for MulticastLock, NetworkCallback, and socket hygiene
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onForeground()
                Lifecycle.Event.ON_PAUSE -> viewModel.onBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.lastFeedback) {
        val msg = state.lastFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateTopLevel: (TopRoute) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        TopRoute.entries.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail {
                        TopRoute.entries.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = TopRoute.REMOTE.route
                    ) {
                        composable(TopRoute.REMOTE.route) {
                            RemoteScreen(
                                state = state,
                                onSelectProfile = viewModel::selectProfile,
                                onToggleLayout = viewModel::toggleRemoteLayout,
                                onConnect = viewModel::connectActiveProfile,
                                onSubmitPairing = viewModel::submitPairingInput,
                                onDismissPairing = viewModel::dismissPairingPrompt,
                                onTriggerAction = { action -> viewModel.sendAction(action) },
                                onHostTvAction = viewModel::sendActionToLinkedHostTv,
                                onSendText = viewModel::sendText,
                                onSendWol = viewModel::sendWakeOnLan,
                                onUpdateCustomMapping = viewModel::updateCustomMapping,
                                onOpenDoctor = viewModel::runConnectionDoctor,
                                onNavigateToDevices = { navigateTopLevel(TopRoute.DEVICES) },
                                allTemplates = viewModel.allCanonicalActions()
                            )
                        }
                        composable(TopRoute.TRACKPAD.route) {
                            TrackpadScreen(
                                state = state,
                                onTriggerAction = { action -> viewModel.sendAction(action) },
                                onSendText = viewModel::sendText,
                                onNavigateToDevices = { navigateTopLevel(TopRoute.DEVICES) }
                            )
                        }
                        composable(TopRoute.DEVICES.route) {
                            DevicesScreen(
                                state = state,
                                onRequestLocalNetworkPermission = {
                                    if (state.networkHealth.requiresLocalNetworkPermission) {
                                        localNetworkPermissionLauncher.launch(
                                            LocalNetworkManager.PERMISSION_ACCESS_LOCAL_NETWORK
                                        )
                                    }
                                },
                                onOpenAppSettings = {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                },
                                onStartDiscovery = viewModel::startDiscovery,
                                onStopDiscovery = viewModel::stopDiscovery,
                                onProbeManualIp = viewModel::probeManualIp,
                                onSaveDiscovered = viewModel::saveDiscoveredAsProfile,
                                onInspectDiscovered = viewModel::openDiagnosticsForDiscovered,
                                onSelectProfile = { id ->
                                    viewModel.selectProfile(id)
                                    navigateTopLevel(TopRoute.REMOTE)
                                },
                                onSaveProfile = { profile -> viewModel.saveProfile(profile, activate = true) },
                                onDeleteProfile = viewModel::deleteProfile,
                                onRunDoctor = viewModel::runConnectionDoctor,
                                onSendWol = viewModel::sendWakeOnLan,
                                onToggleHaptics = viewModel::setHapticsEnabled,
                                onToggleShowUnsupported = viewModel::setShowUnsupportedActions,
                                onToggleDynamicColors = viewModel::setUseDynamicColors
                            )
                        }
                    }
                }
            }
        }
    }

    // Connection Doctor Modal Sheet
    if (state.diagnosticReport != null || state.isRunningDiagnostics) {
        ConnectionDoctorSheet(
            targetTitle = state.diagnosticTargetTitle.orEmpty(),
            report = state.diagnosticReport,
            isRunning = state.isRunningDiagnostics,
            onDismiss = viewModel::dismissConnectionDoctor
        )
    }
}
