package com.example.model

/**
 * Supported protocol drivers across TVs, streaming sticks, and optional IR hardware.
 * Fire OS and Vega OS are strictly separated; Samsung Legacy (pre-Tizen) and Samsung Tizen are separate.
 */
enum class DevicePlatform(
    val displayName: String,
    val defaultPort: Int,
    val secondaryPort: Int? = null,
    val isExperimental: Boolean = false,
    val supportsTextInput: Boolean = false,
    val supportsTrackpad: Boolean = false,
    val supportsWakeOnLan: Boolean = false
) {
    SAMSUNG_LEGACY(
        displayName = "Samsung Legacy (J-Series)",
        defaultPort = 55000,
        supportsTextInput = false,
        supportsTrackpad = false,
        supportsWakeOnLan = false
    ),
    SAMSUNG_TIZEN(
        displayName = "Samsung Tizen",
        defaultPort = 8002,
        secondaryPort = 8001,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = true
    ),
    ANDROID_TV(
        displayName = "Android TV (Remote v2)",
        defaultPort = 6466,
        secondaryPort = 6467,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = false
    ),
    FIRE_OS_LAN(
        displayName = "Fire OS (LAN Remote)",
        defaultPort = 8080,
        secondaryPort = 8008,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = false
    ),
    FIRE_OS_ADB(
        displayName = "Fire OS (ADB Fallback)",
        defaultPort = 5555,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = false
    ),
    VEGA_OS(
        displayName = "Vega OS (Experimental)",
        defaultPort = 8080,
        isExperimental = true,
        supportsTextInput = false,
        supportsTrackpad = false,
        supportsWakeOnLan = false
    ),
    SONY_BRAVIA(
        displayName = "Sony Bravia (IRCC / REST)",
        defaultPort = 80,
        supportsTextInput = true,
        supportsTrackpad = false,
        supportsWakeOnLan = true
    ),
    LG_WEBOS(
        displayName = "LG webOS (SSAP)",
        defaultPort = 3001,
        secondaryPort = 3000,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = true
    ),
    APPLE_TV(
        displayName = "Apple TV (MRP / Companion)",
        defaultPort = 49152,
        secondaryPort = 49153,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = false
    ),
    ROKU(
        displayName = "Roku (ECP)",
        defaultPort = 8060,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = true
    ),
    VIZIO_SMARTCAST(
        displayName = "Vizio SmartCast",
        defaultPort = 7345,
        secondaryPort = 9000,
        supportsTextInput = true,
        supportsTrackpad = true,
        supportsWakeOnLan = true
    ),
    IR_BLASTER(
        displayName = "Hardware IR Emitter",
        defaultPort = 0,
        supportsTextInput = false,
        supportsTrackpad = false,
        supportsWakeOnLan = false
    )
}

enum class DeviceFormFactor(val label: String) {
    TV_DISPLAY("Television"),
    STREAMING_STICK("Streaming Stick / Box"),
    AV_RECEIVER("Audio / Soundbar")
}

enum class RemoteLayoutStyle(val label: String) {
    COMPACT_MODERN("Compact / Modern"),
    FULL_CLASSIC("Full Classic")
}

enum class ActionSupport(val badgeText: String) {
    NATIVE("Native"),
    MAPPED("Mapped"),
    UNSUPPORTED("Unsupported")
}

enum class ActionCategory(val title: String) {
    POWER("Power"),
    NAVIGATION("Navigation"),
    VOLUME_CHANNEL("Volume & Channels"),
    MEDIA("Playback"),
    INPUT_SOURCE("Input & Menu"),
    NUMPAD("Number Pad"),
    COLOR("Color Keys (A/B/C/D)"),
    SYSTEM_VIRTUAL("TV & Virtual Actions")
}

enum class KeyEventPhase {
    CLICK,
    KEY_DOWN,
    KEY_UP
}

/**
 * Unified command model separating native physical buttons, mapped equivalents, and unsupported actions.
 */
data class RemoteAction(
    val id: String,
    val label: String,
    val category: ActionCategory,
    val iconKey: String? = null,
    val support: ActionSupport,
    val repeatable: Boolean,
    val requiresLongPress: Boolean = false,
    val mappedNote: String? = null
)

