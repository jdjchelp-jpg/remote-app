package com.example.universalremote.core.discovery

import android.content.Context
import android.net.wifi.WifiManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.universalremote.core.model.Device
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.resume

class MulticastLockManager(context:Context) { private val wifi=context.applicationContext.getSystemService(WifiManager::class.java); private var lock:WifiManager.MulticastLock?=null; fun acquire(){ if(lock==null) lock=wifi.createMulticastLock("universal-remote").apply{setReferenceCounted(true);acquire()} }; fun release(){lock?.release();lock=null} }
class PortProber { suspend fun isOpen(host:String,port:Int,timeoutMs:Int=700)=withContext(Dispatchers.IO){runCatching{Socket().use{it.connect(InetSocketAddress(host,port),timeoutMs)}}.isSuccess} }
interface DiscoverySource { suspend fun discover():List<Device> }
class DeviceRegistry { private val devices=linkedMapOf<String,Device>(); fun replace(found:List<Device>){found.forEach{devices[it.id]=it}}; fun all():List<Device> = devices.values.toList() }

class NsdDiscovery(context: Context, private val serviceTypes: List<String> = listOf("_androidtvremote2._tcp.", "_airplay._tcp.", "_companion-link._tcp.")) : DiscoverySource {
 private val nsd=context.applicationContext.getSystemService(NsdManager::class.java)
 override suspend fun discover(): List<Device> = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
  val found=mutableListOf<Device>(); var remaining=serviceTypes.size
  if(remaining==0){cont.resume(emptyList()){};return@suspendCancellableCoroutine}
  serviceTypes.forEach { type ->
   val listener=object:NsdManager.DiscoveryListener {
    override fun onDiscoveryStarted(s:String){}
    override fun onServiceFound(info:NsdServiceInfo){ nsd.resolveService(info,object:NsdManager.ResolveListener{override fun onResolveFailed(i:NsdServiceInfo,e:Int){};override fun onServiceResolved(r:NsdServiceInfo){val host=r.host?.hostAddress;if(host!=null) synchronized(found){found+=Device("nsd:$host:${r.port}",r.serviceName,DeviceCategory.TV,ProtocolId.ANDROID_TV,host,r.port)} }}) }
    override fun onServiceLost(i:NsdServiceInfo){}
    override fun onDiscoveryStopped(s:String){if(--remaining==0&&!cont.isCompleted)cont.resume(found){} }
    override fun onStartDiscoveryFailed(s:String,e:Int){onDiscoveryStopped(s)}
    override fun onStopDiscoveryFailed(s:String,e:Int){onDiscoveryStopped(s)}
   }; nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener)
  }
  cont.invokeOnCancellation { }
 }
}

class SsdpDiscovery(private val timeoutMs:Int=900): DiscoverySource {
 override suspend fun discover():List<Device> = withContext(Dispatchers.IO) {
  val result=mutableListOf<Device>(); val socket=java.net.DatagramSocket().apply{soTimeout=timeoutMs}; val payload="M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: ssdp:all\r\n\r\n".toByteArray(); socket.send(java.net.DatagramPacket(payload,payload.size,java.net.InetAddress.getByName("239.255.255.250"),1900));
  try { while(true){ val buf=ByteArray(4096); val p=java.net.DatagramPacket(buf,buf.size); socket.receive(p); val text=String(p.data,0,p.length); val location=text.lineSequence().firstOrNull{it.startsWith("location:",true)}?.substringAfter(":")?.trim(); val host=p.address.hostAddress; if(host!=null&&!result.any{it.host==host})result+=Device("ssdp:$host", "SSDP device", DeviceCategory.TV, ProtocolId.ROKU,host,8060) } } catch(_:java.net.SocketTimeoutException){} finally{socket.close()}; result
 }
}

class NetworkDiscovery(private val sources:List<DiscoverySource>) { suspend fun scan():List<Device> = sources.flatMap { runCatching { it.discover() }.getOrDefault(emptyList()) }.distinctBy { it.id } }

class ManualIpDiscovery(private val host:String, private val protocol:ProtocolId, private val name:String="Manual device"):DiscoverySource {
 override suspend fun discover():List<Device> { require(host.isNotBlank());return listOf(Device("manual:$host",name,if(protocol==ProtocolId.MIDEA_LAN)DeviceCategory.AIR_CONDITIONER else DeviceCategory.TV,protocol,host,null)) }
}
