package com.example.network

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.NetworkHealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

data class TcpProbeResult(
    val reachable: Boolean,
    val latencyMs: Long,
    val error: String? = null
)

data class TlsProbeResult(
    val success: Boolean,
    val sha256Fingerprint: String? = null,
    val subjectDn: String? = null,
    val error: String? = null
)

/**
 * Manages version-aware LAN permissions (including Android 17 / API 37 ACCESS_LOCAL_NETWORK),
 * Wi-Fi network state, IPv4/IPv6 addresses, MulticastLock lifecycle, Wake-on-LAN, and
 * device-scoped TOFU TLS pinning.
 */
class LocalNetworkManager(private val context: Context) {

    companion object {
        const val PERMISSION_ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        const val API_LEVEL_ANDROID_17 = 37

        fun sanitizeHostForInet(rawHost: String): String =
            rawHost.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .trim()
                .removeSurrounding("[", "]")
                .substringBefore('%')
                .trim()

        fun formatHostForUrl(rawHost: String): String {
            val clean = sanitizeHostForInet(rawHost)
            return if (clean.contains(':') && !clean.contains('.')) "[$clean]" else clean
        }
    }

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val irManager =
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    private var multicastLock: WifiManager.MulticastLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val _networkState = MutableStateFlow(buildInitialHealthState())
    val networkState: StateFlow<NetworkHealthState> = _networkState.asStateFlow()

