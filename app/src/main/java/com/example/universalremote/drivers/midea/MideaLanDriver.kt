package com.example.universalremote.drivers.midea

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import java.net.InetSocketAddress
import java.net.Socket
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class MideaFrame(val version:Int,val payload:ByteArray)
object MideaFraming {
 fun encode(version:Int,payload:ByteArray):ByteArray { require(version in 1..255); require(payload.size<=65535); return ByteBuffer.allocate(8+payload.size).order(ByteOrder.BIG_ENDIAN).apply{putInt(0x5A5A5A5A);put(version.toByte());put(0);putShort(payload.size.toShort());put(payload)}.array() }
 fun decode(bytes:ByteArray):MideaFrame? { if(bytes.size<8)return null;val b=ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);if(b.int!=0x5A5A5A5A)return null;val version=b.get().toInt() and 255;b.get();val length=b.short.toInt() and 65535;if(length>bytes.size-8)return null;return MideaFrame(version,bytes.copyOfRange(8,8+length)) }
}
class MideaUdpDiscovery(private val timeoutMs:Int=900) {
 suspend fun discover():List<Device> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
  val result=mutableListOf<Device>();val socket=DatagramSocket().apply{broadcast=true;soTimeout=timeoutMs};val request=byteArrayOf(0x5A,0x5A,0x01,0x00);val packet=DatagramPacket(request,request.size,InetAddress.getByName("255.255.255.255"),6445);socket.send(packet)
  try{while(true){val data=ByteArray(1024);val response=DatagramPacket(data,data.size);socket.receive(response);val host=response.address.hostAddress;if(host!=null&&!result.any{it.host==host})result+=Device("midea:$host","Midea/Windy AC",DeviceCategory.AIR_CONDITIONER,ProtocolId.MIDEA_LAN,host,6444)}}catch(_:java.net.SocketTimeoutException){}finally{socket.close()};result
 }
}

class MideaLanDriver:ProtocolDriver {
 override val protocol=ProtocolId.MIDEA_LAN
 override suspend fun connect(device:Device)=runCatching { Socket().use{it.connect(InetSocketAddress(device.host,6444),1200);it.soTimeout=1200} }
 override suspend fun send(device:Device,command:RemoteCommand):Result<Unit> = Result.failure(UnsupportedOperationException("Midea binary framing requires device version negotiation"))
 override fun capabilities(device:Device)=DeviceCapabilities(power=true)
}
