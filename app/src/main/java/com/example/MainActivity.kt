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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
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
import com.example.ui.components.AmbientBackdropCanvas
import com.example.ui.components.GlassNavItem
import com.example.ui.components.InteractiveGlassBottomBar
import com.example.ui.screens.ConnectionDoctorSheet
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.TrackpadScreen
import com.example.ui.theme.BeamRemoteTheme
import com.example.ui.viewmodel.BeamRemoteViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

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
    val selectedRoute = TopRoute.entries.firstOrNull { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }?.route ?: TopRoute.REMOTE.route

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val glassNavItems = remember {
        TopRoute.entries.map {
            GlassNavItem(
                route = it.route,
                label = it.label,
                selectedIcon = it.selectedIcon,
                unselectedIcon = it.unselectedIcon
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val rootBackdrop = rememberLayerBackdrop()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (useNavigationRail) 12.dp else 88.dp)
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Background + main content captured by rootBackdrop so the floating Glass Bottom Bar refracts real content scrolling underneath
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(rootBackdrop)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(modifier = Modifier.statusBarsPadding()) {
                            TopRoute.entries.forEach { dest ->
                                val selected = dest.route == selectedRoute
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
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

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                    ) {
                        AmbientBackdropCanvas()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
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
                                        onNavigateToDevices = { navigateTopLevel(TopRoute.DEVICES.route) },
                                        allTemplates = viewModel.allCanonicalActions()
                                    )
                                }
                                composable(TopRoute.TRACKPAD.route) {
                                    TrackpadScreen(
                                        state = state,
                                        onTriggerAction = { action -> viewModel.sendAction(action) },
                                        onSendText = viewModel::sendText,
                                        onSelectTrackpadSpeed = viewModel::setTrackpadSpeed,
                                        onNavigateToDevices = { navigateTopLevel(TopRoute.DEVICES.route) }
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
                                            navigateTopLevel(TopRoute.REMOTE.route)
                                        },
                                        onSaveProfile = { profile -> viewModel.saveProfile(profile, activate = true) },
                                        onDeleteProfile = viewModel::deleteProfile,
                                        onRunDoctor = viewModel::runConnectionDoctor,
                                        onSendWol = viewModel::sendWakeOnLan,
                                        onToggleHaptics = viewModel::setHapticsEnabled,
                                        onToggleShowUnsupported = viewModel::setShowUnsupportedActions,
                                        onToggleDynamicColors = viewModel::setUseDynamicColors,
                                        onToggleLiquidGlass = viewModel::setUseLiquidGlass
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Interactive Liquid Glass Bottom Bar sampling rootBackdrop
                if (!useNavigationRail) {
                    InteractiveGlassBottomBar(
                        items = glassNavItems,
                        selectedRoute = selectedRoute,
                        backdrop = rootBackdrop,
                        useLiquidGlass = state.settings.useLiquidGlass,
                        onSelect = navigateTopLevel,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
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
