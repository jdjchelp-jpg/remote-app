package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.ViewComfy
import androidx.compose.material.icons.rounded.ViewCompact
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ActionCategory
import com.example.model.ActionSupport
import com.example.model.ConnectionStatus
import com.example.model.DeviceFormFactor
import com.example.model.DevicePlatform
import com.example.model.PairingType
import com.example.model.RemoteAction
import com.example.model.RemoteLayoutStyle
import com.example.model.RemoteProfile
import com.example.protocol.UnifiedRemoteCatalog
import com.example.ui.components.AmbientBackdropCanvas
import com.example.ui.components.ExpressiveActionButton
import com.example.ui.components.ExpressiveDPadCluster
import com.example.ui.components.VerticalRockerPill
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.KeyColorBlue
import com.example.ui.theme.KeyColorGreen
import com.example.ui.theme.KeyColorRed
import com.example.ui.theme.KeyColorYellow
import com.example.ui.theme.StatusExperimentalAmber
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.viewmodel.BeamRemoteUiState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen(
    state: BeamRemoteUiState,
    onSelectProfile: (Long) -> Unit,
    onToggleLayout: () -> Unit,
    onConnect: () -> Unit,
    onSubmitPairing: (String) -> Unit,
    onDismissPairing: () -> Unit,
    onTriggerAction: (RemoteAction) -> Unit,
    onHostTvAction: (String) -> Unit,
    onSendText: (String) -> Unit,
    onSendWol: (RemoteProfile) -> Unit,
    onUpdateCustomMapping: (String, String?) -> Unit,
    onOpenDoctor: (RemoteProfile) -> Unit,
    onNavigateToDevices: () -> Unit,
    allTemplates: List<UnifiedRemoteCatalog.ActionTemplate>,
    modifier: Modifier = Modifier
) {
    val active = state.activeProfile
    var showTextSheet by remember { mutableStateOf(false) }
    var showMappingSheet by remember { mutableStateOf(false) }

    if (active == null) {
        EmptyRemoteState(
            onNavigateToDevices = onNavigateToDevices,
            modifier = modifier
        )
        return
    }

    val actionMap = remember(state.actions) { state.actions.associateBy { it.id } }
    val deckBackdrop = rememberLayerBackdrop()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Dedicated background layer behind remote controls for zero-cycle Liquid Glass refraction
        AmbientBackdropCanvas(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(deckBackdrop)
        )

        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header: Profile Selector + Connection Chip + Layout Toggle
            RemoteHeaderCard(
                activeProfile = active,
                allProfiles = state.profiles,
                connectionStatus = state.connectionStatus,
                onSelectProfile = onSelectProfile,
                onConnect = onConnect,
                onWakeOnLan = { onSendWol(active) },
                onOpenDoctor = { onOpenDoctor(active) }
            )

            // 2. Host TV Companion Strip (when active profile is a streaming stick linked to a TV)
            if (active.formFactor == DeviceFormFactor.STREAMING_STICK) {
                HostTvCompanionStrip(
                    streamingDeviceName = active.name,
                    hostTv = state.linkedHostTvProfile,
                    onHostTvAction = onHostTvAction,
                    onConfigureLink = onNavigateToDevices
                )
            }

            // 3. Vega OS Experimental Honest Notice
            if (active.platform == DevicePlatform.VEGA_OS) {
                VegaExperimentalNotice(
                    onRunDoctor = { onOpenDoctor(active) }
                )
            }

            // 4. Layout Mode Toggle & Quick Utilities (Text / Mapping)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.weight(1f)
                ) {
                    val isCompact = active.preferredLayout == RemoteLayoutStyle.COMPACT_MODERN
                    SegmentedButton(
                        selected = isCompact,
                        onClick = { if (!isCompact) onToggleLayout() },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Rounded.ViewCompact, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("layout_compact_btn")
                    ) {
                        Text("Compact", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = !isCompact,
                        onClick = { if (isCompact) onToggleLayout() },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Rounded.ViewComfy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("layout_classic_btn")
                    ) {
                        Text("Classic", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = { showTextSheet = true },
                    enabled = active.platform.supportsTextInput,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("open_keyboard_btn")
                ) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = "TV Keyboard", modifier = Modifier.size(18.dp))
                }

                Spacer(Modifier.width(6.dp))

                FilledTonalButton(
                    onClick = { showMappingSheet = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("open_mapping_btn")
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Custom button mappings", modifier = Modifier.size(18.dp))
                }
            }

            // 5. Unified Remote Deck (Compact/Modern vs Full Classic over the same RemoteAction list)
            if (active.preferredLayout == RemoteLayoutStyle.COMPACT_MODERN) {
                CompactModernDeck(
                    actionMap = actionMap,
                    allActions = state.actions,
                    favoriteIds = active.favoriteActionIds,
                    showUnsupported = state.settings.showUnsupportedActions,
                    hapticsEnabled = state.settings.hapticsEnabled,
                    backdrop = deckBackdrop,
                    useLiquidGlass = state.settings.useLiquidGlass,
                    onTrigger = onTriggerAction
                )
            } else {
                FullClassicDeck(
                    actionMap = actionMap,
                    allActions = state.actions,
                    showUnsupported = state.settings.showUnsupportedActions,
                    hapticsEnabled = state.settings.hapticsEnabled,
                    backdrop = deckBackdrop,
                    useLiquidGlass = state.settings.useLiquidGlass,
                    onTrigger = onTriggerAction
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    // Pairing Modal
    val pairingStatus = state.connectionStatus as? ConnectionStatus.PairingRequired
    if (pairingStatus != null) {
        PairingChallengeDialog(
            challenge = pairingStatus.challenge,
            deviceName = active.name,
            onSubmit = onSubmitPairing,
            onDismiss = onDismissPairing
        )
    }

    // Direct Text Input Sheet
    if (showTextSheet) {
        TextInputSheet(
            deviceName = active.name,
            onSendText = {
                onSendText(it)
                showTextSheet = false
            },
            onDismiss = { showTextSheet = false }
        )
    }

    // Custom Button Mapping Sheet
    if (showMappingSheet) {
        CustomMappingSheet(
            profile = active,
            actions = state.actions,
            allTemplates = allTemplates,
            onSaveMapping = onUpdateCustomMapping,
            onDismiss = { showMappingSheet = false }
        )
    }
}

@Composable
private fun RemoteHeaderCard(
    activeProfile: RemoteProfile,
    allProfiles: List<RemoteProfile>,
    connectionStatus: ConnectionStatus,
    onSelectProfile: (Long) -> Unit,
    onConnect: () -> Unit,
    onWakeOnLan: () -> Unit,
    onOpenDoctor: () -> Unit
) {
    var profileMenuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { profileMenuExpanded = true }
                            .testTag("profile_switcher_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tv,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeProfile.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeProfile.platform.displayName} • ${activeProfile.hostIp}:${activeProfile.port}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Switch profile",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = profileMenuExpanded,
                        onDismissRequest = { profileMenuExpanded = false }
                    ) {
                        allProfiles.forEach { p ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(p.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${p.platform.displayName} (${p.hostIp})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    profileMenuExpanded = false
                                    onSelectProfile(p.id)
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                IconButton(
                    onClick = onOpenDoctor,
                    modifier = Modifier.testTag("header_doctor_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MedicalServices,
                        contentDescription = "Run Connection Doctor",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ConnectionStatusBadge(
                    status = connectionStatus,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (activeProfile.platform.supportsWakeOnLan && activeProfile.macAddress.isNotBlank()) {
                    IconButton(
                        onClick = onWakeOnLan,
                        modifier = Modifier.testTag("wol_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Send Wake-on-LAN",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onConnect,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("connect_profile_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (connectionStatus is ConnectionStatus.Connected) "Reconnect" else "Connect",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusBadge(
    status: ConnectionStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon, text) = when (status) {
        is ConnectionStatus.Connected -> Quad(
            StatusVerifiedGreen.copy(alpha = 0.16f),
            StatusVerifiedGreen,
            Icons.Rounded.CheckCircle,
            status.detail
        )
        is ConnectionStatus.Connecting -> Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.CastConnected,
            status.detail
        )
        is ConnectionStatus.PairingRequired -> Quad(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.WarningAmber,
            "Pairing required"
        )
        is ConnectionStatus.DiscoveredUncontrollable -> Quad(
            StatusExperimentalAmber.copy(alpha = 0.18f),
            StatusExperimentalAmber,
            Icons.Rounded.WarningAmber,
            "Discovered — control unverified"
        )
        is ConnectionStatus.Error -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.ErrorOutline,
            status.message
        )
        ConnectionStatus.Disconnected -> Quad(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.Devices,
            "Tap Connect to open session"
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HostTvCompanionStrip(
    streamingDeviceName: String,
    hostTv: RemoteProfile?,
    onHostTvAction: (String) -> Unit,
    onConfigureLink: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hostTv != null) "Host TV: ${hostTv.name}" else "Streaming Stick Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = if (hostTv != null) {
                        "TV Power & HDMI routed separately from $streamingDeviceName"
                    } else {
                        "Link a TV profile in Devices to control TV Power & HDMI input"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
            if (hostTv != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { onHostTvAction("power") },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("TV Power", style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(
                        onClick = { onHostTvAction("input") },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("HDMI", style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                TextButton(onClick = onConfigureLink) {
                    Text("Link TV")
                }
            }
        }
    }
}

@Composable
private fun VegaExperimentalNotice(
    onRunDoctor: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, StatusExperimentalAmber)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = StatusExperimentalAmber,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Vega OS (Experimental Provider)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = "Linux-based OS. Discovery is reported separately from control; ADB and Android TV Remote v2 fallbacks are blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            TextButton(onClick = onRunDoctor) {
                Text("Doctor")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactModernDeck(
    actionMap: Map<String, RemoteAction>,
    allActions: List<RemoteAction>,
    favoriteIds: List<String>,
    showUnsupported: Boolean,
    hapticsEnabled: Boolean,
    backdrop: Backdrop,
    useLiquidGlass: Boolean,
    onTrigger: (RemoteAction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Utility Row: Power (differentiated coral), Source, Mute
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actionMap["power"]?.let { power ->
                ExpressiveActionButton(
                    action = power,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
            }
            actionMap["input"]?.let { input ->
                if (showUnsupported || input.support != ActionSupport.UNSUPPORTED) {
                    ExpressiveActionButton(
                        action = input,
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            actionMap["mute"]?.let { mute ->
                ExpressiveActionButton(
                    action = mute,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Expressive D-Pad flanked by Vol & Ch Rockers on wide containers, stacked cleanly on compact
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth >= 390.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VerticalRockerPill(
                        title = "VOL",
                        upAction = actionMap["vol_up"],
                        downAction = actionMap["vol_down"],
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        backdrop = backdrop,
                        useLiquidGlass = useLiquidGlass
                    )
                    ExpressiveDPadCluster(
                        upAction = actionMap["dpad_up"],
                        downAction = actionMap["dpad_down"],
                        leftAction = actionMap["dpad_left"],
                        rightAction = actionMap["dpad_right"],
                        okAction = actionMap["ok"],
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        diameter = 220.dp,
                        backdrop = backdrop,
                        useLiquidGlass = useLiquidGlass
                    )
                    VerticalRockerPill(
                        title = "CH",
                        upAction = actionMap["ch_up"],
                        downAction = actionMap["ch_down"],
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        backdrop = backdrop,
                        useLiquidGlass = useLiquidGlass
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ExpressiveDPadCluster(
                        upAction = actionMap["dpad_up"],
                        downAction = actionMap["dpad_down"],
                        leftAction = actionMap["dpad_left"],
                        rightAction = actionMap["dpad_right"],
                        okAction = actionMap["ok"],
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        diameter = 224.dp,
                        backdrop = backdrop,
                        useLiquidGlass = useLiquidGlass
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        VerticalRockerPill(
                            title = "VOL",
                            upAction = actionMap["vol_up"],
                            downAction = actionMap["vol_down"],
                            hapticsEnabled = hapticsEnabled,
                            onTrigger = onTrigger,
                            backdrop = backdrop,
                            useLiquidGlass = useLiquidGlass
                        )
                        VerticalRockerPill(
                            title = "CH",
                            upAction = actionMap["ch_up"],
                            downAction = actionMap["ch_down"],
                            hapticsEnabled = hapticsEnabled,
                            onTrigger = onTrigger,
                            backdrop = backdrop,
                            useLiquidGlass = useLiquidGlass
                        )
                    }
                }
            }
        }

        // Core Navigation Row: Back, Home, Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf("back", "home", "menu").forEach { id ->
                actionMap[id]?.let { act ->
                    ExpressiveActionButton(
                        action = act,
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Media Playback Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("rewind", "play_pause", "fast_forward").forEach { id ->
                actionMap[id]?.let { act ->
                    ExpressiveActionButton(
                        action = act,
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Optional / Virtual Quick Chips (favorites + platform virtual actions)
        val optionalActions = allActions.filter {
            it.category == ActionCategory.SYSTEM_VIRTUAL || favoriteIds.contains(it.id)
        }.distinctBy { it.id }.filter {
            showUnsupported || it.support != ActionSupport.UNSUPPORTED
        }

        if (optionalActions.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Optional & Virtual Keys",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    optionalActions.forEach { act ->
                        ExpressiveActionButton(
                            action = act,
                            hapticsEnabled = hapticsEnabled,
                            onTrigger = onTrigger,
                            showSupportTag = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullClassicDeck(
    actionMap: Map<String, RemoteAction>,
    allActions: List<RemoteAction>,
    showUnsupported: Boolean,
    hapticsEnabled: Boolean,
    backdrop: Backdrop,
    useLiquidGlass: Boolean,
    onTrigger: (RemoteAction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Top hardware row: Power, Source, Info, Mute
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            actionMap["power"]?.let {
                ExpressiveActionButton(
                    action = it,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            listOf("input", "info", "mute").forEach { id ->
                actionMap[id]?.let { act ->
                    if (showUnsupported || act.support != ActionSupport.UNSUPPORTED) {
                        ExpressiveActionButton(
                            action = act,
                            hapticsEnabled = hapticsEnabled,
                            onTrigger = onTrigger,
                            showSupportTag = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Classic Number Pad (1-9, 0)
        val numRows = listOf(
            listOf("num_1", "num_2", "num_3"),
            listOf("num_4", "num_5", "num_6"),
            listOf("num_7", "num_8", "num_9"),
            listOf("channel_list", "num_0", "exit")
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            numRows.forEach { rowIds ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowIds.forEach { id ->
                        actionMap[id]?.let { act ->
                            ExpressiveActionButton(
                                action = act,
                                hapticsEnabled = hapticsEnabled,
                                onTrigger = onTrigger,
                                showSupportTag = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 3. Rockers + D-Pad
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalRockerPill(
                title = "VOL",
                upAction = actionMap["vol_up"],
                downAction = actionMap["vol_down"],
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                backdrop = backdrop,
                useLiquidGlass = useLiquidGlass
            )
            ExpressiveDPadCluster(
                upAction = actionMap["dpad_up"],
                downAction = actionMap["dpad_down"],
                leftAction = actionMap["dpad_left"],
                rightAction = actionMap["dpad_right"],
                okAction = actionMap["ok"],
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                diameter = 200.dp,
                backdrop = backdrop,
                useLiquidGlass = useLiquidGlass
            )
            VerticalRockerPill(
                title = "CH",
                upAction = actionMap["ch_up"],
                downAction = actionMap["ch_down"],
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                backdrop = backdrop,
                useLiquidGlass = useLiquidGlass
            )
        }

        // 4. Nav + Guide/Tools/Smart Hub
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("back", "home", "menu", "guide").forEach { id ->
                actionMap[id]?.let { act ->
                    ExpressiveActionButton(
                        action = act,
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        showSupportTag = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 5. Colored A/B/C/D Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val colorPairs = listOf(
                "color_red" to KeyColorRed,
                "color_green" to KeyColorGreen,
                "color_yellow" to KeyColorYellow,
                "color_blue" to KeyColorBlue
            )
            colorPairs.forEach { (id, tint) ->
                actionMap[id]?.let { act ->
                    if (showUnsupported || act.support != ActionSupport.UNSUPPORTED) {
                        ExpressiveActionButton(
                            action = act,
                            hapticsEnabled = hapticsEnabled,
                            onTrigger = onTrigger,
                            containerColor = tint.copy(alpha = 0.2f),
                            contentColor = tint,
                            showSupportTag = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 6. Media Transport Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("prev", "rewind", "play_pause", "stop", "fast_forward", "next").forEach { id ->
                actionMap[id]?.let { act ->
                    ExpressiveActionButton(
                        action = act,
                        hapticsEnabled = hapticsEnabled,
                        onTrigger = onTrigger,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 7. Virtual Manufacturer Keys (E-Manual, History, Smart Hub, Tools)
        val virtualExtras = allActions.filter {
            it.id in listOf("smart_hub", "tools", "e_manual", "history")
        }.filter { showUnsupported || it.support != ActionSupport.UNSUPPORTED }

        if (virtualExtras.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Virtual Manufacturer Actions",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    virtualExtras.forEach { act ->
                        ExpressiveActionButton(
                            action = act,
                            hapticsEnabled = hapticsEnabled,
                            onTrigger = onTrigger,
                            showSupportTag = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyRemoteState(
    onNavigateToDevices: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Text(
                    text = "No TV or Streamer Selected",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Scan your Wi-Fi network or add a TV / streaming stick profile by IP in Devices & Diagnostics to start controlling.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onNavigateToDevices,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_go_to_devices_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Discover or Add Device")
                }
            }
        }
    }
}

@Composable
private fun PairingChallengeDialog(
    challenge: com.example.model.PairingChallenge,
    deviceName: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    val needsText = challenge.type == PairingType.PIN_CODE || challenge.type == PairingType.PSK_SECRET

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(challenge.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$deviceName: ${challenge.instructions}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (needsText) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = {
                            Text(if (challenge.type == PairingType.PSK_SECRET) "Pre-Shared Key" else "PIN / Code")
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_pin_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(code) },
                enabled = !needsText || code.isNotBlank(),
                modifier = Modifier.testTag("pairing_confirm_btn")
            ) {
                Text(if (needsText) "Verify & Pair" else "I Accepted on TV")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextInputSheet(
    deviceName: String,
    onSendText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Send Text to $deviceName",
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Search query or text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Close") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSendText(text) },
                    enabled = text.isNotBlank()
                ) {
                    Text("Send to TV")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomMappingSheet(
    profile: RemoteProfile,
    actions: List<RemoteAction>,
    allTemplates: List<UnifiedRemoteCatalog.ActionTemplate>,
    onSaveMapping: (String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = "Button Mappings — ${profile.name}",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Remap optional/virtual keys to any supported target command for this profile.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(actions, key = { it.id }) { action ->
                    var expanded by remember { mutableStateOf(false) }
                    val mappedId = profile.customMappings[action.id]
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(action.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = mappedId?.let { "Mapped -> $it" }
                                        ?: "${action.support.badgeText}${action.mappedNote?.let { " ($it)" }.orEmpty()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box {
                                OutlinedButton(onClick = { expanded = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Map")
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Reset to Default") },
                                        onClick = {
                                            expanded = false
                                            onSaveMapping(action.id, null)
                                        }
                                    )
                                    allTemplates.forEach { target ->
                                        DropdownMenuItem(
                                            text = { Text("-> ${target.label}") },
                                            onClick = {
                                                expanded = false
                                                onSaveMapping(action.id, target.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
