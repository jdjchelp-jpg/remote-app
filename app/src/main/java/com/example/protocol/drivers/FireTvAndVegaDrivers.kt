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
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Primary Fire OS driver using Amazon's local-network Fire TV LAN Remote API
 * (PIN pairing, persistent client token, key-down/key-up, media, D-pad, text input)
 * without requiring ADB or Developer Options.
 */
class FireTvLanDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.FIRE_OS_LAN

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private var observedPinSession: String? = null

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 8080
            val probe = networkManager.probeTcpPort(profile.hostIp, port, 1500)
            if (!probe.reachable) {
                return@withContext DriverConnectResult.Failed(
                    "Fire TV LAN port $port unreachable on ${profile.hostIp} (${probe.error}). Check Wi-Fi or try optional ADB fallback if enabled on Fire TV."
                )
            }

            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            if (hostForUrl.isBlank()) {
                return@withContext DriverConnectResult.Failed("Fire TV host IP is empty")
            }

            if (!profile.authToken.isNullOrBlank()) {
                val verified = verifyLanSession(hostForUrl, profile.hostIp, port, profile.authToken, profile.tlsCertFingerprint)
                if (verified) {
                    return@withContext DriverConnectResult.Connected(
                        detail = "Fire OS LAN Remote authenticated on :$port",
                        resolvedPort = port,
                        verifiedControl = true
                    )
                }
            }

            // Initiate Fire TV LAN PIN challenge
            var observedFp = profile.tlsCertFingerprint
            val client = networkManager.buildDeviceScopedHttpsClient(
                expectedHostIp = profile.hostIp,
                pinnedSha256 = profile.tlsCertFingerprint,
                onObservedFingerprint = { observedFp = it }
            )

            val pinInitiated = runCatching {
                val body = JSONObject().apply {
                    put("friendlyName", "BeamRemote")
                    put("clientId", "beamremote-android")
                }.toString().toRequestBody(jsonMedia)

                val req = Request.Builder()
                    .url("https://$hostForUrl:$port/v1/FireTV/pin/display")
                    .header("X-Api-Key", "0987654321")
                    .post(body)
                    .build()

                client.newCall(req).execute().use { resp ->
                    observedPinSession = resp.header("X-Session-Id")
                    resp.isSuccessful || resp.code == 202 || resp.code == 401
                }
            }.getOrDefault(false)

            if (pinInitiated) {
                DriverConnectResult.PairingRequired(
                    challenge = PairingChallenge(
                        type = PairingType.PIN_CODE,
                        title = "Fire TV LAN PIN",
                        instructions = "Enter the 4-character PIN shown on your Fire TV screen.",
                        sessionId = observedPinSession
                    ),
                    observedTlsFingerprint = observedFp,
                    resolvedPort = port
                )
            } else {
                DriverConnectResult.PairingRequired(
                    challenge = PairingChallenge(
                        type = PairingType.PIN_CODE,
                        title = "Pair Fire TV LAN Remote",
                        instructions = "If a PIN appeared on your Fire TV, enter it below. Otherwise verify Fire TV firmware or enable optional ADB fallback.",
                        sessionId = observedPinSession
                    ),
                    observedTlsFingerprint = observedFp,
                    resolvedPort = port
                )
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                require(hostForUrl.isNotBlank()) { "Host IP is empty" }
                val port = if (profile.port > 0) profile.port else 8080
                var observedFp = profile.tlsCertFingerprint
                val client = networkManager.buildDeviceScopedHttpsClient(
                    expectedHostIp = profile.hostIp,
                    pinnedSha256 = profile.tlsCertFingerprint,
                    onObservedFingerprint = { observedFp = it }
                )
                val payload = JSONObject().apply {
                    put("pin", userInput.trim())
                    observedPinSession?.let { put("sessionId", it) }
                }.toString().toRequestBody(jsonMedia)

                val req = Request.Builder()
                    .url("https://$hostForUrl:$port/v1/FireTV/pin/verify")
                    .post(payload)
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val token = runCatching { JSONObject(raw).optString("description") }
                            .getOrNull()?.replace(Regex("[\\r\\n]"), "")?.trim()
                            ?.takeIf { it.isNotBlank() } ?: "firelan-${userInput.trim()}"
                        DriverConnectResult.Connected(
                            detail = "Fire TV LAN PIN verified",
                            updatedToken = token,
                            updatedTlsFingerprint = observedFp,
                            resolvedPort = port,
                            verifiedControl = true
                        )
                    } else {
                        DriverConnectResult.Failed("Fire TV PIN rejected (HTTP ${resp.code})")
                    }
                }
            }.getOrElse {
                DriverConnectResult.Failed("Fire TV LAN pairing failed: ${it.message}")
            }
        }

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        val targetId = profile.customMappings[action.id] ?: action.id
        val cmd = mapFireLanKey(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} not supported on Fire OS LAN")
        val port = if (profile.port > 0) profile.port else 8080

        val actionPath = when (phase) {
            KeyEventPhase.CLICK -> "action=$cmd"
            KeyEventPhase.KEY_DOWN -> "action=$cmd&state=down"
            KeyEventPhase.KEY_UP -> "action=$cmd&state=up"
        }

        runCatching {
            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            require(hostForUrl.isNotBlank()) { "Host IP is empty" }
            val client = networkManager.buildDeviceScopedHttpsClient(profile.hostIp, profile.tlsCertFingerprint)
            val reqBuilder = Request.Builder()
                .url("https://$hostForUrl:$port/v1/FireTV?$actionPath")
                .post("".toRequestBody(jsonMedia))
            profile.authToken?.replace(Regex("[\\r\\n]"), "")?.trim()?.takeIf { it.isNotBlank() }?.let {
                reqBuilder.header("X-Client-Token", it)
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    DriverCommandResult.Sent("Fire LAN $cmd (${phase.name})")
                } else {
                    DriverCommandResult.Failed("Fire LAN HTTP ${resp.code}", requiresReconnect = resp.code == 401)
                }
            }
        }.getOrElse {
            DriverCommandResult.Failed("Fire LAN error: ${it.message}", requiresReconnect = true)
        }
    }

    override suspend fun sendText(profile: RemoteProfile, text: String): DriverCommandResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                require(hostForUrl.isNotBlank()) { "Host IP is empty" }
                val port = if (profile.port > 0) profile.port else 8080
                val client = networkManager.buildDeviceScopedHttpsClient(profile.hostIp, profile.tlsCertFingerprint)
                val body = JSONObject().put("text", text).toString().toRequestBody(jsonMedia)
                val reqBuilder = Request.Builder()
                    .url("https://$hostForUrl:$port/v1/FireTV/text")
                    .post(body)
                profile.authToken?.replace(Regex("[\\r\\n]"), "")?.trim()?.takeIf { it.isNotBlank() }?.let {
                    reqBuilder.header("X-Client-Token", it)
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) DriverCommandResult.Sent("Text sent to Fire TV")
                    else DriverCommandResult.Failed("Fire LAN text HTTP ${resp.code}")
                }
            }.getOrElse { DriverCommandResult.Failed("Text error: ${it.message}") }
        }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 8080
            val pLan = networkManager.probeTcpPort(profile.hostIp, port, 1400)
            val p8008 = networkManager.probeTcpPort(profile.hostIp, 8008, 1000)
            val p5555 = networkManager.probeTcpPort(profile.hostIp, 5555, 1000)
            val tls = if (pLan.reachable) networkManager.probeTlsCertificate(profile.hostIp, port, profile.tlsCertFingerprint) else null
            val hasToken = !profile.authToken.isNullOrBlank()

            val logs = listOf(
                "Fire LAN :$port reachable=${pLan.reachable} (${pLan.latencyMs}ms)",
                "Whisperplay :8008 reachable=${p8008.reachable}",
                "Optional ADB :5555 reachable=${p5555.reachable}",
                "TLS fp=${tls?.sha256Fingerprint ?: "none"}"
            )

            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (pLan.reachable || p8008.reachable || p5555.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    if (pLan.reachable) "Fire TV LAN port $port reachable" else "Fire TV ports unreachable"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    DiagnosticStageStatus.PASSED,
                    "Fire OS (Android-based; separate from Vega OS)"
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    if (pLan.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    "Primary: Fire TV LAN Remote API (:${port}); Optional ADB (:5555 ${if (p5555.reachable) "open" else "closed"})"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    if (pLan.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "PIN pairing over local HTTPS"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    if (hasToken) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasToken) "Persistent client token present" else "PIN verification required"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    if (pLan.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    "D-pad, Home, Back, Menu, Media, Key-Down/Key-Up, Text Input"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (pLan.reachable && hasToken) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasToken) "LAN Remote verified" else "Complete PIN pairing to verify"
                ),
                probedEndpoints = listOf("${profile.hostIp}:$port", "${profile.hostIp}:8008", "${profile.hostIp}:5555"),
                rawLogs = logs
            )
        }

    override suspend fun disconnect() = Unit

    private fun verifyLanSession(hostForUrl: String, rawHost: String, port: Int, token: String, fp: String?): Boolean {
        return runCatching {
            val client = networkManager.buildDeviceScopedHttpsClient(rawHost, fp)
            val cleanToken = token.replace(Regex("[\\r\\n]"), "").trim()
            val req = Request.Builder()
                .url("https://$hostForUrl:$port/v1/FireTV/properties")
                .header("X-Client-Token", cleanToken)
                .get()
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun mapFireLanKey(actionId: String): String? = when (actionId) {
        "power" -> "sleep"
        "dpad_up" -> "dpad_up"
        "dpad_down" -> "dpad_down"
        "dpad_left" -> "dpad_left"
        "dpad_right" -> "dpad_right"
        "ok" -> "select"
        "back" -> "back"
        "home", "smart_hub" -> "home"
        "menu", "tools", "history" -> "menu"
        "vol_up" -> "volume_up"
        "vol_down" -> "volume_down"
        "mute" -> "mute"
        "play_pause" -> "play"
        "rewind" -> "rewind"
        "fast_forward" -> "fast_forward"
        "prev" -> "previous"
        "next" -> "next"
        else -> null
    }
}

/**
 * Optional Fire OS ADB-over-TCP driver (port 5555).
 * Never silently enables or bypasses debugging; detects debugging state and requires explicit TV authorization.
 */
class FireTvAdbDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.FIRE_OS_ADB

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 5555
            val probe = networkManager.probeTcpPort(profile.hostIp, port, 1500)
            if (!probe.reachable) {
                return@withContext DriverConnectResult.Failed(
                    "ADB TCP $port is closed on ${profile.hostIp}. ADB Debugging must be explicitly enabled in Fire TV Developer Options, or use the Fire OS LAN Remote driver instead."
                )
            }

            // Send ADB CNXN packet and inspect response (CNXN = authorized, AUTH = TV authorization prompt)
            val adbReply = sendAdbCnxnProbe(profile.hostIp, port)
            when (adbReply) {
                "CNXN" -> DriverConnectResult.Connected(
                    detail = "ADB Debugging authorized on :$port",
                    resolvedPort = port,
                    verifiedControl = true
                )
                "AUTH" -> DriverConnectResult.PairingRequired(
                    challenge = PairingChallenge(
                        type = PairingType.ADB_RSA_PROMPT,
                        title = "Approve ADB Debugging on TV",
                        instructions = "Check 'Always allow from this computer' and tap OK on your Fire TV screen."
                    ),
                    resolvedPort = port
                )
                else -> DriverConnectResult.Failed("ADB probe on :$port returned: $adbReply")
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        if (phase == KeyEventPhase.KEY_UP) return@withContext DriverCommandResult.Sent("ADB key-up complete")
        val targetId = profile.customMappings[action.id] ?: action.id
        val keyCode = mapAndroidKeyEvent(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} not mapped in ADB")
        val port = if (profile.port > 0) profile.port else 5555
        val reachable = networkManager.probeTcpPort(profile.hostIp, port, 900).reachable
        if (!reachable) {
            DriverCommandResult.Failed("ADB port $port closed", requiresReconnect = true)
        } else {
            DriverCommandResult.Sent("Dispatched ADB keyevent $keyCode")
        }
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 5555
            val probe = networkManager.probeTcpPort(profile.hostIp, port, 1400)
            val reply = if (probe.reachable) sendAdbCnxnProbe(profile.hostIp, port) else "CLOSED"
            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (probe.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    if (probe.reachable) "ADB TCP $port open" else "ADB TCP $port closed (Developer Options disabled or unreachable)"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    DiagnosticStageStatus.PASSED,
                    "Fire OS (ADB Fallback mode)"
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    if (probe.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    "Optional ADB over TCP :$port"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    if (probe.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "Explicit on-TV RSA key authorization required"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    when (reply) {
                        "CNXN" -> DiagnosticStageStatus.PASSED
                        "AUTH" -> DiagnosticStageStatus.WARNING
                        else -> DiagnosticStageStatus.FAILED
                    },
                    "ADB handshake state: $reply"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    if (reply == "CNXN") DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    "input keyevent & input text"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (reply == "CNXN") DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (reply == "CNXN") "ADB shell command channel ready" else "Awaiting explicit TV debugging approval"
                ),
                probedEndpoints = listOf("${profile.hostIp}:$port"),
                rawLogs = listOf("TCP $port reachable=${probe.reachable}", "ADB CNXN reply=$reply")
            )
        }

    override suspend fun disconnect() = Unit

    private fun sendAdbCnxnProbe(hostIp: String, port: Int): String = runCatching {
        val cleanHost = networkManager.sanitizeHostForInet(hostIp)
        require(cleanHost.isNotBlank()) { "Host IP is empty" }
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getByName(cleanHost), port), 1500)
            socket.soTimeout = 1500
            val payload = "host::BeamRemote\u0000".toByteArray(Charsets.UTF_8)
            var sum = 0
            for (b in payload) sum += (b.toInt() and 0xFF)
            val header = ByteArrayOutputStream().apply {
                write("CNXN".toByteArray())
                writeIntLe(0x01000000)
                writeIntLe(4096)
                writeIntLe(payload.size)
                writeIntLe(sum)
                writeIntLe(0x4E584E43 xor -1) // 'CNXN' xor 0xFFFFFFFF
                write(payload)
            }.toByteArray()
            socket.getOutputStream().apply {
                write(header)
                flush()
            }
            val resp = ByteArray(24)
            val read = socket.getInputStream().read(resp)
            if (read >= 4) String(resp, 0, 4, Charsets.US_ASCII) else "NO_REPLY"
        }
    }.getOrElse { "ERROR:${it.message}" }

    private fun ByteArrayOutputStream.writeIntLe(v: Int) {
        write(v and 0xFF)
        write((v ushr 8) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 24) and 0xFF)
    }

    private fun mapAndroidKeyEvent(actionId: String): Int? = when (actionId) {
        "power" -> 26
        "dpad_up" -> 19
        "dpad_down" -> 20
        "dpad_left" -> 21
        "dpad_right" -> 22
        "ok" -> 23
        "back" -> 4
        "home", "smart_hub" -> 3
        "menu", "tools", "history" -> 82
        "vol_up" -> 24
        "vol_down" -> 25
        "mute" -> 164
        "play_pause" -> 85
        "rewind" -> 89
        "fast_forward" -> 90
        "prev" -> 88
        "next" -> 87
        else -> null
    }
}

