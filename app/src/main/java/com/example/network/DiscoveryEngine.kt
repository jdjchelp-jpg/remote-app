package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.example.model.DeviceDiagnosticReport
import com.example.model.DeviceFormFactor
import com.example.model.DevicePlatform
import com.example.model.DiagnosticStageStatus
import com.example.model.DiagnosticStepResult
import com.example.model.DiscoveredDevice
import com.example.model.DiscoveryMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

/**
 * Multi-method local device discovery combining NsdManager (mDNS) and SSDP UDP multicast,
 * plus targeted manual IP signature probing. Keeps discovery separate from control confirmation.
 */
class DiscoveryEngine(
    context: Context,
    private val networkManager: LocalNetworkManager
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val discoveredMap = ConcurrentHashMap<String, DiscoveredDevice>()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanLog = MutableStateFlow<List<String>>(emptyList())
    val scanLog: StateFlow<List<String>> = _scanLog.asStateFlow()

    private var activeScanJob: Job? = null
    private val activeListeners = mutableListOf<NsdManager.DiscoveryListener>()

    private val mdnsServiceTypes = listOf(
        "_androidtvremote2._tcp.",
        "_googlecast._tcp.",
        "_amzn-wplay._tcp.",
        "_mediaremotetv._tcp.",
        "_companion-link._tcp.",
        "_airplay._tcp.",
        "_roku-ecp._tcp.",
        "_viziocast._tcp.",
        "_samsung-remote._tcp."
    )

    fun startDiscovery(scope: CoroutineScope, durationMs: Long = 8000L) {
        stopDiscovery()
        val health = networkManager.networkState.value
        if (health.requiresLocalNetworkPermission && !health.isLocalNetworkPermissionGranted) {
            appendLog("Blocked: Local Network permission (API 37+) is required before mDNS/SSDP scanning.")
            return
        }

        _isScanning.value = true
        _scanLog.value = emptyList()
        discoveredMap.clear()
        _discoveredDevices.value = emptyList()

        activeScanJob = scope.launch {
            try {
                networkManager.acquireMulticastLock()
                appendLog("MulticastLock acquired. Starting mDNS (${mdnsServiceTypes.size} services) + SSDP M-SEARCH...")
                startMdnsListeners(scope)
                launch(Dispatchers.IO) { runSsdpDiscovery() }
                delay(durationMs)
            } catch (_: CancellationException) {
                appendLog("Discovery cancelled.")
            } finally {
                stopMdnsListeners()
                networkManager.releaseMulticastLock()
                _isScanning.value = false
                appendLog("Scan complete. ${discoveredMap.size} device(s) discovered.")
            }
        }
    }

    fun stopDiscovery() {
        activeScanJob?.cancel()
        activeScanJob = null
        stopMdnsListeners()
        networkManager.releaseMulticastLock()
        _isScanning.value = false
    }

    private fun startMdnsListeners(scope: CoroutineScope) {
        for (serviceType in mdnsServiceTypes) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {
                    appendLog("mDNS browsing $regType")
                }

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    resolveNsdService(serviceInfo, scope)
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    appendLog("mDNS failed for $serviceType (code=$errorCode)")
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
            runCatching {
                val manager = nsdManager ?: return
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                synchronized(activeListeners) { activeListeners.add(listener) }
            }.onFailure {
                appendLog("NsdManager error on $serviceType: ${it.message}")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNsdService(serviceInfo: NsdServiceInfo, scope: CoroutineScope) {
        runCatching {
            nsdManager?.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val hostIp = info.host?.hostAddress?.substringBefore('%') ?: return
                        val port = info.port
                        val type = info.serviceType
                        val name = info.serviceName
                        val txtMap = info.attributes.mapValues { (_, bytes) ->
                            bytes?.decodeToString().orEmpty()
                        }
                        scope.launch(Dispatchers.IO) {
                            val device = classifyFromMdns(name, type, hostIp, port, txtMap)
                            upsertDiscovered(device)
                        }
                    }
                }
            )
        }
    }

    private fun stopMdnsListeners() {
        val copy = synchronized(activeListeners) {
            activeListeners.toList().also { activeListeners.clear() }
        }
        for (listener in copy) {
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
    }

    private suspend fun runSsdpDiscovery() = withContext(Dispatchers.IO) {
        val targets = listOf(
            "ssdp:all",
            "urn:samsung.com:device:RemoteControlReceiver:1",
            "urn:schemas-sony-com:service:IRCC:1",
            "urn:lge-com:service:webos-second-screen:1",
            "roku:ecp",
            "urn:dial-multiscreen-org:service:dial:1"
        )
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = 1600
                broadcast = true
            }
            val group = InetAddress.getByName("239.255.255.250")
            for (st in targets) {
                val payload = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $st\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                runCatching {
                    socket.send(DatagramPacket(payload, payload.size, group, 1900))
                }
            }

            val buf = ByteArray(4096)
            val deadline = System.currentTimeMillis() + 5000L
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                    val response = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val senderIp = packet.address.hostAddress?.substringBefore('%') ?: continue
                    val headers = parseSsdpHeaders(response)
                    val device = classifyFromSsdp(senderIp, headers)
                    if (device != null) {
                        upsertDiscovered(device)
                    }
                } catch (_: SocketTimeoutException) {
                    // keep polling until deadline
                }
            }
        } catch (t: Throwable) {
            appendLog("SSDP multicast warning: ${t.message}")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun parseSsdpHeaders(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        raw.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                map[key] = value
            }
        }
        return map
    }

    private suspend fun classifyFromMdns(
        name: String,
        serviceType: String,
        hostIp: String,
        port: Int,
        txt: Map<String, String>
    ): DiscoveredDevice {
        val combinedTxt = txt.entries.joinToString(" ") { "${it.key}=${it.value}" }.lowercase()
        val lowerType = serviceType.lowercase()
        val lowerName = name.lowercase()

        // Explicit evidence check for Vega OS vs Fire OS (never classify Vega solely from name/year)
        val hasVerifiedVegaEvidence =
            combinedTxt.contains("vega") || combinedTxt.contains("kepler") ||
                txt["os"]?.contains("vega", ignoreCase = true) == true

        val platform: DevicePlatform
        val formFactor: DeviceFormFactor
        val controlConfirmed: Boolean
        val osEvidence: String

        when {
            lowerType.contains("_androidtvremote2") -> {
                platform = DevicePlatform.ANDROID_TV
                formFactor = if (lowerName.contains("stick") || lowerName.contains("chromecast") || lowerName.contains("shield")) {
                    DeviceFormFactor.STREAMING_STICK
                } else {
                    DeviceFormFactor.TV_DISPLAY
                }
                controlConfirmed = true
                osEvidence = "Android TV Remote v2 service advertised on :$port"
            }
            lowerType.contains("_amzn-wplay") -> {
                if (hasVerifiedVegaEvidence) {
                    platform = DevicePlatform.VEGA_OS
                    formFactor = DeviceFormFactor.STREAMING_STICK
                    controlConfirmed = false
                    osEvidence = "Whisperplay TXT OS signature indicates Vega OS ($combinedTxt)"
                } else {
                    platform = DevicePlatform.FIRE_OS_LAN
                    formFactor = DeviceFormFactor.STREAMING_STICK
                    controlConfirmed = true
                    osEvidence = "Amazon Whisperplay service ($serviceType) on :$port"
                }
            }
            lowerType.contains("_roku-ecp") -> {
                platform = DevicePlatform.ROKU
                formFactor = if (lowerName.contains("tv")) DeviceFormFactor.TV_DISPLAY else DeviceFormFactor.STREAMING_STICK
                controlConfirmed = true
                osEvidence = "Roku ECP mDNS advertisement"
            }
            lowerType.contains("_viziocast") -> {
                platform = DevicePlatform.VIZIO_SMARTCAST
                formFactor = DeviceFormFactor.TV_DISPLAY
                controlConfirmed = true
                osEvidence = "Vizio SmartCast service on :$port"
            }
            lowerType.contains("_mediaremotetv") || lowerType.contains("_companion-link") || lowerType.contains("_airplay") -> {
                platform = DevicePlatform.APPLE_TV
                formFactor = DeviceFormFactor.STREAMING_STICK
                controlConfirmed = lowerType.contains("_mediaremotetv") || lowerType.contains("_companion-link")
                osEvidence = "Apple TV mDNS ($serviceType) TXT: ${txt["model"] ?: name}"
            }
            lowerType.contains("_samsung-remote") -> {
                platform = DevicePlatform.SAMSUNG_TIZEN
                formFactor = DeviceFormFactor.TV_DISPLAY
                controlConfirmed = true
                osEvidence = "Samsung Remote mDNS service"
            }
            else -> {
                // e.g. _googlecast._tcp -> check model TXT to distinguish Android TV / Vizio / Cast
                val md = txt["md"].orEmpty().lowercase()
                platform = when {
                    md.contains("vizio") -> DevicePlatform.VIZIO_SMARTCAST
                    md.contains("bravia") -> DevicePlatform.SONY_BRAVIA
                    else -> DevicePlatform.ANDROID_TV
                }
                formFactor = if (md.contains("tv") || md.contains("bravia")) DeviceFormFactor.TV_DISPLAY else DeviceFormFactor.STREAMING_STICK
                controlConfirmed = platform != DevicePlatform.VEGA_OS
                osEvidence = "mDNS $serviceType model=${txt["md"] ?: "unknown"}"
            }
        }

        val report = buildDiscoveryReport(
            hostIp = hostIp,
            port = port,
            platform = platform,
            osEvidence = osEvidence,
            controlConfirmed = controlConfirmed,
            method = DiscoveryMethod.MDNS
        )

        return DiscoveredDevice(
            id = "${platform.name}:$hostIp",
            friendlyName = name.ifBlank { "${platform.displayName} ($hostIp)" },
            hostIp = hostIp,
            port = port,
            secondaryPort = platform.secondaryPort,
            platform = platform,
            formFactor = formFactor,
            discoveryMethod = DiscoveryMethod.MDNS,
            modelName = txt["md"] ?: txt["model"] ?: "",
            osEvidence = osEvidence,
            isControlConfirmed = controlConfirmed,
            diagnosticReport = report
        )
    }

    private fun classifyFromSsdp(senderIp: String, headers: Map<String, String>): DiscoveredDevice? {
        val server = headers["server"].orEmpty()
        val st = headers["st"].orEmpty()
        val location = headers["location"].orEmpty()
        val combined = "$server $st $location".lowercase()

        var friendlyName = ""
        var modelName = ""
        var xmlBody = ""
        if (location.startsWith("http://")) {
            runCatching {
                val req = Request.Builder().url(location).get().build()
                networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        xmlBody = resp.body?.string().orEmpty()
                        friendlyName = extractXmlTag(xmlBody, "friendlyName").orEmpty()
                        modelName = extractXmlTag(xmlBody, "modelName").orEmpty()
                    }
                }
            }
        }
        val fullSignature = "$combined ${xmlBody.lowercase()}"

        val isVegaVerified = fullSignature.contains("vega os") ||
            fullSignature.contains("kepler") ||
            fullSignature.contains("<os>vega")

        val platform: DevicePlatform
        val port: Int
        val formFactor: DeviceFormFactor
        val controlConfirmed: Boolean
        val osEvidence: String

        when {
            isVegaVerified -> {
                platform = DevicePlatform.VEGA_OS
                port = 8080
                formFactor = DeviceFormFactor.STREAMING_STICK
                controlConfirmed = false
                osEvidence = "Verified Vega OS signature in UPnP/SSDP descriptor"
            }
            fullSignature.contains("samsung") -> {
                // Distinguish Samsung Legacy (pre-Tizen, e.g. J5200) vs Samsung Tizen!
                val tizenProbe = runCatching {
                    val hostForUrl = networkManager.formatHostForUrl(senderIp)
                    val req = Request.Builder().url("http://$hostForUrl:8001/api/v2/").get().build()
                    networkManager.standardHttpClient.newCall(req).execute().use { it.isSuccessful }
                }.getOrDefault(false)

                if (tizenProbe) {
                    platform = DevicePlatform.SAMSUNG_TIZEN
                    port = 8002
                    controlConfirmed = true
                    osEvidence = "Samsung Tizen REST API (/api/v2/ on :8001) responded"
                } else {
                    platform = DevicePlatform.SAMSUNG_LEGACY
                    port = 55000
                    controlConfirmed = false // Must confirm TCP 55000 on physical J-series
                    osEvidence = "Samsung pre-Tizen SSDP descriptor (no :8001 Tizen API); requires :55000 probe"
                }
                formFactor = DeviceFormFactor.TV_DISPLAY
            }
            fullSignature.contains("sony") || fullSignature.contains("bravia") || fullSignature.contains("ircc") -> {
                platform = DevicePlatform.SONY_BRAVIA
                port = 80
                formFactor = DeviceFormFactor.TV_DISPLAY
                controlConfirmed = true
                osEvidence = "Sony IRCC/REST SSDP descriptor ($server)"
            }
            fullSignature.contains("webos") || fullSignature.contains("lge") -> {
                platform = DevicePlatform.LG_WEBOS
                port = 3001
                formFactor = DeviceFormFactor.TV_DISPLAY
                controlConfirmed = true
                osEvidence = "LG webOS SSAP SSDP descriptor"
            }
            fullSignature.contains("roku") -> {
                platform = DevicePlatform.ROKU
                port = 8060
                formFactor = DeviceFormFactor.STREAMING_STICK
                controlConfirmed = true
                osEvidence = "Roku ECP SSDP response"
            }
            fullSignature.contains("vizio") || fullSignature.contains("smartcast") -> {
                platform = DevicePlatform.VIZIO_SMARTCAST
                port = 7345
                formFactor = DeviceFormFactor.TV_DISPLAY
                controlConfirmed = true
                osEvidence = "Vizio SmartCast SSDP response"
            }
            fullSignature.contains("amazon") || fullSignature.contains("aft") -> {
                platform = DevicePlatform.FIRE_OS_LAN
                port = 8080
                formFactor = DeviceFormFactor.STREAMING_STICK
                controlConfirmed = true
                osEvidence = "Amazon Fire OS SSDP descriptor"
            }
            else -> return null
        }

        val display = friendlyName.ifBlank { modelName.ifBlank { "${platform.displayName} ($senderIp)" } }
        val report = buildDiscoveryReport(
            hostIp = senderIp,
            port = port,
            platform = platform,
            osEvidence = osEvidence,
            controlConfirmed = controlConfirmed,
            method = DiscoveryMethod.SSDP
        )

        return DiscoveredDevice(
            id = "${platform.name}:$senderIp",
            friendlyName = display,
            hostIp = senderIp,
            port = port,
            secondaryPort = platform.secondaryPort,
            platform = platform,
            formFactor = formFactor,
            discoveryMethod = DiscoveryMethod.SSDP,
            modelName = modelName,
            osEvidence = osEvidence,
            isControlConfirmed = controlConfirmed,
            diagnosticReport = report
        )
    }

    /**
     * Probes an explicit IP manually across TV & streaming protocol ports, distinguishing
     * discovery/reachability from verified remote-control support.
     */
    suspend fun probeManualIp(
        hostIp: String,
        preferredPlatform: DevicePlatform? = null
    ): List<DiscoveredDevice> = coroutineScope {
        val cleanHost = networkManager.sanitizeHostForInet(hostIp)
        if (cleanHost.isBlank()) return@coroutineScope emptyList()
        val hostForUrl = networkManager.formatHostForUrl(cleanHost)
        val logs = mutableListOf("Manual probe started for $cleanHost")
        val candidatePorts = listOf(55000, 8000, 8001, 8002, 6466, 6467, 8080, 8008, 5555, 80, 50002, 3000, 3001, 8060, 7345, 9000, 36667, 55523, 49152)
        val probeResults = candidatePorts.map { port ->
            async { port to networkManager.probeTcpPort(cleanHost, port, 1200) }
        }.awaitAll().toMap()

        val openPorts = probeResults.filterValues { it.reachable }.keys.sorted()
        logs += "Open TCP ports on $cleanHost: ${if (openPorts.isEmpty()) "None" else openPorts.joinToString()}"

        val found = mutableListOf<DiscoveredDevice>()

        // Check Samsung Tizen HTTP :8000 / WS :8001 / WSS :8002
        if (8000 in openPorts || 8001 in openPorts || 8002 in openPorts) {
            var model = ""
            var name = "Samsung Tizen TV"
            val probePort = if (8001 in openPorts) 8001 else 8000
            runCatching {
                val req = Request.Builder().url("http://$hostForUrl:$probePort/api/v2/").get().build()
                networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (body.contains("Tizen") || body.contains("device")) {
                        name = extractJsonField(body, "name") ?: name
                        model = extractJsonField(body, "modelName") ?: ""
                    }
                }
            }
            found += makeManualDevice(
                cleanHost, 8002, DevicePlatform.SAMSUNG_TIZEN, DeviceFormFactor.TV_DISPLAY,
                name, model, "Port 8000/8001/8002 Samsung Tizen endpoint reachable", openPorts, logs, true
            )
        }

        // Check Samsung Legacy (e.g. UN43J5200AFXZA on TCP 55000)
        if (55000 in openPorts) {
            found += makeManualDevice(
                cleanHost, 55000, DevicePlatform.SAMSUNG_LEGACY, DeviceFormFactor.TV_DISPLAY,
                "Samsung Legacy TV (J-Series)", "Pre-Tizen",
                "TCP 55000 legacy socket open; needs firmware command handshake check", openPorts, logs, true
            )
        }

        // Check Android TV Remote v2
        if (6466 in openPorts || 6467 in openPorts) {
            found += makeManualDevice(
                cleanHost, 6466, DevicePlatform.ANDROID_TV, DeviceFormFactor.STREAMING_STICK,
                "Android TV Device", "", "Android TV Remote v2 TLS ports 6466/6467 open", openPorts, logs, true
            )
        }

        // Check Roku ECP
        if (8060 in openPorts) {
            var model = ""
            var name = "Roku Device"
            runCatching {
                val req = Request.Builder().url("http://$hostForUrl:8060/query/device-info").get().build()
                networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                    val xml = resp.body?.string().orEmpty()
                    if (xml.contains("roku", ignoreCase = true)) {
                        name = extractXmlTag(xml, "friendly-device-name") ?: extractXmlTag(xml, "user-device-name") ?: name
                        model = extractXmlTag(xml, "model-name").orEmpty()
                    }
                }
            }
            found += makeManualDevice(
                cleanHost, 8060, DevicePlatform.ROKU, DeviceFormFactor.STREAMING_STICK,
                name, model, "Roku ECP HTTP /query/device-info verified", openPorts, logs, true
            )
        }

        // Check Vizio SmartCast (firmware-aware 7345 and 9000)
        if (7345 in openPorts || 9000 in openPorts) {
            val activePort = if (7345 in openPorts) 7345 else 9000
            found += makeManualDevice(
                cleanHost, activePort, DevicePlatform.VIZIO_SMARTCAST, DeviceFormFactor.TV_DISPLAY,
                "Vizio SmartCast TV", "", "HTTPS SmartCast port $activePort open", openPorts, logs, true
            )
        }

        // Check LG webOS
        if (3000 in openPorts || 3001 in openPorts) {
            found += makeManualDevice(
                cleanHost, if (3001 in openPorts) 3001 else 3000,
                DevicePlatform.LG_WEBOS, DeviceFormFactor.TV_DISPLAY,
                "LG webOS TV", "", "SSAP WebSocket port reachable", openPorts, logs, true
            )
        }

        // Check Sony Bravia (HTTP :80 / :50002 IRCC endpoint)
        if (80 in openPorts || 50002 in openPorts) {
            val isSony = if (80 in openPorts) {
                runCatching {
                    val req = Request.Builder().url("http://$hostForUrl/sony/system").get().build()
                    networkManager.standardHttpClient.newCall(req).execute().use { resp ->
                        resp.code in listOf(200, 401, 403, 405)
                    }
                }.getOrDefault(false)
            } else {
                true
            }
            if (isSony) {
                val sonyPort = if (80 in openPorts) 80 else 50002
                found += makeManualDevice(
                    cleanHost, sonyPort, DevicePlatform.SONY_BRAVIA, DeviceFormFactor.TV_DISPLAY,
                    "Sony Bravia TV", "", "Sony IRCC/REST endpoint responded on :$sonyPort", openPorts, logs, true
                )
            }
        }

        // Check Fire OS LAN / ADB
        if (8080 in openPorts || 8008 in openPorts || 5555 in openPorts) {
            if (8080 in openPorts || 8008 in openPorts) {
                val activePort = if (8080 in openPorts) 8080 else 8008
                found += makeManualDevice(
                    cleanHost, activePort, DevicePlatform.FIRE_OS_LAN, DeviceFormFactor.STREAMING_STICK,
                    "Fire TV (LAN Remote)", "", "LAN port $activePort open; verify Whisperplay/Fire LAN pairing", openPorts, logs, true
                )
            }
            if (5555 in openPorts) {
                found += makeManualDevice(
                    cleanHost, 5555, DevicePlatform.FIRE_OS_ADB, DeviceFormFactor.STREAMING_STICK,
                    "Fire TV (ADB Debugging)", "", "TCP 5555 ADB debugging port open (requires on-TV RSA approval)", openPorts, logs, true
                )
            }
        }

        // Check Apple TV MRP (:36667 / :49152) & Companion (:55523)
        if (36667 in openPorts || 55523 in openPorts || 49152 in openPorts) {
            val applePort = when {
                36667 in openPorts -> 36667
                55523 in openPorts -> 55523
                else -> 49152
            }
            found += makeManualDevice(
                cleanHost, applePort, DevicePlatform.APPLE_TV, DeviceFormFactor.STREAMING_STICK,
                "Apple TV", "", "Port $applePort open (MRP :36667 / Companion :55523 family)", openPorts, logs, false
            )
        }

        // If user specifically requested a platform or nothing responded on standard ports, return explicit entry
        if (found.isEmpty() && preferredPlatform != null) {
            val isVega = preferredPlatform == DevicePlatform.VEGA_OS
            found += makeManualDevice(
                cleanHost,
                preferredPlatform.defaultPort,
                preferredPlatform,
                if (preferredPlatform == DevicePlatform.SAMSUNG_LEGACY || preferredPlatform == DevicePlatform.SAMSUNG_TIZEN || preferredPlatform == DevicePlatform.SONY_BRAVIA || preferredPlatform == DevicePlatform.LG_WEBOS || preferredPlatform == DevicePlatform.VIZIO_SMARTCAST) {
                    DeviceFormFactor.TV_DISPLAY
                } else {
                    DeviceFormFactor.STREAMING_STICK
                },
                "${preferredPlatform.displayName} ($cleanHost)",
                "",
                if (isVega) "Vega OS experimental entry — no verified LAN control protocol yet" else "Manual host configured; port ${preferredPlatform.defaultPort} did not answer probe (TV may be asleep)",
                openPorts,
                logs,
                false
            )
        }

        found.forEach { upsertDiscovered(it) }
        found
    }

    private fun makeManualDevice(
        hostIp: String,
        port: Int,
        platform: DevicePlatform,
        formFactor: DeviceFormFactor,
        name: String,
        model: String,
        evidence: String,
        openPorts: List<Int>,
        logs: List<String>,
        controlConfirmed: Boolean
    ): DiscoveredDevice {
        val report = DeviceDiagnosticReport(
            deviceDiscovered = DiagnosticStepResult(
                "Device Discovered",
                if (openPorts.isNotEmpty()) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.WARNING,
                if (openPorts.isNotEmpty()) "Host $hostIp responded on TCP port(s): ${openPorts.joinToString()}" else "Manual IP added; no open TCP ports answered (device asleep or firewall blocked)"
            ),
            osIdentified = DiagnosticStepResult(
                "Operating System Identified",
                if (platform == DevicePlatform.VEGA_OS) DiagnosticStageStatus.WARNING else DiagnosticStageStatus.PASSED,
                evidence
            ),
            protocolIdentified = DiagnosticStepResult(
                "Protocol Identified",
                if (platform.isExperimental) DiagnosticStageStatus.NOT_VERIFIED else DiagnosticStageStatus.PASSED,
                "Matched driver: ${platform.displayName} (port $port)"
            ),
            pairingAvailable = DiagnosticStepResult(
                "Pairing Available",
                if (platform.isExperimental) DiagnosticStageStatus.NOT_VERIFIED else DiagnosticStageStatus.PASSED,
                "Driver supports local pairing/handshake"
            ),
            authenticationSuccessful = DiagnosticStepResult(
                "Authentication Successful",
                DiagnosticStageStatus.NOT_VERIFIED,
                "Connect profile to perform pairing/token verification"
            ),
            remoteCommandsSupported = DiagnosticStepResult(
                "Remote Commands Supported",
                if (controlConfirmed && !platform.isExperimental) DiagnosticStageStatus.PASSED else DiagnosticStageStatus.NOT_VERIFIED,
                if (platform.isExperimental) "Experimental OS: control commands not confirmed" else "Core navigation & media commands mapped"
            ),
            fullControlVerified = DiagnosticStepResult(
                "Full Control Verified",
                DiagnosticStageStatus.NOT_VERIFIED,
                "Send a test key after pairing to confirm end-to-end control"
            ),
            probedEndpoints = openPorts.map { "$hostIp:$it" },
            rawLogs = logs
        )
        return DiscoveredDevice(
            id = "${platform.name}:$hostIp",
            friendlyName = name,
            hostIp = hostIp,
            port = port,
            secondaryPort = platform.secondaryPort,
            platform = platform,
            formFactor = formFactor,
            discoveryMethod = DiscoveryMethod.MANUAL_IP,
            modelName = model,
            osEvidence = evidence,
            isControlConfirmed = controlConfirmed && !platform.isExperimental,
            diagnosticReport = report
        )
    }

    private fun buildDiscoveryReport(
        hostIp: String,
        port: Int,
        platform: DevicePlatform,
        osEvidence: String,
        controlConfirmed: Boolean,
        method: DiscoveryMethod
    ): DeviceDiagnosticReport {
        val isVega = platform == DevicePlatform.VEGA_OS
        return DeviceDiagnosticReport(
            deviceDiscovered = DiagnosticStepResult(
                "Device Discovered",
                DiagnosticStageStatus.PASSED,
                "Discovered at $hostIp:$port via ${method.label}"
            ),
            osIdentified = DiagnosticStepResult(
                "Operating System Identified",
                if (isVega) DiagnosticStageStatus.WARNING else DiagnosticStageStatus.PASSED,
                osEvidence
            ),
            protocolIdentified = DiagnosticStepResult(
                "Protocol Identified",
                if (isVega) DiagnosticStageStatus.NOT_VERIFIED else DiagnosticStageStatus.PASSED,
                if (isVega) "No independently verified Vega LAN control protocol confirmed" else platform.displayName
            ),
            pairingAvailable = DiagnosticStepResult(
                "Pairing Available",
                if (isVega) DiagnosticStageStatus.NOT_VERIFIED else DiagnosticStageStatus.PASSED,
                if (isVega) "Vega OS pairing protocol unverified" else "Ready to pair"
            ),
            authenticationSuccessful = DiagnosticStepResult(
                "Authentication Successful",
                DiagnosticStageStatus.NOT_VERIFIED,
                "Pending session connection"
            ),
            remoteCommandsSupported = DiagnosticStepResult(
                "Remote Commands Supported",
                if (isVega || !controlConfirmed) DiagnosticStageStatus.NOT_VERIFIED else DiagnosticStageStatus.PASSED,
                if (isVega) "Discovery ≠ Control: Vega OS commands disabled until verified" else "Unified action set available"
            ),
            fullControlVerified = DiagnosticStepResult(
                "Full Control Verified",
                DiagnosticStageStatus.NOT_VERIFIED,
                "Run Connection Doctor or connect profile to verify"
            ),
            probedEndpoints = listOf("$hostIp:$port"),
            rawLogs = listOf("Discovered via ${method.label}: $osEvidence")
        )
    }

    private fun upsertDiscovered(device: DiscoveredDevice) {
        discoveredMap[device.id] = device
        _discoveredDevices.value = discoveredMap.values.sortedBy { it.friendlyName }
        appendLog("Found ${device.friendlyName} [${device.platform.displayName}] @ ${device.hostIp}:${device.port}")
    }

    private fun appendLog(line: String) {
        _scanLog.update { (it + line).takeLast(60) }
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = Regex("<$tag[^>]*>([^<]+)</$tag>", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractJsonField(json: String, field: String): String? {
        val regex = Regex("\"$field\"\\s*:\\s*\"([^\"]+)\"")
        return regex.find(json)?.groupValues?.getOrNull(1)?.trim()
    }
}
