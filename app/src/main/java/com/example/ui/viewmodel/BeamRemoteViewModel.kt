package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferencesDataStore
import com.example.data.AppUserSettings
import com.example.data.BeamRemoteDatabase
import com.example.data.RemoteProfileRepository
import com.example.model.ConnectionStatus
import com.example.model.DeviceDiagnosticReport
import com.example.model.DeviceFormFactor
import com.example.model.DevicePlatform
import com.example.model.DiscoveredDevice
import com.example.model.KeyEventPhase
import com.example.model.NetworkHealthState
import com.example.model.RemoteAction
import com.example.model.RemoteLayoutStyle
import com.example.model.RemoteProfile
import com.example.model.TrackpadSpeed
import com.example.network.DiscoveryEngine
import com.example.network.LocalNetworkManager
import com.example.protocol.DriverCommandResult
import com.example.protocol.DriverConnectResult
import com.example.protocol.ProtocolDriverRegistry
import com.example.protocol.UnifiedRemoteCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BeamRemoteUiState(
    val profiles: List<RemoteProfile> = emptyList(),
    val activeProfile: RemoteProfile? = null,
    val linkedHostTvProfile: RemoteProfile? = null,
    val actions: List<RemoteAction> = emptyList(),
    val connectionStatus: ConnectionStatus = ConnectionStatus.Disconnected,
    val networkHealth: NetworkHealthState = NetworkHealthState(),
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val isScanning: Boolean = false,
    val scanLog: List<String> = emptyList(),
    val diagnosticReport: DeviceDiagnosticReport? = null,
    val diagnosticTargetTitle: String? = null,
    val isRunningDiagnostics: Boolean = false,
    val lastFeedback: String? = null,
    val settings: AppUserSettings = AppUserSettings()
)

class BeamRemoteViewModel(application: Application) : AndroidViewModel(application) {

    private val database = BeamRemoteDatabase.getInstance(application)
    private val repository = RemoteProfileRepository(database.remoteProfileDao())
    private val prefs = AppPreferencesDataStore(application)
    val networkManager = LocalNetworkManager(application)
    private val discoveryEngine = DiscoveryEngine(application, networkManager)
    private val driverRegistry = ProtocolDriverRegistry(networkManager)

    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    private val _diagnosticReport = MutableStateFlow<DeviceDiagnosticReport?>(null)
    private val _diagnosticTitle = MutableStateFlow<String?>(null)
    private val _isRunningDiagnostics = MutableStateFlow(false)
    private val _lastFeedback = MutableStateFlow<String?>(null)

    private val _diagnosticState = combine(
        _diagnosticReport,
        _diagnosticTitle,
        _isRunningDiagnostics,
        _lastFeedback
    ) { report, title, running, feedback ->
        DiagnosticBundle(report, title, running, feedback)
    }

