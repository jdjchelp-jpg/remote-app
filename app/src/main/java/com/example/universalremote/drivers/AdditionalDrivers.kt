package com.example.universalremote.drivers

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import com.example.universalremote.core.security.PinnedTls
import java.io.InputStream
import java.io.OutputStream

abstract class BoundaryDriver(override val protocol:ProtocolId):ProtocolDriver {
 override suspend fun connect(device:Device):Result<Unit> = Result.failure(UnsupportedOperationException("${protocol.name} pairing/transport is not configured"))
 override suspend fun send(device:Device,command:RemoteCommand):Result<Unit> = Result.failure(UnsupportedOperationException("${protocol.name} command transport is not configured"))
}
class LgWebOsDriver:BoundaryDriver(ProtocolId.LG_WEBOS){override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,textInput=true,keyboard=true,pointer=true,mediaControls=true,appLaunching=true)}
class AndroidTvRemoteDriver(private val certificateSha256:String?=null):BoundaryDriver(ProtocolId.ANDROID_TV){
 override suspend fun connect(device:Device):Result<Unit> = runCatching{val factory=certificateSha256?.let{PinnedTls.socketFactory(it)} ?: error("Android TV certificate pin is required");factory.createSocket().use{socket->socket.connect(java.net.InetSocketAddress(device.host,6467),1200);(socket as javax.net.ssl.SSLSocket).startHandshake()};factory.createSocket().use{socket->socket.connect(java.net.InetSocketAddress(device.host,6466),1200);(socket as javax.net.ssl.SSLSocket).startHandshake()}}
 override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,textInput=true,keyboard=true,mediaControls=true,appLaunching=true)
}

object AndroidTvFrame {
 fun write(out:OutputStream,message:ByteArray){require(message.size<1 shl 28);var n=message.size;while(n>=0x80){out.write((n and 0x7f) or 0x80);n=n ushr 7};out.write(n);out.write(message);out.flush()}
 fun read(input:InputStream):ByteArray {var shift=0;var length=0;while(true){val b=input.read();if(b<0)error("EOF while reading Android TV frame");length=length or ((b and 0x7f) shl shift);if((b and 0x80)==0)break;shift+=7;if(shift>28)error("Invalid Android TV frame length")};val result=ByteArray(length);var offset=0;while(offset<length){val count=input.read(result,offset,length-offset);if(count<0)error("Truncated Android TV frame");offset+=count};return result}
}
class AppleTvDriver:BoundaryDriver(ProtocolId.APPLE_TV){override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mediaControls=true)}
class FireTvDriver:BoundaryDriver(ProtocolId.FIRE_TV){override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,textInput=true,keyboard=true,mediaControls=true,appLaunching=true)}
class VizioSmartCastDriver:BoundaryDriver(ProtocolId.VIZIO){override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,inputSwitching=true,mediaControls=true,appLaunching=true)}
class InfraredDriver:BoundaryDriver(ProtocolId.INFRARED){override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,channel=true,inputSwitching=true,mediaControls=true)}
