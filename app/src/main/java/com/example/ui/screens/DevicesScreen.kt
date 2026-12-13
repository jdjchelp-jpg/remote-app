package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DeviceFormFactor
import com.example.model.DevicePlatform
import com.example.model.DiscoveredDevice
import com.example.model.DriverSupportTier
import com.example.model.NetworkHealthState
import com.example.model.RemoteProfile
import com.example.ui.theme.StatusExperimentalAmber
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.viewmodel.BeamRemoteUiState

@Composable
fun DevicesScreen(
    state: BeamRemoteUiState,
    onRequestLocalNetworkPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onProbeManualIp: (String, DevicePlatform?) -> Unit,
    onSaveDiscovered: (DiscoveredDevice) -> Unit,
    onInspectDiscovered: (DiscoveredDevice) -> Unit,
    onSelectProfile: (Long) -> Unit,
    onSaveProfile: (RemoteProfile) -> Unit,
    onDeleteProfile: (Long) -> Unit,
    onRunDoctor: (RemoteProfile) -> Unit,
    onSendWol: (RemoteProfile) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleShowUnsupported: (Boolean) -> Unit,
    onToggleDynamicColors: (Boolean) -> Unit,
    onToggleLiquidGlass: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showManualProbeDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<RemoteProfile?>(null) }
    var showCreateProfileSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Network & Version-Aware Permission Diagnostics Card
            item {
                NetworkHealthCard(
                    health = state.networkHealth,
                    onRequestPermission = onRequestLocalNetworkPermission,
                    onOpenSettings = onOpenAppSettings
                )
            }

            // 2. Discovery Controls (mDNS + SSDP + Manual IP)
            item {
                DiscoveryControlCard(
                    isScanning = state.isScanning,
                    scanLog = state.scanLog,
                    permissionBlocked = state.networkHealth.requiresLocalNetworkPermission &&
                        !state.networkHealth.isLocalNetworkPermissionGranted,
                    onStartScan = onStartDiscovery,
                    onStopScan = onStopDiscovery,
                    onOpenManualProbe = { showManualProbeDialog = true },
                    onAddManualProfile = { showCreateProfileSheet = true }
                )
            }

            // 3. Discovered Devices List (Explicitly separates discovery vs confirmed control)
            if (state.discoveredDevices.isNotEmpty()) {
                item {
                    Text(
                        text = "Discovered on Local Network (${state.discoveredDevices.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(state.discoveredDevices, key = { it.id }) { device ->
                    DiscoveredDeviceCard(
                        device = device,
                        onAddProfile = { onSaveDiscovered(device) },
                        onInspect = { onInspectDiscovered(device) }
                    )
                }
            }

            // 4. Saved Remote Profiles
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saved Remote Profiles (${state.profiles.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(
                        onClick = { showCreateProfileSheet = true },
                        modifier = Modifier.testTag("add_profile_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Profile")
                    }
                }
            }

            if (state.profiles.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No saved profiles yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Run Scan Wi-Fi above or tap New Profile to add your Samsung J5200, Samsung Tizen, Sony Bravia, Fire TV, Android TV, LG webOS, Roku, Vizio, or Apple TV.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.profiles, key = { it.id }) { profile ->
                    val isActive = state.activeProfile?.id == profile.id
                    val linkedTv = profile.linkedTvProfileId?.let { id ->
                        state.profiles.firstOrNull { it.id == id }
                    }
                    SavedProfileCard(
                        profile = profile,
                        linkedTvName = linkedTv?.name,
                        isActive = isActive,
                        onActivate = { onSelectProfile(profile.id) },
                        onEdit = { editingProfile = profile },
                        onDoctor = { onRunDoctor(profile) },
                        onWakeOnLan = { onSendWol(profile) },
                        onDelete = { onDeleteProfile(profile.id) }
                    )
                }
            }

            // 5. Protocol Drivers Reference Catalog
            item {
                ProtocolDriversCard(
                    drivers = DevicePlatform.networkDrivers
                )
            }

            // 6. App Preferences (Liquid Glass, Haptics, Unsupported keys, Dynamic color)
            item {
                PreferencesCard(
                    hapticsEnabled = state.settings.hapticsEnabled,
                    showUnsupported = state.settings.showUnsupportedActions,
                    useDynamicColors = state.settings.useDynamicColors,
                    useLiquidGlass = state.settings.useLiquidGlass,
                    onToggleHaptics = onToggleHaptics,
                    onToggleShowUnsupported = onToggleShowUnsupported,
                    onToggleDynamicColors = onToggleDynamicColors,
                    onToggleLiquidGlass = onToggleLiquidGlass
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showManualProbeDialog) {
        ManualIpProbeDialog(
            onProbe = { ip, hint ->
                showManualProbeDialog = false
                onProbeManualIp(ip, hint)
            },
            onDismiss = { showManualProbeDialog = false }
        )
    }

    if (showCreateProfileSheet || editingProfile != null) {
        ProfileEditorSheet(
            initial = editingProfile,
            availableTvs = state.profiles.filter {
                it.formFactor == DeviceFormFactor.TV_DISPLAY && it.id != editingProfile?.id
            },
            onSave = { profile ->
                onSaveProfile(profile)
                showCreateProfileSheet = false
                editingProfile = null
            },
            onDismiss = {
                showCreateProfileSheet = false
                editingProfile = null
            }
        )
    }
}