    val standardHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(4500, TimeUnit.MILLISECONDS)
            .writeTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
    }

    private fun buildInitialHealthState(): NetworkHealthState {
        val targetSdk = context.applicationInfo.targetSdkVersion
        val apiLevel = Build.VERSION.SDK_INT
        val needsLocalNetPerm = apiLevel >= API_LEVEL_ANDROID_17 && targetSdk >= API_LEVEL_ANDROID_17
        val granted = if (needsLocalNetPerm) {
            ContextCompat.checkSelfPermission(context, PERMISSION_ACCESS_LOCAL_NETWORK) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return NetworkHealthState(
            androidApiLevel = apiLevel,
            targetSdkVersion = targetSdk,
            requiresLocalNetworkPermission = needsLocalNetPerm,
            isLocalNetworkPermissionGranted = granted,
            hasIrHardware = runCatching { irManager?.hasIrEmitter() == true }.getOrDefault(false)
        )
    }

    fun startMonitoring() {
        refreshPermissionsAndLink()
        if (networkCallback != null) return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshPermissionsAndLink()
            }

            override fun onLost(network: Network) {
                refreshPermissionsAndLink()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                updateAddressesFromLink(linkProperties)
            }
        }
        networkCallback = cb
        runCatching { connectivityManager?.registerNetworkCallback(request, cb) }
    }

    fun stopMonitoring() {
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        releaseMulticastLock()
    }

    fun updatePermissionResult(granted: Boolean, showRationale: Boolean) {
        _networkState.update {
            it.copy(
                isLocalNetworkPermissionGranted = granted,
                shouldShowPermissionRationale = showRationale
            )
        }
    }

    fun refreshPermissionsAndLink() {
        val apiLevel = Build.VERSION.SDK_INT
        val targetSdk = context.applicationInfo.targetSdkVersion
        val needsLocalNetPerm = apiLevel >= API_LEVEL_ANDROID_17 && targetSdk >= API_LEVEL_ANDROID_17
        val granted = if (needsLocalNetPerm) {
            ContextCompat.checkSelfPermission(context, PERMISSION_ACCESS_LOCAL_NETWORK) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val activeNetwork = connectivityManager?.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        val isWifiOrEth = caps != null && (
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            )
        val linkProps = activeNetwork?.let { connectivityManager.getLinkProperties(it) }
        val (v4, v6) = extractAddresses(linkProps)
        val transportLabel = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet LAN"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi Connected"
            else -> "No LAN Connection"
        }

        _networkState.update {
            it.copy(
                isWifiConnected = isWifiOrEth,
                networkName = transportLabel,
                localIpv4 = v4 ?: it.localIpv4,
                localIpv6 = v6,
                androidApiLevel = apiLevel,
                targetSdkVersion = targetSdk,
                requiresLocalNetworkPermission = needsLocalNetPerm,
                isLocalNetworkPermissionGranted = granted
            )
        }
    }

    private fun updateAddressesFromLink(linkProperties: LinkProperties) {
        val (v4, v6) = extractAddresses(linkProperties)
        _networkState.update {
            it.copy(
                isWifiConnected = true,
                networkName = "Wi-Fi Connected",
                localIpv4 = v4,
                localIpv6 = v6
            )
        }
    }

    private fun extractAddresses(linkProperties: LinkProperties?): Pair<String?, String?> {
        if (linkProperties == null) return null to null
        var ipv4: String? = null
        var ipv6: String? = null
        for (addr in linkProperties.linkAddresses) {
            val host = addr.address
            if (host is Inet4Address && !host.isLoopbackAddress && ipv4 == null) {
                ipv4 = host.hostAddress
            } else if (host is Inet6Address && !host.isLoopbackAddress && ipv6 == null) {
                ipv6 = host.hostAddress?.substringBefore('%')
            }
        }
        return ipv4 to ipv6
    }

    fun acquireMulticastLock() {
        try {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("BeamRemoteMulticastLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
            _networkState.update { it.copy(isMulticastLockHeld = multicastLock?.isHeld == true) }
        } catch (_: Throwable) {
            _networkState.update { it.copy(isMulticastLockHeld = false) }
        }
    }

    fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Throwable) {
        } finally {
            _networkState.update { it.copy(isMulticastLockHeld = false) }
        }
    }

    fun sanitizeHostForInet(rawHost: String): String =
        Companion.sanitizeHostForInet(rawHost)

    fun formatHostForUrl(rawHost: String): String =
        Companion.formatHostForUrl(rawHost)

    suspend fun probeTcpPort(host: String, port: Int, timeoutMs: Int = 1400): TcpProbeResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            var socket: Socket? = null
            try {
                val cleanHost = sanitizeHostForInet(host)
                require(cleanHost.isNotBlank()) { "Host address is empty" }
                socket = Socket()
                socket.connect(InetSocketAddress(InetAddress.getByName(cleanHost), port), timeoutMs)
                val elapsed = System.currentTimeMillis() - start
                TcpProbeResult(reachable = true, latencyMs = elapsed)
            } catch (t: Throwable) {
                TcpProbeResult(
                    reachable = false,
                    latencyMs = System.currentTimeMillis() - start,
                    error = t.message ?: t.javaClass.simpleName
                )
            } finally {
                runCatching { socket?.close() }
            }
        }

    /**
     * Builds a device-scoped OkHttpClient using TOFU SHA-256 fingerprint pinning.
     * Never globally disables certificate verification across arbitrary hosts.
     */
    fun buildDeviceScopedHttpsClient(
        expectedHostIp: String,
        pinnedSha256: String?,
        onObservedFingerprint: ((String) -> Unit)? = null
    ): OkHttpClient {
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("No peer certificate presented by $expectedHostIp")
                val observed = sha256Fingerprint(leaf)
                onObservedFingerprint?.invoke(observed)
                if (!pinnedSha256.isNullOrBlank() &&
                    !pinnedSha256.equals(observed, ignoreCase = true)
                ) {
                    throw CertificateException(
                        "TLS fingerprint mismatch for $expectedHostIp: expected $pinnedSha256, got $observed"
                    )
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf(trustManager), java.security.SecureRandom())
        val socketFactory: SSLSocketFactory = sslContext.socketFactory

        val cleanExpected = sanitizeHostForInet(expectedHostIp)
        val deviceScopedVerifier = HostnameVerifier { hostname, _ ->
            val cleanHostname = hostname.removeSurrounding("[", "]")
            cleanHostname.equals(cleanExpected, ignoreCase = true)
        }

        return standardHttpClient.newBuilder()
            .sslSocketFactory(socketFactory, trustManager)
            .hostnameVerifier(deviceScopedVerifier)
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(5000, TimeUnit.MILLISECONDS)
            .writeTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun probeTlsCertificate(
        hostIp: String,
        port: Int,
        expectedFingerprint: String?
    ): TlsProbeResult = withContext(Dispatchers.IO) {
        var observedFp: String? = null
        var subject: String? = null
        try {
            val cleanHost = sanitizeHostForInet(hostIp)
            require(cleanHost.isNotBlank()) { "Host address is empty" }
            val tm = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    val leaf = chain?.firstOrNull()
                        ?: throw CertificateException("Empty TLS certificate chain")
                    observedFp = sha256Fingerprint(leaf)
                    subject = leaf.subjectX500Principal?.name
                    if (!expectedFingerprint.isNullOrBlank() &&
                        !expectedFingerprint.equals(observedFp, ignoreCase = true)
                    ) {
                        throw CertificateException("Pinned fingerprint mismatch")
                    }
                }
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf(tm), null)
            ctx.socketFactory.createSocket().use { sock ->
                sock.connect(InetSocketAddress(InetAddress.getByName(cleanHost), port), 2200)
                val sslSock = sock as javax.net.ssl.SSLSocket
                sslSock.soTimeout = 2200
                sslSock.startHandshake()
            }
            TlsProbeResult(
                success = true,
                sha256Fingerprint = observedFp,
                subjectDn = subject
            )
        } catch (t: Throwable) {
            TlsProbeResult(
                success = false,
                sha256Fingerprint = observedFp,
                subjectDn = subject,
                error = t.message ?: t.javaClass.simpleName
            )
        }
    }

    suspend fun sendWakeOnLan(macAddress: String, targetHostIp: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleaned = macAddress.replace(":", "").replace("-", "").trim()
                require(cleaned.length == 12) { "Invalid MAC address: $macAddress" }
                val macBytes = ByteArray(6) { i ->
                    cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
                }
                val packetBytes = ByteArray(6 + 16 * macBytes.size)
                for (i in 0 until 6) packetBytes[i] = 0xFF.toByte()
                for (i in 0 until 16) {
                    System.arraycopy(macBytes, 0, packetBytes, 6 + i * 6, 6)
                }

                val broadcastIp = if (!targetHostIp.isNullOrBlank() && targetHostIp.contains(".")) {
                    val prefix = targetHostIp.substringBeforeLast(".")
                    InetAddress.getByName("$prefix.255")
                } else {
                    InetAddress.getByName("255.255.255.255")
                }

                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.send(DatagramPacket(packetBytes, packetBytes.size, broadcastIp, 9))
                    socket.send(DatagramPacket(packetBytes, packetBytes.size, broadcastIp, 7))
                }
            }
        }

    fun emitIrPattern(frequencyHz: Int, pattern: IntArray): Result<Unit> = runCatching {
        val ir = irManager ?: error("No IR hardware service")
        require(ir.hasIrEmitter()) { "This device does not have an IR blaster" }
        ir.transmit(frequencyHz, pattern)
    }

    private fun sha256Fingerprint(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