    val uiState: StateFlow<BeamRemoteUiState> = combine(
        repository.profiles,
        prefs.settings,
        _connectionStatus,
        networkManager.networkState,
        combine(
            discoveryEngine.discoveredDevices,
            discoveryEngine.isScanning,
            discoveryEngine.scanLog,
            _diagnosticState
        ) { devices, scanning, log, diag ->
            DiscoveryBundle(devices, scanning, log, diag)
        }
    ) { profiles, settings, connStatus, netHealth, discBundle ->
        val active = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()
        val linkedTv = active?.linkedTvProfileId?.let { tvId -> profiles.firstOrNull { it.id == tvId } }
        val actions = if (active != null) {
            driverRegistry.driverFor(active.platform).buildActions(active)
        } else {
            emptyList()
        }
        BeamRemoteUiState(
            profiles = profiles,
            activeProfile = active,
            linkedHostTvProfile = linkedTv,
            actions = actions,
            connectionStatus = connStatus,
            networkHealth = netHealth,
            discoveredDevices = discBundle.devices,
            isScanning = discBundle.scanning,
            scanLog = discBundle.log,
            diagnosticReport = discBundle.diag.report,
            diagnosticTargetTitle = discBundle.diag.title,
            isRunningDiagnostics = discBundle.diag.running,
            lastFeedback = discBundle.diag.feedback,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BeamRemoteUiState()
    )

    init {
        networkManager.startMonitoring()
    }

    override fun onCleared() {
        super.onCleared()
        discoveryEngine.stopDiscovery()
        networkManager.stopMonitoring()
        viewModelScope.launch { driverRegistry.disconnectAll() }
    }

    fun onForeground() {
        networkManager.refreshPermissionsAndLink()
    }

    fun onBackground() {
        discoveryEngine.stopDiscovery()
        networkManager.releaseMulticastLock()
    }

    fun onLocalNetworkPermissionResult(granted: Boolean, showRationale: Boolean) {
        networkManager.updatePermissionResult(granted, showRationale)
        networkManager.refreshPermissionsAndLink()
        if (granted) {
            _lastFeedback.value = "Local network permission granted"
        }
    }

    fun selectProfile(profileId: Long) {
        viewModelScope.launch {
            try {
                driverRegistry.disconnectAll()
                _connectionStatus.value = ConnectionStatus.Disconnected
                prefs.setActiveProfileId(profileId)
                val profile = repository.getProfile(profileId)
                if (profile != null) {
                    connectProfile(profile)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: t.javaClass.simpleName
                _connectionStatus.value = ConnectionStatus.Error(msg)
                _lastFeedback.value = "Profile switch error: $msg"
            }
        }
    }

    fun toggleRemoteLayout() {
        val active = uiState.value.activeProfile ?: return
        val next = if (active.preferredLayout == RemoteLayoutStyle.COMPACT_MODERN) {
            RemoteLayoutStyle.FULL_CLASSIC
        } else {
            RemoteLayoutStyle.COMPACT_MODERN
        }
        viewModelScope.launch {
            try {
                repository.updatePreferredLayout(active.id, next)
                _lastFeedback.value = "Switched to ${next.label} layout"
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Layout update error: ${t.message}"
            }
        }
    }

    fun connectActiveProfile() {
        val active = uiState.value.activeProfile ?: return
        viewModelScope.launch { connectProfile(active) }
    }

    private suspend fun connectProfile(profile: RemoteProfile) {
        val net = networkManager.networkState.value
        if (net.requiresLocalNetworkPermission && !net.isLocalNetworkPermissionGranted) {
            _connectionStatus.value = ConnectionStatus.Error(
                message = "Local Network permission is required on Android 17+ to reach ${profile.hostIp}.",
                permissionBlocked = true
            )
            return
        }

        _connectionStatus.value = ConnectionStatus.Connecting("Connecting to ${profile.name} (${profile.hostIp})…")
        try {
            val driver = driverRegistry.driverFor(profile.platform)
            when (val result = driver.connect(profile)) {
                is DriverConnectResult.Connected -> {
                    val merged = profile.copy(
                        authToken = result.updatedToken ?: profile.authToken,
                        clientKey = result.updatedClientKey ?: profile.clientKey,
                        tlsCertFingerprint = result.updatedTlsFingerprint ?: profile.tlsCertFingerprint,
                        port = result.resolvedPort ?: profile.port,
                        lastConnectedAtMs = System.currentTimeMillis()
                    )
                    if (merged != profile) {
                        repository.saveProfile(merged)
                    }
                    _connectionStatus.value = ConnectionStatus.Connected(result.detail, result.verifiedControl)
                    _lastFeedback.value = result.detail
                }
                is DriverConnectResult.PairingRequired -> {
                    val nextFp = result.observedTlsFingerprint ?: profile.tlsCertFingerprint
                    val nextPort = result.resolvedPort ?: profile.port
                    if (nextFp != profile.tlsCertFingerprint || nextPort != profile.port) {
                        repository.saveProfile(
                            profile.copy(
                                tlsCertFingerprint = nextFp,
                                port = nextPort
                            )
                        )
                    }
                    _connectionStatus.value = ConnectionStatus.PairingRequired(result.challenge)
                }
                is DriverConnectResult.DiscoveredUncontrollable -> {
                    _connectionStatus.value = ConnectionStatus.DiscoveredUncontrollable(result.reason)
                    _lastFeedback.value = result.reason
                }
                is DriverConnectResult.Failed -> {
                    _connectionStatus.value = ConnectionStatus.Error(result.reason)
                    _lastFeedback.value = result.reason
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            _connectionStatus.value = ConnectionStatus.Error("Connection error: $msg")
            _lastFeedback.value = "Connection error: $msg"
        }
    }

    fun submitPairingInput(input: String) {
        val active = uiState.value.activeProfile ?: return
        viewModelScope.launch {
            _connectionStatus.value = ConnectionStatus.Connecting("Verifying pairing with ${active.name}…")
            try {
                val driver = driverRegistry.driverFor(active.platform)
                when (val res = driver.submitPairing(active, input)) {
                    is DriverConnectResult.Connected -> {
                        val merged = active.copy(
                            authToken = res.updatedToken ?: active.authToken,
                            clientKey = res.updatedClientKey ?: active.clientKey,
                            tlsCertFingerprint = res.updatedTlsFingerprint ?: active.tlsCertFingerprint,
                            port = res.resolvedPort ?: active.port,
                            lastConnectedAtMs = System.currentTimeMillis()
                        )
                        repository.saveProfile(merged)
                        _connectionStatus.value = ConnectionStatus.Connected(res.detail, res.verifiedControl)
                        _lastFeedback.value = res.detail
                    }
                    is DriverConnectResult.PairingRequired -> {
                        _connectionStatus.value = ConnectionStatus.PairingRequired(res.challenge)
                    }
                    is DriverConnectResult.DiscoveredUncontrollable -> {
                        _connectionStatus.value = ConnectionStatus.DiscoveredUncontrollable(res.reason)
                    }
                    is DriverConnectResult.Failed -> {
                        _connectionStatus.value = ConnectionStatus.Error(res.reason)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: t.javaClass.simpleName
                _connectionStatus.value = ConnectionStatus.Error("Pairing error: $msg")
                _lastFeedback.value = "Pairing error: $msg"
            }
        }
    }

    fun dismissPairingPrompt() {
        _connectionStatus.value = ConnectionStatus.Disconnected
    }

    fun sendAction(action: RemoteAction, phase: KeyEventPhase = KeyEventPhase.CLICK) {
        val active = uiState.value.activeProfile ?: return
        viewModelScope.launch {
            try {
                val driver = driverRegistry.driverFor(active.platform)
                when (val res = driver.sendAction(active, action, phase)) {
                    is DriverCommandResult.Sent -> _lastFeedback.value = res.detail
                    is DriverCommandResult.Unsupported -> _lastFeedback.value = res.reason
                    is DriverCommandResult.Failed -> {
                        _lastFeedback.value = res.reason
                        if (res.requiresReconnect) {
                            _connectionStatus.value = ConnectionStatus.Error(res.reason)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: t.javaClass.simpleName
                _lastFeedback.value = "Command failed: $msg"
                _connectionStatus.value = ConnectionStatus.Error(msg)
            }
        }
    }

    fun sendActionToLinkedHostTv(actionId: String) {
        val hostTv = uiState.value.linkedHostTvProfile ?: return
        val action = driverRegistry.driverFor(hostTv.platform)
            .buildActions(hostTv)
            .firstOrNull { it.id == actionId } ?: return
        viewModelScope.launch {
            try {
                val driver = driverRegistry.driverFor(hostTv.platform)
                val conn = driver.connect(hostTv)
                if (conn is DriverConnectResult.Failed) {
                    _lastFeedback.value = "Host TV (${hostTv.name}): ${conn.reason}"
                    return@launch
                }
                when (val res = driver.sendAction(hostTv, action, KeyEventPhase.CLICK)) {
                    is DriverCommandResult.Sent -> _lastFeedback.value = "Host TV (${hostTv.name}): ${res.detail}"
                    is DriverCommandResult.Unsupported -> _lastFeedback.value = "Host TV: ${res.reason}"
                    is DriverCommandResult.Failed -> _lastFeedback.value = "Host TV error: ${res.reason}"
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Host TV error: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    fun sendText(text: String) {
        val active = uiState.value.activeProfile ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            try {
                val driver = driverRegistry.driverFor(active.platform)
                when (val res = driver.sendText(active, text)) {
                    is DriverCommandResult.Sent -> _lastFeedback.value = res.detail
                    is DriverCommandResult.Unsupported -> _lastFeedback.value = res.reason
                    is DriverCommandResult.Failed -> _lastFeedback.value = res.reason
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Text error: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    fun sendWakeOnLan(profile: RemoteProfile) {
        if (profile.macAddress.isBlank()) {
            _lastFeedback.value = "Add a MAC address in profile settings to use Wake-on-LAN"
            return
        }
        viewModelScope.launch {
            networkManager.sendWakeOnLan(profile.macAddress, profile.hostIp).fold(
                onSuccess = { _lastFeedback.value = "Sent Wake-on-LAN magic packet to ${profile.macAddress}" },
                onFailure = { _lastFeedback.value = "Wake-on-LAN error: ${it.message}" }
            )
        }
    }

    fun startDiscovery() {
        discoveryEngine.startDiscovery(viewModelScope)
    }

    fun stopDiscovery() {
        discoveryEngine.stopDiscovery()
    }

    fun probeManualIp(ip: String, platformHint: DevicePlatform?) {
        viewModelScope.launch {
            try {
                _lastFeedback.value = "Probing $ip across TV & streaming protocols…"
                val found = discoveryEngine.probeManualIp(ip.trim(), platformHint)
                _lastFeedback.value = if (found.isEmpty()) {
                    "No known TV protocol ports answered on $ip"
                } else {
                    "Found ${found.size} service candidate(s) on $ip"
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Probe error: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    fun saveDiscoveredAsProfile(device: DiscoveredDevice) {
        viewModelScope.launch {
            try {
                val cleanHost = networkManager.sanitizeHostForInet(device.hostIp).ifBlank { device.hostIp.trim() }
                val existing = uiState.value.profiles.firstOrNull {
                    it.hostIp == cleanHost && it.platform == device.platform
                }
                val profile = (existing ?: RemoteProfile(
                    name = device.friendlyName,
                    platform = device.platform,
                    formFactor = device.formFactor,
                    hostIp = cleanHost,
                    port = device.port,
                    secondaryPort = device.secondaryPort,
                    macAddress = device.macAddress.orEmpty(),
                    modelName = device.modelName,
                    tlsCertFingerprint = device.tlsFingerprintSha256,
                    lastDiagnosticSummary = if (device.isControlConfirmed) "Discovered (${device.discoveryMethod.label})" else "Discovered only — control unverified"
                )).copy(
                    hostIp = cleanHost,
                    port = device.port,
                    modelName = device.modelName.ifBlank { existing?.modelName.orEmpty() }
                )
                val savedId = repository.saveProfile(profile)
                prefs.setActiveProfileId(savedId)
                _lastFeedback.value = "Saved profile '${profile.name}'"
                connectProfile(profile.copy(id = savedId))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Save profile error: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    fun saveProfile(profile: RemoteProfile, activate: Boolean = true) {
        viewModelScope.launch {
            try {
                val cleanHost = networkManager.sanitizeHostForInet(profile.hostIp).ifBlank { profile.hostIp.trim() }
                val sanitized = profile.copy(hostIp = cleanHost)
                val savedId = repository.saveProfile(sanitized)
                if (activate) {
                    prefs.setActiveProfileId(savedId)
                    connectProfile(sanitized.copy(id = savedId))
                }
                _lastFeedback.value = "Saved '${sanitized.name}'"
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Save profile error: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    fun deleteProfile(profileId: Long) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
            _lastFeedback.value = "Profile deleted"
        }
    }

    fun updateCustomMapping(actionId: String, mappedTargetId: String?) {
        val active = uiState.value.activeProfile ?: return
        viewModelScope.launch {
            val updatedMap = active.customMappings.toMutableMap()
            if (mappedTargetId.isNullOrBlank()) {
                updatedMap.remove(actionId)
            } else {
                updatedMap[actionId] = mappedTargetId
            }
            repository.saveProfile(active.copy(customMappings = updatedMap))
            _lastFeedback.value = "Updated button mapping"
        }
    }

    fun toggleFavoriteAction(actionId: String) {
        val active = uiState.value.activeProfile ?: return
        viewModelScope.launch {
            val favs = active.favoriteActionIds.toMutableList()
            if (favs.contains(actionId)) favs.remove(actionId) else favs.add(actionId)
            repository.saveProfile(active.copy(favoriteActionIds = favs))
        }
    }

    fun runConnectionDoctor(profile: RemoteProfile) {
        viewModelScope.launch {
            _diagnosticTitle.value = "${profile.name} (${profile.hostIp})"
            _isRunningDiagnostics.value = true
            _diagnosticReport.value = null
            try {
                val report = driverRegistry.driverFor(profile.platform).runDiagnostics(profile)
                _diagnosticReport.value = report
                val summary = "${report.fullControlVerified.stageName}: ${report.fullControlVerified.status.name}"
                if (profile.id != 0L) {
                    repository.updateDiagnosticSummary(profile.id, summary)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastFeedback.value = "Diagnostics error: ${t.message ?: t.javaClass.simpleName}"
                _diagnosticReport.value = null
                _diagnosticTitle.value = null
            } finally {
                _isRunningDiagnostics.value = false
            }
        }
    }

    fun openDiagnosticsForDiscovered(device: DiscoveredDevice) {
        _diagnosticTitle.value = "${device.friendlyName} (${device.hostIp})"
        _isRunningDiagnostics.value = false
        _diagnosticReport.value = device.diagnosticReport
    }

    fun dismissConnectionDoctor() {
        _diagnosticReport.value = null
        _diagnosticTitle.value = null
        _isRunningDiagnostics.value = false
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setHapticsEnabled(enabled) }
    }

    fun setShowUnsupportedActions(show: Boolean) {
        viewModelScope.launch { prefs.setShowUnsupportedActions(show) }
    }

    fun setUseDynamicColors(enabled: Boolean) {
        viewModelScope.launch { prefs.setUseDynamicColors(enabled) }
    }

    fun setUseLiquidGlass(enabled: Boolean) {
        viewModelScope.launch { prefs.setUseLiquidGlass(enabled) }
    }

    fun setTrackpadSpeed(speed: TrackpadSpeed) {
        viewModelScope.launch { prefs.setTrackpadSpeed(speed) }
    }

    fun clearFeedback() {
        _lastFeedback.value = null
    }

    fun allCanonicalActions(): List<UnifiedRemoteCatalog.ActionTemplate> =
        UnifiedRemoteCatalog.allTemplates

    private data class DiagnosticBundle(
        val report: DeviceDiagnosticReport?,
        val title: String?,
        val running: Boolean,
        val feedback: String?
    )

    private data class DiscoveryBundle(
        val devices: List<DiscoveredDevice>,
        val scanning: Boolean,
        val log: List<String>,
        val diag: DiagnosticBundle
    )
}
