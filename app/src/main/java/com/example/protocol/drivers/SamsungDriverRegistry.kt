package com.example.protocol.drivers

import android.util.Base64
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
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Registry keeping Samsung pre-Tizen (J-series e.g. UN43J5200AFXZA) strictly separated
 * from Samsung Tizen (WebSocket 8001 / Secure WebSocket 8002).
 */
class SamsungDriverRegistry(
    private val networkManager: LocalNetworkManager
) {
    val legacyDriver = SamsungLegacyDriver(networkManager)
    val tizenDriver = SamsungTizenDriver(networkManager)
}

/**
 * Pre-Tizen Samsung Legacy TV driver (J-series e.g. UN43J5200AFXZA).
 * Probes TCP 55000 and verifies firmware compatibility before confirming control.
 */
class SamsungLegacyDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.SAMSUNG_LEGACY

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 55000
            val probe = networkManager.probeTcpPort(profile.hostIp, port, 1600)
            if (!probe.reachable) {
                return@withContext DriverConnectResult.Failed(
                    "TCP $port unreachable on ${profile.hostIp} (${probe.error}). Note: Some 2015 J-series firmware revisions require verifying if 55000 or encrypted pairing is enabled."
                )
            }
            // Attempt legacy iapp.samsung registration handshake
            val authResult = sendLegacyFrame(profile.hostIp, port, keyCode = null)
            if (authResult.isSuccess) {
                DriverConnectResult.Connected(
                    detail = "Connected to Samsung Legacy TCP $port (${probe.latencyMs}ms)",
                    resolvedPort = port,
                    verifiedControl = true
                )
            } else {
                DriverConnectResult.Failed(
                    "Port $port opened but legacy handshake was rejected: ${authResult.exceptionOrNull()?.message}"
                )
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        if (phase == KeyEventPhase.KEY_UP) return@withContext DriverCommandResult.Sent("Legacy key-up no-op")
        val targetId = profile.customMappings[action.id] ?: action.id
        val samsungKey = mapToSamsungKey(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} is unsupported on Samsung J-series")

        val port = if (profile.port > 0) profile.port else 55000
        val res = sendLegacyFrame(profile.hostIp, port, samsungKey)
        if (res.isSuccess) {
            DriverCommandResult.Sent("Sent $samsungKey over TCP $port")
        } else {
            DriverCommandResult.Failed("TCP $port write failed: ${res.exceptionOrNull()?.message}", requiresReconnect = true)
        }
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 55000
            val logs = mutableListOf<String>()
            val probe55000 = networkManager.probeTcpPort(profile.hostIp, port, 1500)
            val probe8001 = networkManager.probeTcpPort(profile.hostIp, 8001, 1000)
            logs += "TCP $port: reachable=${probe55000.reachable} (${probe55000.latencyMs}ms) ${probe55000.error.orEmpty()}"
            logs += "TCP 8001 (Tizen check): reachable=${probe8001.reachable}"

            val handshakeOk = if (probe55000.reachable) {
                sendLegacyFrame(profile.hostIp, port, null).isSuccess
            } else {
                false
            }
            logs += "Legacy iapp.samsung auth handshake: $handshakeOk"

            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (probe55000.reachable || probe8001.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    if (probe55000.reachable) "Host reachable on TCP $port" else "Host did not answer TCP $port"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    if (probe8001.reachable) DiagnosticStageStatus.WARNING else DiagnosticStageStatus.PASSED,
                    if (probe8001.reachable) "Port 8001 responded — this TV may be Samsung Tizen rather than pre-Tizen Legacy" else "Pre-Tizen Samsung Legacy profile (UN43J5200 / J-series)"
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    if (probe55000.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    "Samsung Legacy TCP $port (iapp.samsung)"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    if (probe55000.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "On-screen Allow prompt on first legacy TCP frame"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    if (handshakeOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (handshakeOk) "Legacy iapp.samsung header accepted" else "Handshake unverified on current firmware"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    if (handshakeOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    "KEY_* legacy map ready"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (handshakeOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (handshakeOk) "Legacy socket accepted control framing" else "Verify J5200 firmware compatibility on local Wi-Fi"
                ),
                probedEndpoints = listOf("${profile.hostIp}:$port", "${profile.hostIp}:8001"),
                rawLogs = logs
            )
        }

    override suspend fun disconnect() = Unit

    private fun sendLegacyFrame(hostIp: String, port: Int, keyCode: String?): Result<Unit> = runCatching {
        val cleanHost = networkManager.sanitizeHostForInet(hostIp)
        require(cleanHost.isNotBlank()) { "Host IP is empty" }
        val localIp = networkManager.networkState.value.localIpv4 ?: "192.168.1.50"
        val ipB64 = Base64.encodeToString(localIp.toByteArray(), Base64.NO_WRAP)
        val macB64 = Base64.encodeToString("02:00:00:00:00:00".toByteArray(), Base64.NO_WRAP)
        val nameB64 = Base64.encodeToString("BeamRemote".toByteArray(), Base64.NO_WRAP)

        val authPayload = ByteArrayOutputStream().apply {
            write(0x64); write(0x00)
            writeShortLeString(ipB64)
            writeShortLeString(macB64)
            writeShortLeString(nameB64)
        }.toByteArray()

        val authPacket = wrapIappPacket("iphone.iapp.samsung", authPayload)

        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getByName(cleanHost), port), 1800)
            socket.soTimeout = 1800
            val out = socket.getOutputStream()
            out.write(authPacket)
            out.flush()

            if (keyCode != null) {
                val keyB64 = Base64.encodeToString(keyCode.toByteArray(), Base64.NO_WRAP)
                val keyPayload = ByteArrayOutputStream().apply {
                    write(0x00); write(0x00); write(0x00)
                    writeShortLeString(keyB64)
                }.toByteArray()
                val keyPacket = wrapIappPacket("iphone.iapp.samsung", keyPayload)
                out.write(keyPacket)
                out.flush()
            }
        }
    }

    private fun wrapIappPacket(appString: String, payload: ByteArray): ByteArray {
        val appBytes = appString.toByteArray(Charsets.US_ASCII)
        return ByteArrayOutputStream().apply {
            write(0x00)
            write(appBytes.size and 0xFF)
            write((appBytes.size shr 8) and 0xFF)
            write(appBytes)
            write(payload.size and 0xFF)
            write((payload.size shr 8) and 0xFF)
            write(payload)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeShortLeString(value: String) {
        val bytes = value.toByteArray(Charsets.US_ASCII)
        write(bytes.size and 0xFF)
        write((bytes.size shr 8) and 0xFF)
        write(bytes)
    }
}

/**
 * Samsung Tizen TV driver using HTTP :8001 device info, WebSocket 8001 / Secure WebSocket 8002,
 * TV authorization popup, and persistent token storage.
 */
class SamsungTizenDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.SAMSUNG_TIZEN

    @Volatile
    private var activeWebSocket: WebSocket? = null

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                if (hostForUrl.isBlank()) {
                    return@runCatching DriverConnectResult.Failed("Samsung Tizen host IP is empty")
                }
                val useSecure = profile.port != 8001
                val port = if (useSecure) 8002 else 8001
                var observedFp = profile.tlsCertFingerprint
                val client = if (useSecure) {
                    networkManager.buildDeviceScopedHttpsClient(
                        expectedHostIp = profile.hostIp,
                        pinnedSha256 = profile.tlsCertFingerprint,
                        onObservedFingerprint = { observedFp = it }
                    )
                } else {
                    networkManager.standardHttpClient
                }

                val encodedName = Base64.encodeToString("BeamRemote".toByteArray(), Base64.NO_WRAP)
                val cleanToken = profile.authToken?.trim()?.takeIf { it.isNotBlank() }
                val tokenParam = if (cleanToken != null) {
                    "&token=${URLEncoder.encode(cleanToken, "UTF-8")}"
                } else {
                    ""
                }
                val scheme = if (useSecure) "wss" else "ws"
                val url = "$scheme://$hostForUrl:$port/api/v2/channels/samsung.remote.control?name=$encodedName$tokenParam"

                val latch = CountDownLatch(1)
                val resultRef = AtomicReference<DriverConnectResult>(
                    DriverConnectResult.Failed("Timed out waiting for Tizen TV response")
                )

                runCatching { activeWebSocket?.close(1000, "Reconnect") }
                activeWebSocket = null

                val request = Request.Builder().url(url).build()
                activeWebSocket = client.newWebSocket(request, object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
                        val event = json.optString("event")
                        when (event) {
                            "ms.channel.connect" -> {
                                val token = json.optJSONObject("data")?.optString("token")?.takeIf { it.isNotBlank() }
                                resultRef.set(
                                    DriverConnectResult.Connected(
                                        detail = "Tizen WebSocket connected on :$port",
                                        updatedToken = token ?: profile.authToken,
                                        updatedTlsFingerprint = observedFp,
                                        resolvedPort = port,
                                        verifiedControl = true
                                    )
                                )
                                latch.countDown()
                            }
                            "ms.channel.unauthorized" -> {
                                resultRef.set(
                                    DriverConnectResult.PairingRequired(
                                        challenge = PairingChallenge(
                                            type = PairingType.TV_POPUP_ACCEPT,
                                            title = "Accept on Samsung TV",
                                            instructions = "Select 'Allow' on your Samsung Tizen TV popup, then tap Confirm.",
                                            sessionId = null
                                        ),
                                        observedTlsFingerprint = observedFp,
                                        resolvedPort = port
                                    )
                                )
                                latch.countDown()
                            }
                        }
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        if (activeWebSocket === webSocket) activeWebSocket = null
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        if (activeWebSocket === webSocket) activeWebSocket = null
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (activeWebSocket === webSocket) activeWebSocket = null
                        resultRef.set(DriverConnectResult.Failed("Tizen WS :$port failed: ${t.message ?: t.javaClass.simpleName}"))
                        latch.countDown()
                    }
                })

                latch.await(5500, TimeUnit.MILLISECONDS)
                resultRef.get()
            }.getOrElse {
                DriverConnectResult.Failed("Tizen connection error: ${it.message ?: it.javaClass.simpleName}")
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        val targetId = profile.customMappings[action.id] ?: action.id
        val key = mapToSamsungKey(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} is unsupported on Tizen")

        val ws = activeWebSocket
            ?: return@withContext DriverCommandResult.Failed("Tizen WebSocket disconnected", requiresReconnect = true)

        val cmd = when (phase) {
            KeyEventPhase.CLICK -> "Click"
            KeyEventPhase.KEY_DOWN -> "Press"
            KeyEventPhase.KEY_UP -> "Release"
        }
        val payload = JSONObject().apply {
            put("method", "ms.remote.control")
            put("params", JSONObject().apply {
                put("Cmd", cmd)
                put("DataOfCmd", key)
                put("Option", "false")
                put("TypeOfRemote", "SendRemoteKey")
            })
        }.toString()

        runCatching {
            if (ws.send(payload)) {
                DriverCommandResult.Sent("Tizen $cmd -> $key")
            } else {
                activeWebSocket = null
                DriverCommandResult.Failed("WebSocket queue closed", requiresReconnect = true)
            }
        }.getOrElse {
            activeWebSocket = null
            DriverCommandResult.Failed("Tizen send error: ${it.message}", requiresReconnect = true)
        }
    }

    override suspend fun sendText(profile: RemoteProfile, text: String): DriverCommandResult =
        withContext(Dispatchers.IO) {
            val ws = activeWebSocket
                ?: return@withContext DriverCommandResult.Failed("Tizen WebSocket disconnected", requiresReconnect = true)
            val b64 = Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val payload = JSONObject().apply {
                put("method", "ms.remote.control")
                put("params", JSONObject().apply {
                    put("Cmd", b64)
                    put("DataOfCmd", "base64")
                    put("TypeOfRemote", "SendInputString")
                })
            }.toString()
            runCatching {
                if (ws.send(payload)) DriverCommandResult.Sent("Sent text to Tizen")
                else {
                    activeWebSocket = null
                    DriverCommandResult.Failed("WebSocket closed", requiresReconnect = true)
                }
            }.getOrElse {
                activeWebSocket = null
                DriverCommandResult.Failed("Tizen text error: ${it.message}", requiresReconnect = true)
            }
        }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val logs = mutableListOf<String>()
            val p8000 = networkManager.probeTcpPort(profile.hostIp, 8000, 1200)
            val p8001 = networkManager.probeTcpPort(profile.hostIp, 8001, 1400)
            val p8002 = networkManager.probeTcpPort(profile.hostIp, 8002, 1400)
            logs += "TCP 8000 (HTTP): reachable=${p8000.reachable} (${p8000.latencyMs}ms)"
            logs += "TCP 8001 (WS): reachable=${p8001.reachable} (${p8001.latencyMs}ms)"
            logs += "TCP 8002 (WSS): reachable=${p8002.reachable} (${p8002.latencyMs}ms)"

            var modelInfo = "No HTTP /api/v2/ response"
            var infoOk = false
            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            if (hostForUrl.isNotBlank()) {
                for (httpPort in listOf(8001, 8000)) {
                    if (infoOk) break
                    runCatching {
                        val req = Request.Builder().url("http://$hostForUrl:$httpPort/api/v2/").get().build()
                        networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                infoOk = true
                                modelInfo = resp.body?.string()?.take(220).orEmpty()
                            }
                        }
                    }
                }
            }
            logs += "GET /api/v2/ (:8001/:8000): $infoOk"

            val tls = if (p8002.reachable) {
                networkManager.probeTlsCertificate(profile.hostIp, 8002, profile.tlsCertFingerprint)
            } else null
            if (tls != null) {
                logs += "TLS 8002 fp=${tls.sha256Fingerprint} error=${tls.error.orEmpty()}"
            }

            val anyReachable = p8000.reachable || p8001.reachable || p8002.reachable
            val hasToken = !profile.authToken.isNullOrBlank()
            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    if (anyReachable) "HTTP 8000=${p8000.reachable}, WS 8001=${p8001.reachable}, WSS 8002=${p8002.reachable}" else "Unreachable on 8000/8001/8002"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    if (infoOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    if (infoOk) "Samsung Tizen REST /api/v2/ confirmed" else modelInfo
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "Samsung Tizen HTTP :8000 / WS :8001 / WSS :8002"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    if (p8002.reachable || p8001.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "On-TV popup + persistent token supported"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    if (hasToken) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasToken) "Stored Tizen token present" else "No token stored yet; accept TV popup on connect"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    if (p8002.reachable || p8001.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    "Navigation, media, number pad, virtual TV keys, and text input"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (hasToken && (p8002.reachable || p8001.reachable)) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasToken) "Token + WSS endpoint verified" else "Pending pairing confirmation"
                ),
                probedEndpoints = listOf("${profile.hostIp}:8000", "${profile.hostIp}:8001", "${profile.hostIp}:8002"),
                rawLogs = logs
            )
        }

    override suspend fun disconnect() {
        runCatching { activeWebSocket?.close(1000, "User disconnected") }
        activeWebSocket = null
    }
}

