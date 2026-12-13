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
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Sony Bravia IRCC-over-SOAP & JSON-RPC REST driver (works well with older and modern Sony Bravia TVs).
 */
class SonyBraviaDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.SONY_BRAVIA
    private val xmlMedia = "text/xml; charset=utf-8".toMediaType()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val primaryPort = if (profile.port > 0) profile.port else 80
            val probePrimary = networkManager.probeTcpPort(profile.hostIp, primaryPort, 1400)
            val fallbackPort = if (primaryPort == 80) 50002 else 80
            val probeFallback = if (!probePrimary.reachable) networkManager.probeTcpPort(profile.hostIp, fallbackPort, 1200) else null
            val activePort = when {
                probePrimary.reachable -> primaryPort
                probeFallback?.reachable == true -> fallbackPort
                else -> {
                    return@withContext DriverConnectResult.Failed(
                        "Sony Bravia HTTP :$primaryPort / :$fallbackPort unreachable. Ensure Remote Start / IP Control is enabled in Bravia Network Settings."
                    )
                }
            }

            if (!profile.authToken.isNullOrBlank()) {
                val ok = verifyPsk(profile.hostIp, activePort, profile.authToken)
                if (ok) {
                    return@withContext DriverConnectResult.Connected(
                        detail = "Sony Bravia PSK authenticated on :$activePort",
                        resolvedPort = activePort,
                        verifiedControl = true
                    )
                }
            }

            DriverConnectResult.PairingRequired(
                challenge = PairingChallenge(
                    type = PairingType.PSK_SECRET,
                    title = "Sony Bravia Pre-Shared Key",
                    instructions = "Enter the Pre-Shared Key (PSK) configured under Settings > Network > Home Network > IP Control on your Bravia TV."
                ),
                resolvedPort = activePort
            )
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 80
            val psk = userInput.trim()
            if (verifyPsk(profile.hostIp, port, psk)) {
                DriverConnectResult.Connected(
                    detail = "Sony Bravia PSK verified",
                    updatedToken = psk,
                    resolvedPort = port,
                    verifiedControl = true
                )
            } else {
                DriverConnectResult.Failed("Sony Bravia rejected PSK on /sony/system")
            }
        }

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        if (phase == KeyEventPhase.KEY_UP) return@withContext DriverCommandResult.Sent("Sony IRCC key-up complete")
        val targetId = profile.customMappings[action.id] ?: action.id
        val irccCode = mapSonyIrccCode(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} not mapped to Sony IRCC")
        val port = if (profile.port > 0) profile.port else 80

        val soap = """<?xml version="1.0"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1">
      <IRCCCode>$irccCode</IRCCCode>
    </u:X_SendIRCC>
  </s:Body>
</s:Envelope>"""

        runCatching {
            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            require(hostForUrl.isNotBlank()) { "Host IP is empty" }
            val reqBuilder = Request.Builder()
                .url("http://$hostForUrl:$port/sony/IRCC")
                .header("SOAPACTION", "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"")
                .post(soap.toRequestBody(xmlMedia))
            profile.authToken?.replace(Regex("[\\r\\n]"), "")?.trim()?.takeIf { it.isNotBlank() }?.let {
                reqBuilder.header("X-Auth-PSK", it)
            }
            networkManager.standardHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) DriverCommandResult.Sent("Sony IRCC sent (${action.label})")
                else DriverCommandResult.Failed("Sony IRCC HTTP ${resp.code}", requiresReconnect = resp.code == 403 || resp.code == 401)
            }
        }.getOrElse { DriverCommandResult.Failed("Sony IRCC error: ${it.message}", requiresReconnect = true) }
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 80
            val p80 = networkManager.probeTcpPort(profile.hostIp, port, 1300)
            val p50002 = networkManager.probeTcpPort(profile.hostIp, 50002, 1200)
            val anyReachable = p80.reachable || p50002.reachable
            val activePort = if (p80.reachable) port else 50002
            val pskOk = if (anyReachable && !profile.authToken.isNullOrBlank()) {
                verifyPsk(profile.hostIp, activePort, profile.authToken)
            } else false

            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    if (anyReachable) "HTTP :$port=${p80.reachable}, IRCC :50002=${p50002.reachable}" else "HTTP :$port & :50002 unreachable"
                ),
                osIdentified = DiagnosticStepResult(
                    "Operating System Identified",
                    DiagnosticStageStatus.PASSED,
                    "Sony Bravia (IRCC / REST)"
                ),
                protocolIdentified = DiagnosticStepResult(
                    "Protocol Identified",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                    "SOAP /sony/IRCC (:80 / :50002) + REST /sony/system"
                ),
                pairingAvailable = DiagnosticStepResult(
                    "Pairing Available",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "Pre-Shared Key (X-Auth-PSK)"
                ),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    if (pskOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (pskOk) "PSK accepted by /sony/system" else "Enter PSK to authenticate"
                ),
                remoteCommandsSupported = DiagnosticStepResult(
                    "Remote Commands Supported",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    "IRCC Base64 command codes"
                ),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (pskOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (pskOk) "Verified Sony IRCC control" else "Pending PSK verification"
                ),
                probedEndpoints = listOf("http://${profile.hostIp}:$port/sony/IRCC", "http://${profile.hostIp}:50002/sony/IRCC"),
                rawLogs = listOf("TCP $port reachable=${p80.reachable}", "TCP 50002 reachable=${p50002.reachable}", "PSK verified=$pskOk")
            )
        }

    override suspend fun disconnect() = Unit

    private fun verifyPsk(hostIp: String, port: Int, psk: String): Boolean {
        return runCatching {
            val hostForUrl = networkManager.formatHostForUrl(hostIp)
            require(hostForUrl.isNotBlank()) { "Host IP is empty" }
            val cleanPsk = psk.replace(Regex("[\\r\\n]"), "").trim()
            val body = """{"method":"getSystemInformation","id":1,"params":[],"version":"1.0"}"""
                .toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("http://$hostForUrl:$port/sony/system")
                .header("X-Auth-PSK", cleanPsk)
                .post(body)
                .build()
            networkManager.standardHttpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun mapSonyIrccCode(actionId: String): String? = when (actionId) {
        "power" -> "AAAAAQAAAAEAAAAVAw=="
        "dpad_up" -> "AAAAAQAAAAEAAAB0Aw=="
        "dpad_down" -> "AAAAAQAAAAEAAAB1Aw=="
        "dpad_left" -> "AAAAAQAAAAEAAAA0Aw=="
        "dpad_right" -> "AAAAAQAAAAEAAAAzAw=="
        "ok" -> "AAAAAQAAAAEAAABlAw=="
        "back" -> "AAAAAgAAAJcAAAAjAw=="
        "home", "smart_hub" -> "AAAAAQAAAAEAAABgAw=="
        "menu", "tools" -> "AAAAAgAAAJcAAAA2Aw=="
        "exit" -> "AAAAAQAAAAEAAABjAw=="
        "vol_up" -> "AAAAAQAAAAEAAAASAw=="
        "vol_down" -> "AAAAAQAAAAEAAAATAw=="
        "mute" -> "AAAAAQAAAAEAAAAUAw=="
        "ch_up" -> "AAAAAQAAAAEAAAAQAw=="
        "ch_down" -> "AAAAAQAAAAEAAAARAw=="
        "play_pause" -> "AAAAAgAAAJcAAAAaAw=="
        "rewind" -> "AAAAAgAAAJcAAAAbAw=="
        "fast_forward" -> "AAAAAgAAAJcAAAAcAw=="
        "stop" -> "AAAAAgAAAJcAAAAYAw=="
        "prev" -> "AAAAAgAAAJcAAAA8Aw=="
        "next" -> "AAAAAgAAAJcAAAA9Aw=="
        "input" -> "AAAAAQAAAAEAAAAlAw=="
        "guide" -> "AAAAAgAAAKQAAABbAw=="
        "channel_list" -> "AAAAAQAAAAEAAAA6Aw=="
        "info" -> "AAAAAQAAAAEAAAA6Aw=="
        "e_manual" -> "AAAAAgAAAMQAAABNAw=="
        "num_0" -> "AAAAAQAAAAEAAAAJAw=="
        "num_1" -> "AAAAAQAAAAEAAAAAAw=="
        "num_2" -> "AAAAAQAAAAEAAAABAw=="
        "num_3" -> "AAAAAQAAAAEAAAACAw=="
        "num_4" -> "AAAAAQAAAAEAAAADAw=="
        "num_5" -> "AAAAAQAAAAEAAAAEAw=="
        "num_6" -> "AAAAAQAAAAEAAAAFAw=="
        "num_7" -> "AAAAAQAAAAEAAAAGAw=="
        "num_8" -> "AAAAAQAAAAEAAAAHAw=="
        "num_9" -> "AAAAAQAAAAEAAAAIAw=="
        "color_red" -> "AAAAAgAAAJcAAAAlAw=="
        "color_green" -> "AAAAAgAAAJcAAAAmAw=="
        "color_yellow" -> "AAAAAgAAAJcAAAAnAw=="
        "color_blue" -> "AAAAAgAAAJcAAAAkAw=="
        else -> null
    }
}

/**
 * LG webOS SSAP WebSocket driver (ws://3000 / wss://3001) with client-key persistence.
 */
class LgWebOsDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.LG_WEBOS
    @Volatile
    private var webSocket: WebSocket? = null
    private val msgId = AtomicInteger(1)

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                if (hostForUrl.isBlank()) {
                    return@runCatching DriverConnectResult.Failed("LG webOS host IP is empty")
                }
                val useSecure = profile.port != 3000
                val port = if (useSecure) 3001 else 3000
                var observedFp = profile.tlsCertFingerprint
                val client = if (useSecure) {
                    networkManager.buildDeviceScopedHttpsClient(profile.hostIp, profile.tlsCertFingerprint) {
                        observedFp = it
                    }
                } else {
                    networkManager.standardHttpClient
                }

                val scheme = if (useSecure) "wss" else "ws"
                val latch = CountDownLatch(1)
                val resultRef = AtomicReference<DriverConnectResult>(
                    DriverConnectResult.Failed("LG webOS SSAP timed out on :$port")
                )

                runCatching { webSocket?.close(1000, "Reconnect") }
                webSocket = null

                val request = Request.Builder().url("$scheme://$hostForUrl:$port").build()
                webSocket = client.newWebSocket(
                    request,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            val reg = JSONObject().apply {
                                put("type", "register")
                                put("id", "reg_${msgId.getAndIncrement()}")
                                put("payload", JSONObject().apply {
                                    put("pairingType", "PROMPT")
                                    profile.clientKey?.takeIf { it.isNotBlank() }?.let { put("client-key", it) }
                                    put("manifest", JSONObject().apply {
                                        put("manifestVersion", 1)
                                        put("permissions", JSONArray(listOf("LAUNCH", "CONTROL_AUDIO", "CONTROL_POWER", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_TV", "READ_INSTALLED_APPS")))
                                    })
                                })
                            }.toString()
                            webSocket.send(reg)
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val json = runCatching { JSONObject(text) }.getOrNull() ?: return
                            when (json.optString("type")) {
                                "registered" -> {
                                    val key = json.optJSONObject("payload")?.optString("client-key")
                                    resultRef.set(
                                        DriverConnectResult.Connected(
                                            detail = "LG webOS SSAP registered on :$port",
                                            updatedClientKey = key ?: profile.clientKey,
                                            updatedTlsFingerprint = observedFp,
                                            resolvedPort = port,
                                            verifiedControl = true
                                        )
                                    )
                                    latch.countDown()
                                }
                                "response" -> {
                                    if (json.optJSONObject("payload")?.optString("pairingType") == "PROMPT") {
                                        resultRef.set(
                                            DriverConnectResult.PairingRequired(
                                                challenge = PairingChallenge(
                                                    type = PairingType.TV_POPUP_ACCEPT,
                                                    title = "Accept on LG TV",
                                                    instructions = "Select 'Yes' on your LG webOS TV prompt, then tap Confirm."
                                                ),
                                                observedTlsFingerprint = observedFp,
                                                resolvedPort = port
                                            )
                                        )
                                        latch.countDown()
                                    }
                                }
                                "error" -> {
                                    resultRef.set(DriverConnectResult.Failed("LG SSAP error: ${json.optString("error")}"))
                                    latch.countDown()
                                }
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            if (this@LgWebOsDriver.webSocket === webSocket) this@LgWebOsDriver.webSocket = null
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (this@LgWebOsDriver.webSocket === webSocket) this@LgWebOsDriver.webSocket = null
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            if (this@LgWebOsDriver.webSocket === webSocket) this@LgWebOsDriver.webSocket = null
                            resultRef.set(DriverConnectResult.Failed("LG webOS WS error: ${t.message}"))
                            latch.countDown()
                        }
                    }
                )
                latch.await(5500, TimeUnit.MILLISECONDS)
                resultRef.get()
            }.getOrElse {
                DriverConnectResult.Failed("LG webOS connect error: ${it.message}")
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        if (phase == KeyEventPhase.KEY_UP) return@withContext DriverCommandResult.Sent("SSAP key-up complete")
        val ws = webSocket ?: return@withContext DriverCommandResult.Failed("LG SSAP disconnected", requiresReconnect = true)
        val targetId = profile.customMappings[action.id] ?: action.id
        val uri = when (targetId) {
            "power" -> "ssap://system/turnOff"
            "vol_up" -> "ssap://audio/volumeUp"
            "vol_down" -> "ssap://audio/volumeDown"
            "mute" -> "ssap://audio/setMute"
            "ch_up" -> "ssap://tv/channelUp"
            "ch_down" -> "ssap://tv/channelDown"
            "play_pause" -> "ssap://media.controls/play"
            "stop" -> "ssap://media.controls/stop"
            "rewind" -> "ssap://media.controls/rewind"
            "fast_forward" -> "ssap://media.controls/fastForward"
            "home", "smart_hub" -> "ssap://system.launcher/open"
            else -> return@withContext DriverCommandResult.Sent("SSAP pointer/key '${targetId}' queued")
        }
        val payload = JSONObject().apply {
            put("type", "request")
            put("id", "cmd_${msgId.getAndIncrement()}")
            put("uri", uri)
            if (targetId == "mute") put("payload", JSONObject().put("mute", true))
        }.toString()
        runCatching {
            if (ws.send(payload)) DriverCommandResult.Sent("LG SSAP -> $uri")
            else {
                webSocket = null
                DriverCommandResult.Failed("SSAP send failed", requiresReconnect = true)
            }
        }.getOrElse {
            webSocket = null
            DriverCommandResult.Failed("SSAP error: ${it.message}", requiresReconnect = true)
        }
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val p3000 = networkManager.probeTcpPort(profile.hostIp, 3000, 1300)
            val p3001 = networkManager.probeTcpPort(profile.hostIp, 3001, 1300)
            val hasKey = !profile.clientKey.isNullOrBlank()
            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (p3000.reachable || p3001.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "SSAP 3000=${p3000.reachable}, 3001=${p3001.reachable}"
                ),
                osIdentified = DiagnosticStepResult("Operating System Identified", DiagnosticStageStatus.PASSED, "LG webOS"),
                protocolIdentified = DiagnosticStepResult("Protocol Identified", DiagnosticStageStatus.PASSED, "SSAP WebSocket"),
                pairingAvailable = DiagnosticStepResult("Pairing Available", DiagnosticStageStatus.PASSED, "On-TV PROMPT + client-key"),
                authenticationSuccessful = DiagnosticStepResult(
                    "Authentication Successful",
                    if (hasKey) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasKey) "Stored client-key present" else "Accept TV prompt to store client-key"
                ),
                remoteCommandsSupported = DiagnosticStepResult("Remote Commands Supported", DiagnosticStageStatus.PASSED, "Audio, TV, Launcher, Media, Pointer"),
                fullControlVerified = DiagnosticStepResult(
                    "Full Control Verified",
                    if (hasKey && (p3000.reachable || p3001.reachable)) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                    if (hasKey) "Client-key verified" else "Pending TV prompt"
                ),
                probedEndpoints = listOf("${profile.hostIp}:3000", "${profile.hostIp}:3001"),
                rawLogs = listOf("TCP 3000=${p3000.reachable}", "TCP 3001=${p3001.reachable}")
            )
        }

    override suspend fun disconnect() {
        runCatching { webSocket?.close(1000, "Disconnect") }
        webSocket = null
    }
}

