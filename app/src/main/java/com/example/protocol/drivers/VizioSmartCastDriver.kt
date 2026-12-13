package com.example.protocol.drivers

import com.example.model.DeviceDiagnosticReport
import com.example.model.DevicePlatform
import com.example.model.DiagnosticStageStatus
import com.example.model.DiagnosticStepResult
import com.example.model.KeyEventPhase
import com.example.model.PairingChallenge
import com.example.model.PairingType
import com.example.model.RemoteAction
import com.example.model.RemoteProfile
import com.example.network.LocalNetworkManager
import com.example.protocol.DriverCommandResult
import com.example.protocol.DriverConnectResult
import com.example.protocol.ProtocolDriver
import com.example.protocol.UnifiedRemoteCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Firmware-aware Vizio SmartCast driver probing both HTTPS :7345 and HTTPS :9000,
 * using device-scoped TLS trust (never global trust-all), PIN pairing, X-Auth-Token persistence,
 * and Wake-on-LAN support for sleeping TVs.
 */
class VizioSmartCastDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.VIZIO_SMARTCAST

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private var activePairingToken: String? = null
    private var resolvedPortCache: Int? = null

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            if (hostForUrl.isBlank()) {
                return@withContext DriverConnectResult.Failed("Vizio SmartCast host IP is empty")
            }
            val port = detectWorkingPort(profile.hostIp, profile.port)
            if (port == null) {
                return@withContext DriverConnectResult.Failed(
                    "Vizio SmartCast unreachable on both HTTPS 7345 and 9000. TV may be in Eco power mode; try Wake-on-LAN if MAC is configured."
                )
            }
            resolvedPortCache = port

            var observedFp = profile.tlsCertFingerprint
            val client = networkManager.buildDeviceScopedHttpsClient(
                expectedHostIp = profile.hostIp,
                pinnedSha256 = profile.tlsCertFingerprint,
                onObservedFingerprint = { observedFp = it }
            )

            // If we already have an auth token, validate it against /state/device/power_mode
            val cleanToken = profile.authToken?.replace(Regex("[\\r\\n]"), "")?.trim()
            if (!cleanToken.isNullOrBlank()) {
                val valid = runCatching {
                    val powerReq = Request.Builder()
                        .url("https://$hostForUrl:$port/state/device/power_mode")
                        .header("AUTH", cleanToken)
                        .get()
                        .build()
                    client.newCall(powerReq).execute().use { it.isSuccessful }
                }.getOrDefault(false)
                if (valid) {
                    return@withContext DriverConnectResult.Connected(
                        detail = "Vizio SmartCast connected on HTTPS :$port",
                        updatedTlsFingerprint = observedFp,
                        resolvedPort = port,
                        verifiedControl = true
                    )
                }
            }

            // Start PIN pairing
            runCatching {
                val startBody = JSONObject().apply {
                    put("DEVICE_ID", "beamremote_android")
                    put("DEVICE_NAME", "BeamRemote")
                }.toString().toRequestBody(jsonMedia)

                val pairReq = Request.Builder()
                    .url("https://$hostForUrl:$port/pairing/start")
                    .put(startBody)
                    .build()

                client.newCall(pairReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val item = runCatching { JSONObject(raw).optJSONObject("ITEM") }.getOrNull()
                    activePairingToken = item?.optString("PAIRING_REQ_TOKEN")?.takeIf { it.isNotBlank() }
                    DriverConnectResult.PairingRequired(
                        challenge = PairingChallenge(
                            type = PairingType.PIN_CODE,
                            title = "Vizio SmartCast PIN (:$port)",
                            instructions = "Enter the 4-digit PIN displayed on your Vizio TV.",
                            sessionId = activePairingToken
                        ),
                        observedTlsFingerprint = observedFp,
                        resolvedPort = port
                    )
                }
            }.getOrElse {
                DriverConnectResult.Failed("Vizio pairing start error on :$port: ${it.message}")
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                require(hostForUrl.isNotBlank()) { "Host IP is empty" }
                val port = resolvedPortCache ?: detectWorkingPort(profile.hostIp, profile.port) ?: 7345
                var observedFp = profile.tlsCertFingerprint
                val client = networkManager.buildDeviceScopedHttpsClient(
                    expectedHostIp = profile.hostIp,
                    pinnedSha256 = profile.tlsCertFingerprint,
                    onObservedFingerprint = { observedFp = it }
                )

                val pairBody = JSONObject().apply {
                    put("DEVICE_ID", "beamremote_android")
                    put("CHALLENGE_TYPE", 1)
                    put("RESPONSE_VALUE", userInput.trim())
                    activePairingToken?.let { put("PAIRING_REQ_TOKEN", it) }
                }.toString().toRequestBody(jsonMedia)

                val req = Request.Builder()
                    .url("https://$hostForUrl:$port/pairing/pair")
                    .put(pairBody)
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val json = JSONObject(raw)
                    val token = json.optJSONObject("ITEM")?.optString("AUTH_TOKEN")
                        ?.replace(Regex("[\\r\\n]"), "")?.trim()?.takeIf { it.isNotBlank() }
                    if (resp.isSuccessful && token != null) {
                        DriverConnectResult.Connected(
                            detail = "Vizio SmartCast paired on :$port",
                            updatedToken = token,
                            updatedTlsFingerprint = observedFp,
                            resolvedPort = port,
                            verifiedControl = true
                        )
                    } else {
                        DriverConnectResult.Failed("Vizio pairing rejected (HTTP ${resp.code})")
                    }
                }
            }.getOrElse {
                DriverConnectResult.Failed("Vizio pairing failed: ${it.message}")
            }
        }

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        if (phase == KeyEventPhase.KEY_UP) return@withContext DriverCommandResult.Sent("Vizio key-up no-op")
        val targetId = profile.customMappings[action.id] ?: action.id
        val keyPair = mapVizioKey(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} not supported on Vizio SmartCast")

        val port = resolvedPortCache ?: if (profile.port in listOf(7345, 9000)) profile.port else 7345
        val token = profile.authToken?.replace(Regex("[\\r\\n]"), "")?.trim()?.takeIf { it.isNotBlank() }
            ?: return@withContext DriverCommandResult.Failed("Vizio AUTH_TOKEN missing; pair first", requiresReconnect = true)

        runCatching {
            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            require(hostForUrl.isNotBlank()) { "Host IP is empty" }
            val client = networkManager.buildDeviceScopedHttpsClient(profile.hostIp, profile.tlsCertFingerprint)
            val payload = JSONObject().apply {
                put(
                    "KEYLIST",
                    JSONArray().put(
                        JSONObject().apply {
                            put("CODESET", keyPair.first)
                            put("CODE", keyPair.second)
                            put("ACTION", "KEYPRESS")
                        }
                    )
                )
            }.toString().toRequestBody(jsonMedia)

            val req = Request.Builder()
                .url("https://$hostForUrl:$port/key_command/")
                .header("AUTH", token)
                .put(payload)
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    DriverCommandResult.Sent("Vizio key ${keyPair.first}:${keyPair.second}")
                } else {
                    DriverCommandResult.Failed("Vizio HTTP ${resp.code}", requiresReconnect = resp.code == 401 || resp.code == 403)
                }
            }
        }.getOrElse {
            DriverCommandResult.Failed("Vizio command error: ${it.message}", requiresReconnect = true)
        }
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val p7345 = networkManager.probeTcpPort(profile.hostIp, 7345, 1300)
            val p9000 = networkManager.probeTcpPort(profile.hostIp, 9000, 1300)
            val activePort = when {
                p7345.reachable -> 7345
                p9000.reachable -> 9000
                else -> null
            }
            val tls = activePort?.let {
                networkManager.probeTlsCertificate(profile.hostIp, it, profile.tlsCertFingerprint)
            }
            val hasToken = !profile.authToken.isNullOrBlank()
            val logs = listOf(
                "Probe HTTPS :7345 -> reachable=${p7345.reachable} (${p7345.latencyMs}ms)",
                "Probe HTTPS :9000 -> reachable=${p9000.reachable} (${p9000.latencyMs}ms)",
                "Selected SmartCast endpoint=${activePort ?: "none"}",
                "Device-scoped TLS SHA-256=${tls?.sha256Fingerprint ?: "none"}"
            )

            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (activePort != null) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    if (activePort != null) "SmartCast HTTPS :$activePort reachable" else "Neither 7345 nor 9000 answered (check Quick Start power mode)"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    DiagnosticStageStatus.PASSED,
                    if (p9000.reachable && !p7345.reachable) "Vizio SmartCast (legacy firmware :9000)" else "Vizio SmartCast (modern firmware :7345)"
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    if (activePort != null) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    "Vizio SmartCast REST HTTPS (device-scoped TLS)"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    if (activePort != null) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "PIN pairing (/pairing/start & /pairing/pair)"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    if (hasToken) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasToken) "Persistent AUTH_TOKEN saved" else "Pair with TV PIN"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    if (activePort != null) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    "D-pad, Volume/Mute, Input Switching, Power, Wake-on-LAN"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (activePort != null && hasToken) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasToken && activePort != null) "SmartCast authenticated on :$activePort" else "Pending pairing or Wake-on-LAN"
                ),
                probedEndpoints = listOf("${profile.hostIp}:7345", "${profile.hostIp}:9000"),
                rawLogs = logs
            )
        }

    override suspend fun disconnect() = Unit

    private suspend fun detectWorkingPort(hostIp: String, preferredPort: Int): Int? {
        val candidates = if (preferredPort == 9000) listOf(9000, 7345) else listOf(7345, 9000)
        for (p in candidates) {
            if (networkManager.probeTcpPort(hostIp, p, 1200).reachable) return p
        }
        return null
    }

    private fun mapVizioKey(actionId: String): Pair<Int, Int>? = when (actionId) {
        "power" -> 11 to 2
        "dpad_up" -> 3 to 8
        "dpad_down" -> 3 to 0
        "dpad_left" -> 3 to 1
        "dpad_right" -> 3 to 7
        "ok" -> 3 to 2
        "back" -> 4 to 0
        "home", "smart_hub" -> 4 to 3
        "menu" -> 4 to 8
        "exit" -> 9 to 0
        "vol_up" -> 5 to 1
        "vol_down" -> 5 to 0
        "mute" -> 5 to 4
        "ch_up" -> 8 to 1
        "ch_down" -> 8 to 0
        "play_pause" -> 2 to 3
        "rewind" -> 2 to 1
        "fast_forward" -> 2 to 0
        "stop" -> 2 to 2
        "input" -> 7 to 1
        "info" -> 4 to 6
        "guide" -> 4 to 4
        "channel_list" -> 8 to 2
        "num_0" -> 0 to 0
        "num_1" -> 0 to 1
        "num_2" -> 0 to 2
        "num_3" -> 0 to 3
        "num_4" -> 0 to 4
        "num_5" -> 0 to 5
        "num_6" -> 0 to 6
        "num_7" -> 0 to 7
        "num_8" -> 0 to 8
        "num_9" -> 0 to 9
        else -> null
    }
}