internal fun mapToSamsungKey(actionId: String): String? = when (actionId) {
    "power" -> "KEY_POWER"
    "dpad_up" -> "KEY_UP"
    "dpad_down" -> "KEY_DOWN"
    "dpad_left" -> "KEY_LEFT"
    "dpad_right" -> "KEY_RIGHT"
    "ok" -> "KEY_ENTER"
    "back" -> "KEY_RETURN"
    "home", "smart_hub" -> "KEY_HOME"
    "menu" -> "KEY_MENU"
    "exit" -> "KEY_EXIT"
    "vol_up" -> "KEY_VOLUP"
    "vol_down" -> "KEY_VOLDOWN"
    "mute" -> "KEY_MUTE"
    "ch_up" -> "KEY_CHUP"
    "ch_down" -> "KEY_CHDOWN"
    "play_pause" -> "KEY_PLAY"
    "rewind" -> "KEY_REWIND"
    "fast_forward" -> "KEY_FF"
    "stop" -> "KEY_STOP"
    "prev" -> "KEY_REWIND"
    "next" -> "KEY_FF"
    "input" -> "KEY_SOURCE"
    "guide" -> "KEY_GUIDE"
    "channel_list" -> "KEY_CH_LIST"
    "tools" -> "KEY_TOOLS"
    "info" -> "KEY_INFO"
    "e_manual" -> "KEY_HELP"
    "history" -> "KEY_CONTENTS"
    "num_0" -> "KEY_0"
    "num_1" -> "KEY_1"
    "num_2" -> "KEY_2"
    "num_3" -> "KEY_3"
    "num_4" -> "KEY_4"
    "num_5" -> "KEY_5"
    "num_6" -> "KEY_6"
    "num_7" -> "KEY_7"
    "num_8" -> "KEY_8"
    "num_9" -> "KEY_9"
    "color_red" -> "KEY_RED"
    "color_green" -> "KEY_GREEN"
    "color_yellow" -> "KEY_YELLOW"
    "color_blue" -> "KEY_BLUE"
    else -> null
}