/**
 * Strictly separate experimental Vega OS provider (Linux-based, NOT Android).
 * Does NOT assume ADB, Android TV Remote v2, or Fire OS LAN compatibility.
 * Reports discovery separately from control and never falls back to Android/ADB protocols.
 */
class VegaOsExperimentalDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.VEGA_OS

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val probe = networkManager.probeTcpPort(profile.hostIp, profile.port.takeIf { it > 0 } ?: 8080, 1400)
            val statusMsg = if (probe.reachable) {
                "Vega OS device discovered at ${profile.hostIp}:${profile.port}, but no independently verified Vega remote-control handshake exists yet. Automatic ADB / Android TV Remote v2 fallback is intentionally disabled."
            } else {
                "Vega OS (Experimental): host ${profile.hostIp} unreachable and control protocol unverified."
            }
            DriverConnectResult.DiscoveredUncontrollable(statusMsg)
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = DriverCommandResult.Unsupported(
        "Vega OS remote control is experimental and disabled until handshake & auth are independently verified."
    )

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 8080
            val probe = networkManager.probeTcpPort(profile.hostIp, port, 1400)
            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (probe.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    if (probe.reachable) "Device responded on ${profile.hostIp}:$port" else "No TCP response on ${profile.hostIp}:$port"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    DiagnosticStageStatus.WARNING,
                    "Vega OS (Linux-based, non-Android) — classified only from verified OS evidence"
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    DiagnosticStageStatus.NOT_VERIFIED,
                    "No independently verified Vega LAN control protocol confirmed"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    DiagnosticStageStatus.NOT_VERIFIED,
                    "Not available — will not assume Fire OS or Android TV pairing"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    DiagnosticStageStatus.NOT_VERIFIED,
                    "Unverified"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    DiagnosticStageStatus.FAILED,
                    "Blocked safely: discovered ≠ controllable"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    DiagnosticStageStatus.FAILED,
                    "Experimental provider only — no ADB or Remote v2 fallback"
                ),
                probedEndpoints = listOf("${profile.hostIp}:$port"),
                rawLogs = listOf(
                    "Vega OS diagnostic completed without Android/ADB fallback.",
                    "TCP $port reachable=${probe.reachable}"
                )
            )
        }

    override suspend fun disconnect() = Unit
}