@Composable
private fun NetworkHealthCard(
    health: NetworkHealthState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val permBlocked = health.requiresLocalNetworkPermission && !health.isLocalNetworkPermissionGranted
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (permBlocked) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (health.isWifiConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = if (health.isWifiConnected) StatusVerifiedGreen else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = health.networkName,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = "API ${health.androidApiLevel} • Target ${health.targetSdkVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "IPv4: ${health.localIpv4 ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "IPv6: ${health.localIpv6?.take(22) ?: "—"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "IR Hardware: ${if (health.hasIrHardware) "Available" else "None (LAN Wi-Fi mode)"} • MulticastLock: ${if (health.isMulticastLockHeld) "Active" else "Idle"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (health.requiresLocalNetworkPermission) {
                if (permBlocked) {
                    Text(
                        text = "Android 17+ requires ACCESS_LOCAL_NETWORK so BeamRemote can run mDNS/SSDP discovery and open local TV sockets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier.testTag("grant_local_net_perm_btn")
                        ) {
                            Text("Grant Local Network")
                        }
                        if (health.shouldShowPermissionRationale) {
                            OutlinedButton(onClick = onOpenSettings) {
                                Text("App Settings")
                            }
                        }
                    }
                } else {
                    Text(
                        text = "ACCESS_LOCAL_NETWORK granted",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusVerifiedGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoveryControlCard(
    isScanning: Boolean,
    scanLog: List<String>,
    permissionBlocked: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onOpenManualProbe: () -> Unit,
    onAddManualProfile: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Local Discovery & Manual IP",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Uses NsdManager (mDNS) and SSDP multicast with automatic MulticastLock lifecycle.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = if (isScanning) onStopScan else onStartScan,
                    enabled = !permissionBlocked,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scan_wifi_btn")
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isScanning) "Stop Scan" else "Scan Wi-Fi")
                }

                FilledTonalButton(
                    onClick = onOpenManualProbe,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("probe_ip_btn")
                ) {
                    Icon(Icons.Rounded.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Probe IP")
                }
            }

            OutlinedButton(
                onClick = onAddManualProfile,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create Custom Profile Manually")
            }

            AnimatedVisibility(visible = scanLog.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        scanLog.takeLast(4).forEach { entry ->
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceCard(
    device: DiscoveredDevice,
    onAddProfile: () -> Unit,
    onInspect: () -> Unit
) {
    val isVega = device.platform == DevicePlatform.VEGA_OS
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = if (isVega) BorderStroke(1.dp, StatusExperimentalAmber) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(device.friendlyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${device.platform.displayName} • ${device.hostIp}:${device.port}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (device.isControlConfirmed) StatusVerifiedGreen.copy(alpha = 0.16f)
                    else StatusExperimentalAmber.copy(alpha = 0.18f)
                ) {
                    Text(
                        text = if (device.isControlConfirmed) "Control Ready" else "Discovered Only",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (device.isControlConfirmed) StatusVerifiedGreen else StatusExperimentalAmber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = device.osEvidence,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onInspect,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.MedicalServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Diagnostics")
                }
                Button(
                    onClick = onAddProfile,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Profile")
                }
            }
        }
    }
}

@Composable
private fun SavedProfileCard(
    profile: RemoteProfile,
    linkedTvName: String?,
    isActive: Boolean,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onDoctor: () -> Unit,
    onWakeOnLan: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onActivate() }
            .testTag("saved_profile_${profile.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Tv,
                        contentDescription = null,
                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            if (isActive) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Active profile",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = "${profile.platform.displayName} • ${profile.hostIp}:${profile.port} • ${profile.formFactor.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete profile",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (linkedTvName != null) {
                Text(
                    text = "Linked Host TV: $linkedTvName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onActivate,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(if (isActive) "Active" else "Use Remote")
                }
                OutlinedButton(
                    onClick = onDoctor,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.MedicalServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Doctor")
                }
                OutlinedButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit profile", modifier = Modifier.size(16.dp))
                }
                if (profile.platform.supportsWakeOnLan && profile.macAddress.isNotBlank()) {
                    OutlinedButton(
                        onClick = onWakeOnLan,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = "Wake on LAN", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtocolDriversCard(
    drivers: List<DevicePlatform>
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.testTag("protocol_drivers_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Protocol drivers", style = MaterialTheme.typography.titleMedium)
            }
            drivers.forEachIndexed { index, driver ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                val (badgeBg, badgeFg) = when (driver.driverSupportTier) {
                    DriverSupportTier.SUPPORTED -> StatusVerifiedGreen.copy(alpha = 0.14f) to StatusVerifiedGreen
                    DriverSupportTier.EXPERIMENTAL -> StatusExperimentalAmber.copy(alpha = 0.16f) to StatusExperimentalAmber
                    DriverSupportTier.DISCOVERY_ONLY -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = driver.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = driver.protocolEndpointsLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = driver.driverSupportTier.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferencesCard(
    hapticsEnabled: Boolean,
    showUnsupported: Boolean,
    useDynamicColors: Boolean,
    useLiquidGlass: Boolean,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleShowUnsupported: (Boolean) -> Unit,
    onToggleDynamicColors: (Boolean) -> Unit,
    onToggleLiquidGlass: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Remote Preferences", style = MaterialTheme.typography.titleMedium)
            }
            ToggleRow("Liquid Glass Surfaces", "Real-time blur & refraction on navigation bar, D-pad, and Trackpad", useLiquidGlass, onToggleLiquidGlass)
            ToggleRow("Haptic Button Feedback", "Tactile pulse on remote presses", hapticsEnabled, onToggleHaptics)
            ToggleRow("Show Unsupported Optional Keys", "Display dimmed E-Manual, History & A/B/C/D keys with support tags", showUnsupported, onToggleShowUnsupported)
            ToggleRow("Android 12+ Dynamic Colors", "Match phone wallpaper palette (Material You)", useDynamicColors, onToggleDynamicColors)
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ManualIpProbeDialog(
    onProbe: (String, DevicePlatform?) -> Unit,
    onDismiss: () -> Unit
) {
    var ip by remember { mutableStateOf("") }
    var selectedHint by remember { mutableStateOf<DevicePlatform?>(null) }
    var dropdownOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Probe Local IP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your TV or streaming stick's IPv4/IPv6 address to test Samsung 55000/8001/8002, Fire OS 8080/5555, Android TV 6466, Vizio 7345/9000, Sony, LG, Roku, and Apple TV.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Device IP (e.g. 192.168.1.42)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_probe_ip_input")
                )
                Box {
                    OutlinedButton(
                        onClick = { dropdownOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedHint?.displayName ?: "Auto-detect protocol (recommended)")
                    }
                    DropdownMenu(expanded = dropdownOpen, onDismissRequest = { dropdownOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Auto-detect all protocols") },
                            onClick = {
                                selectedHint = null
                                dropdownOpen = false
                            }
                        )
                        DevicePlatform.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.displayName) },
                                onClick = {
                                    selectedHint = p
                                    dropdownOpen = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onProbe(ip, selectedHint) },
                enabled = ip.isNotBlank(),
                modifier = Modifier.testTag("confirm_probe_ip_btn")
            ) {
                Text("Run Probe")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorSheet(
    initial: RemoteProfile?,
    availableTvs: List<RemoteProfile>,
    onSave: (RemoteProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var hostIp by remember { mutableStateOf(initial?.hostIp ?: "") }
    var platform by remember { mutableStateOf(initial?.platform ?: DevicePlatform.SAMSUNG_TIZEN) }
    var portText by remember { mutableStateOf((initial?.port ?: platform.defaultPort).toString()) }
    var mac by remember { mutableStateOf(initial?.macAddress ?: "") }
    var model by remember { mutableStateOf(initial?.modelName ?: "") }
    var formFactor by remember { mutableStateOf(initial?.formFactor ?: DeviceFormFactor.TV_DISPLAY) }
    var linkedTvId by remember { mutableStateOf(initial?.linkedTvProfileId) }
    var platformMenu by remember { mutableStateOf(false) }
    var tvLinkMenu by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) "Create Remote Profile" else "Edit ${initial.name}",
                style = MaterialTheme.typography.titleLarge
            )

            // Quick hardware presets matching common living room setups
            if (initial == null) {
                Text("Quick Presets", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        Triple("Samsung J5200 (Legacy)", DevicePlatform.SAMSUNG_LEGACY, DeviceFormFactor.TV_DISPLAY),
                        Triple("Samsung Tizen TV", DevicePlatform.SAMSUNG_TIZEN, DeviceFormFactor.TV_DISPLAY),
                        Triple("Sony Bravia", DevicePlatform.SONY_BRAVIA, DeviceFormFactor.TV_DISPLAY),
                        Triple("Android TV Stick", DevicePlatform.ANDROID_TV, DeviceFormFactor.STREAMING_STICK),
                        Triple("Fire TV Stick (LAN)", DevicePlatform.FIRE_OS_LAN, DeviceFormFactor.STREAMING_STICK),
                        Triple("Apple TV", DevicePlatform.APPLE_TV, DeviceFormFactor.STREAMING_STICK),
                        Triple("Vizio SmartCast", DevicePlatform.VIZIO_SMARTCAST, DeviceFormFactor.TV_DISPLAY),
                        Triple("Vega OS (Experimental)", DevicePlatform.VEGA_OS, DeviceFormFactor.STREAMING_STICK)
                    )
                    presets.forEach { (label, plat, ff) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable {
                                name = label
                                platform = plat
                                formFactor = ff
                                portText = plat.defaultPort.toString()
                            }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Profile Name (e.g. Samsung Living Room TV)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hostIp,
                    onValueChange = { hostIp = it },
                    label = { Text("Host IP") },
                    singleLine = true,
                    modifier = Modifier.weight(2f).testTag("profile_ip_input")
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Box {
                OutlinedButton(
                    onClick = { platformMenu = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Driver: ${platform.displayName}")
                }
                DropdownMenu(expanded = platformMenu, onDismissRequest = { platformMenu = false }) {
                    DevicePlatform.entries.forEach { p ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (p.driverSupportTier != DriverSupportTier.SUPPORTED) {
                                        "${p.displayName} [${p.driverSupportTier.label}]"
                                    } else {
                                        p.displayName
                                    }
                                )
                            },
                            onClick = {
                                platform = p
                                portText = p.defaultPort.toString()
                                formFactor = when (p) {
                                    DevicePlatform.ANDROID_TV, DevicePlatform.FIRE_OS_LAN,
                                    DevicePlatform.FIRE_OS_ADB, DevicePlatform.VEGA_OS,
                                    DevicePlatform.APPLE_TV, DevicePlatform.ROKU -> DeviceFormFactor.STREAMING_STICK
                                    else -> DeviceFormFactor.TV_DISPLAY
                                }
                                platformMenu = false
                            }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeviceFormFactor.entries.forEach { ff ->
                    val selected = formFactor == ff
                    FilledTonalButton(
                        onClick = { formFactor = ff },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (selected) "✓ ${ff.label.substringBefore(' ')}" else ff.label.substringBefore(' '),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }

            if (formFactor == DeviceFormFactor.STREAMING_STICK && availableTvs.isNotEmpty()) {
                Box {
                    val linkedName = availableTvs.firstOrNull { it.id == linkedTvId }?.name ?: "None (Optional Host TV Link)"
                    OutlinedButton(
                        onClick = { tvLinkMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Host TV: $linkedName")
                    }
                    DropdownMenu(expanded = tvLinkMenu, onDismissRequest = { tvLinkMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            onClick = { linkedTvId = null; tvLinkMenu = false }
                        )
                        availableTvs.forEach { tv ->
                            DropdownMenuItem(
                                text = { Text("${tv.name} (${tv.hostIp})") },
                                onClick = { linkedTvId = tv.id; tvLinkMenu = false }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = mac,
                onValueChange = { mac = it },
                label = { Text("MAC Address (Optional, for Wake-on-LAN)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Model Number (e.g. UN43J5200AFXZA)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (platform == DevicePlatform.VEGA_OS) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusExperimentalAmber)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Vega OS is experimental: discovery is kept separate from control and never falls back to ADB or Android TV Remote v2.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val port = portText.toIntOrNull() ?: platform.defaultPort
                        val saved = (initial ?: RemoteProfile(
                            name = name.trim(),
                            platform = platform,
                            hostIp = hostIp.trim(),
                            port = port
                        )).copy(
                            name = name.trim().ifBlank { platform.displayName },
                            platform = platform,
                            formFactor = formFactor,
                            hostIp = hostIp.trim(),
                            port = port,
                            secondaryPort = platform.secondaryPort,
                            macAddress = mac.trim(),
                            modelName = model.trim(),
                            linkedTvProfileId = if (formFactor == DeviceFormFactor.STREAMING_STICK) linkedTvId else null
                        )
                        onSave(saved)
                    },
                    enabled = hostIp.isNotBlank(),
                    modifier = Modifier.testTag("save_profile_confirm_btn")
                ) {
                    Text("Save Profile")
                }
            }
        }
    }
}