enum class DiscoveryMethod(val label: String) {
    MDNS("mDNS / NsdManager"),
    SSDP("SSDP Multicast"),
    MANUAL_IP("Manual IP Probe")
}

enum class DiagnosticStageStatus {
    PASSED,
    WARNING,
    FAILED,
    NOT_VERIFIED,
    NOT_APPLICABLE
}

data class DiagnosticStepResult(
    val stageName: String,
    val status: DiagnosticStageStatus,
    val summary: String
)

/**
 * Detailed 7-stage diagnostics exposing discovery separately from verified remote control support.
 */
data class DeviceDiagnosticReport(
    val deviceDiscovered: DiagnosticStepResult,
    val osIdentified: DiagnosticStepResult,
    val protocolIdentified: DiagnosticStepResult,
    val pairingAvailable: DiagnosticStepResult,
    val authenticationSuccessful: DiagnosticStepResult,
    val remoteCommandsSupported: DiagnosticStepResult,
    val fullControlVerified: DiagnosticStepResult,
    val probedEndpoints: List<String> = emptyList(),
    val rawLogs: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun asOrderedList(): List<DiagnosticStepResult> = listOf(
        deviceDiscovered,
        osIdentified,
        protocolIdentified,
        pairingAvailable,
        authenticationSuccessful,
        remoteCommandsSupported,
        fullControlVerified
    )
}

data class DiscoveredDevice(
    val id: String,
    val friendlyName: String,
    val hostIp: String,
    val port: Int,
    val secondaryPort: Int? = null,
    val platform: DevicePlatform,
    val formFactor: DeviceFormFactor,
    val discoveryMethod: DiscoveryMethod,
    val modelName: String = "",
    val osEvidence: String = "",
    val macAddress: String? = null,
    val tlsFingerprintSha256: String? = null,
    val isControlConfirmed: Boolean,
    val diagnosticReport: DeviceDiagnosticReport
)

data class RemoteProfile(
    val id: Long = 0L,
    val name: String,
    val platform: DevicePlatform,
    val formFactor: DeviceFormFactor = DeviceFormFactor.TV_DISPLAY,
    val hostIp: String,
    val port: Int,
    val secondaryPort: Int? = null,
    val macAddress: String = "",
    val modelName: String = "",
    val preferredLayout: RemoteLayoutStyle = RemoteLayoutStyle.COMPACT_MODERN,
    val authToken: String? = null,
    val clientKey: String? = null,
    val tlsCertFingerprint: String? = null,
    val adbFallbackEnabled: Boolean = false,
    val wakeOnLanEnabled: Boolean = true,
    val linkedTvProfileId: Long? = null,
    val customMappings: Map<String, String> = emptyMap(),
    val favoriteActionIds: List<String> = listOf("power", "home", "mute", "input"),
    val lastConnectedAtMs: Long = 0L,
    val lastDiagnosticSummary: String = "Not tested yet"
)

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data class Connecting(val detail: String) : ConnectionStatus
    data class PairingRequired(val challenge: PairingChallenge) : ConnectionStatus
    data class Connected(val detail: String, val verifiedControl: Boolean) : ConnectionStatus
    data class DiscoveredUncontrollable(val reason: String) : ConnectionStatus
    data class Error(val message: String, val permissionBlocked: Boolean = false) : ConnectionStatus
}

enum class PairingType {
    PIN_CODE,
    TV_POPUP_ACCEPT,
    PSK_SECRET,
    ADB_RSA_PROMPT
}

data class PairingChallenge(
    val type: PairingType,
    val title: String,
    val instructions: String,
    val sessionId: String? = null
)

data class NetworkHealthState(
    val isWifiConnected: Boolean = false,
    val networkName: String = "Checking…",
    val localIpv4: String? = null,
    val localIpv6: String? = null,
    val androidApiLevel: Int = 0,
    val targetSdkVersion: Int = 0,
    val requiresLocalNetworkPermission: Boolean = false,
    val isLocalNetworkPermissionGranted: Boolean = true,
    val shouldShowPermissionRationale: Boolean = false,
    val isMulticastLockHeld: Boolean = false,
    val hasIrHardware: Boolean = false
)