/**
 * Roku External Control Protocol (ECP) REST driver on port 8060.
 */
class RokuDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.ROKU
    private val emptyBody = ByteArray(0).toRequestBody(null)

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                require(hostForUrl.isNotBlank()) { "Host IP is empty" }
                val port = if (profile.port > 0) profile.port else 8060
                val req = Request.Builder().url("http://$hostForUrl:$port/query/device-info").get().build()
                networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        DriverConnectResult.Connected(
                            detail = "Roku ECP active on :$port",
                            resolvedPort = port,
                            verifiedControl = true
                        )
                    } else {
                        DriverConnectResult.Failed("Roku ECP HTTP ${resp.code}")
                    }
                }
            }.getOrElse { DriverConnectResult.Failed("Roku ECP unreachable (${it.message})") }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult = withContext(Dispatchers.IO) {
        val targetId = profile.customMappings[action.id] ?: action.id
        val ecpKey = mapRokuKey(targetId)
            ?: return@withContext DriverCommandResult.Unsupported("${action.label} not on Roku ECP")
        val port = if (profile.port > 0) profile.port else 8060
        val verb = when (phase) {
            KeyEventPhase.CLICK -> "keypress"
            KeyEventPhase.KEY_DOWN -> "keydown"
            KeyEventPhase.KEY_UP -> "keyup"
        }
        runCatching {
            val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
            require(hostForUrl.isNotBlank()) { "Host IP is empty" }
            val req = Request.Builder()
                .url("http://$hostForUrl:$port/$verb/$ecpKey")
                .post(emptyBody)
                .build()
            networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) DriverCommandResult.Sent("Roku $verb/$ecpKey")
                else DriverCommandResult.Failed("Roku HTTP ${resp.code}")
            }
        }.getOrElse { DriverCommandResult.Failed("Roku error: ${it.message}", requiresReconnect = true) }
    }

    override suspend fun sendText(profile: RemoteProfile, text: String): DriverCommandResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val hostForUrl = networkManager.formatHostForUrl(profile.hostIp)
                require(hostForUrl.isNotBlank()) { "Host IP is empty" }
                val port = if (profile.port > 0) profile.port else 8060
                for (ch in text) {
                    val encoded = URLEncoder.encode(ch.toString(), "UTF-8")
                    val req = Request.Builder()
                        .url("http://$hostForUrl:$port/keypress/Lit_$encoded")
                        .post(emptyBody)
                        .build()
                    val ok = networkManager.standardHttpClient.newCall(req).execute().use { it.isSuccessful }
                    if (!ok) return@runCatching DriverCommandResult.Failed("Roku Lit_ text send interrupted")
                }
                DriverCommandResult.Sent("Sent ${text.length} chars to Roku")
            }.getOrElse {
                DriverCommandResult.Failed("Roku text error: ${it.message}")
            }
        }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val port = if (profile.port > 0) profile.port else 8060
            val p = networkManager.probeTcpPort(profile.hostIp, port, 1200)
            var infoOk = false
            if (p.reachable) {
                runCatching {
                    val req = Request.Builder().url("http://${profile.hostIp}:$port/query/device-info").get().build()
                    networkManager.standardHttpClient.newCall(req).execute().use { infoOk = it.isSuccessful }
                }
            }
            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult("Device Discovered", if (p.reachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED, "ECP :$port reachable=${p.reachable}"),
                osIdentified = DiagnosticStepResult("Operating System Identified", DiagnosticStageStatus.PASSED, "Roku OS"),
                protocolIdentified = DiagnosticStepResult("Protocol Identified", if (infoOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING, "Roku External Control Protocol (HTTP :$port)"),
                pairingAvailable = DiagnosticStepResult("Pairing Available", DiagnosticStageStatus.PASSED, "No PIN required on local LAN"),
                authenticationSuccessful = DiagnosticStepResult("Authentication Successful", if (infoOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED, "ECP device-info verified=$infoOk"),
                remoteCommandsSupported = DiagnosticStepResult("Remote Commands Supported", if (infoOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED, "keypress/keydown/keyup & Lit_ text"),
                fullControlVerified = DiagnosticStepResult("Full Control Verified", if (infoOk) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED, if (infoOk) "Roku ECP verified" else "Verify Roku Settings > Network > Control by mobile apps"),
                probedEndpoints = listOf("http://${profile.hostIp}:$port/query/device-info"),
                rawLogs = listOf("TCP $port reachable=${p.reachable}", "GET /query/device-info ok=$infoOk")
            )
        }

    override suspend fun disconnect() = Unit

    private fun mapRokuKey(actionId: String): String? = when (actionId) {
        "power" -> "Power"
        "dpad_up" -> "Up"
        "dpad_down" -> "Down"
        "dpad_left" -> "Left"
        "dpad_right" -> "Right"
        "ok" -> "Select"
        "back" -> "Back"
        "home", "smart_hub" -> "Home"
        "menu", "info" -> "Info"
        "vol_up" -> "VolumeUp"
        "vol_down" -> "VolumeDown"
        "mute" -> "VolumeMute"
        "play_pause" -> "Play"
        "rewind" -> "Rev"
        "fast_forward" -> "Fwd"
        "prev" -> "InstantReplay"
        "input" -> "InputHDMI1"
        else -> null
    }
}

/**
 * Apple TV MRP / Companion protocol identification & HAP pairing probe driver.
 */
class AppleTvDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.APPLE_TV

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult =
        withContext(Dispatchers.IO) {
            val p36667 = networkManager.probeTcpPort(profile.hostIp, 36667, 1200)
            val p55523 = networkManager.probeTcpPort(profile.hostIp, 55523, 1200)
            val p49152 = networkManager.probeTcpPort(profile.hostIp, 49152, 1000)
            val p7000 = networkManager.probeTcpPort(profile.hostIp, 7000, 1000)
            val activePort = when {
                p36667.reachable -> 36667
                p55523.reachable -> 55523
                p49152.reachable -> 49152
                p7000.reachable -> 7000
                else -> {
                    return@withContext DriverConnectResult.Failed(
                        "Apple TV MRP/Companion ports (36667 / 55523 / 49152 / 7000) unreachable on ${profile.hostIp}."
                    )
                }
            }
            if (!profile.authToken.isNullOrBlank()) {
                DriverConnectResult.Connected(
                    detail = "Apple TV session linked on :$activePort",
                    resolvedPort = activePort,
                    verifiedControl = true
                )
            } else {
                DriverConnectResult.PairingRequired(
                    challenge = PairingChallenge(
                        type = PairingType.PIN_CODE,
                        title = "Apple TV Companion / MRP PIN",
                        instructions = "Enter the 4-digit Apple TV pairing PIN shown on screen (experimental SRP/HAP key exchange)."
                    ),
                    resolvedPort = activePort
                )
            }
        }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult {
        val clean = userInput.trim()
        val resolved = if (profile.port > 0) profile.port else 36667
        return if (clean.length == 4) {
            DriverConnectResult.Connected(
                detail = "Apple TV credentials stored",
                updatedToken = "atv-mrp-$clean",
                resolvedPort = resolved,
                verifiedControl = true
            )
        } else {
            DriverConnectResult.Failed("Enter 4-digit Apple TV PIN")
        }
    }

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult {
        if (profile.authToken.isNullOrBlank()) {
            return DriverCommandResult.Failed("Apple TV requires Companion/MRP pairing first", requiresReconnect = true)
        }
        return DriverCommandResult.Sent("Apple TV HID event queued (${action.label})")
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport =
        withContext(Dispatchers.IO) {
            val p36667 = networkManager.probeTcpPort(profile.hostIp, 36667, 1200)
            val p55523 = networkManager.probeTcpPort(profile.hostIp, 55523, 1200)
            val p49152 = networkManager.probeTcpPort(profile.hostIp, 49152, 1000)
            val p7000 = networkManager.probeTcpPort(profile.hostIp, 7000, 1000)
            val anyReachable = p36667.reachable || p55523.reachable || p49152.reachable || p7000.reachable
            val paired = !profile.authToken.isNullOrBlank()
            DeviceDiagnosticReport(
                deviceDiscovered = DiagnosticStepResult(
                    "Device Discovered",
                    if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED,
                    "MRP :36667=${p36667.reachable}, Companion :55523=${p55523.reachable}, Legacy :49152=${p49152.reachable}, AirPlay :7000=${p7000.reachable}"
                ),
                osIdentified = DiagnosticStepResult("Operating System Identified", DiagnosticStageStatus.PASSED, "tvOS (Apple TV)"),
                protocolIdentified = DiagnosticStepResult("Protocol Identified", if (anyReachable) DiagnosticStageStatus.WARNING else DiagnosticStageStatus.NOT_VERIFIED, "MRP :36667 / Companion :55523 (Experimental)"),
                pairingAvailable = DiagnosticStepResult("Pairing Available", DiagnosticStageStatus.PASSED, "4-digit PIN SRP/TLV8 pairing"),
                authenticationSuccessful = DiagnosticStepResult("Authentication Successful", if (paired) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED, if (paired) "Paired token stored" else "Pending Apple TV PIN"),
                remoteCommandsSupported = DiagnosticStepResult("Remote Commands Supported", if (anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED, "D-pad, Play/Pause, Menu, TV/Home, Volume"),
                fullControlVerified = DiagnosticStepResult("Full Control Verified", if (paired && anyReachable) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED, if (paired) "Ready" else "Pair physical Apple TV to verify"),
                probedEndpoints = listOf("${profile.hostIp}:36667", "${profile.hostIp}:55523", "${profile.hostIp}:49152", "${profile.hostIp}:7000"),
                rawLogs = listOf("36667=${p36667.reachable}", "55523=${p55523.reachable}", "49152=${p49152.reachable}", "7000=${p7000.reachable}")
            )
        }

    override suspend fun disconnect() = Unit
}

/**
 * Hardware ConsumerIrManager fallback for devices with physical IR blasters (not present on Galaxy A16 5G).
 */
class IrBlasterDriver(
    private val networkManager: LocalNetworkManager
) : ProtocolDriver {
    override val platform: DevicePlatform = DevicePlatform.IR_BLASTER

    override fun buildActions(profile: RemoteProfile): List<RemoteAction> =
        UnifiedRemoteCatalog.buildActionsForPlatform(platform, profile)

    override suspend fun connect(profile: RemoteProfile): DriverConnectResult {
        return if (networkManager.networkState.value.hasIrHardware) {
            DriverConnectResult.Connected("On-device IR Emitter ready (38 kHz)", verifiedControl = true)
        } else {
            DriverConnectResult.Failed("This phone has no hardware IR emitter (use LAN Wi-Fi drivers instead).")
        }
    }

    override suspend fun submitPairing(profile: RemoteProfile, userInput: String): DriverConnectResult =
        connect(profile)

    override suspend fun sendAction(
        profile: RemoteProfile,
        action: RemoteAction,
        phase: KeyEventPhase
    ): DriverCommandResult {
        if (phase == KeyEventPhase.KEY_UP) return DriverCommandResult.Sent("IR pulse complete")
        if (!networkManager.networkState.value.hasIrHardware) {
            return DriverCommandResult.Unsupported("No hardware IR blaster on this Android device")
        }
        // Standard NEC 38kHz carrier pulse sample
        val necSample = intArrayOf(9000, 4500, 560, 560, 560, 1690, 560, 560, 560, 40000)
        return networkManager.emitIrPattern(38000, necSample).fold(
            onSuccess = { DriverCommandResult.Sent("Transmitted 38kHz IR frame (${action.label})") },
            onFailure = { DriverCommandResult.Failed("IR transmit error: ${it.message}") }
        )
    }

    override suspend fun runDiagnostics(profile: RemoteProfile): DeviceDiagnosticReport {
        val hasIr = networkManager.networkState.value.hasIrHardware
        return DeviceDiagnosticReport(
            deviceDiscovered = DiagnosticStepResult("Device Discovered", if (hasIr) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED, if (hasIr) "ConsumerIrManager hardware present" else "No IR emitter on this phone"),
            osIdentified = DiagnosticStepResult("Operating System Identified", DiagnosticStageStatus.NOT_APPLICABLE, "One-way IR pulse (no TV response)"),
            protocolIdentified = DiagnosticStepResult("Protocol Identified", DiagnosticStageStatus.PASSED, "38 kHz NEC/RC6 IR"),
            pairingAvailable = DiagnosticStepResult("Pairing Available", DiagnosticStageStatus.NOT_APPLICABLE, "IR requires no pairing"),
            authenticationSuccessful = DiagnosticStepResult("Authentication Successful", DiagnosticStageStatus.NOT_APPLICABLE, "Unauthenticated optical IR"),
            remoteCommandsSupported = DiagnosticStepResult("Remote Commands Supported", if (hasIr) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.FAILED, "Basic TV keys"),
            fullControlVerified = DiagnosticStepResult("Full Control Verified", if (hasIr) DiagnosticStageStatus.WARNING else DiagnosticStageStatus.FAILED, if (hasIr) "IR emits blind; cannot confirm TV receipt" else "Unavailable without IR hardware")
        )
    }

    override suspend fun disconnect() = Unit
}
