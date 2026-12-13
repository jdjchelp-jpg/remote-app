package com.example.universalremote.drivers.samsung

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import java.net.InetSocketAddress
import java.net.Socket

class SamsungLegacyDriver:ProtocolDriver {
 override val protocol=ProtocolId.SAMSUNG_LEGACY
 override suspend fun connect(device:Device)=runCatching{Socket().use{it.connect(InetSocketAddress(device.host,55000),1200)}}
 override suspend fun send(device:Device,command:RemoteCommand):Result<Unit> = Result.failure(UnsupportedOperationException("Samsung legacy requires the authenticated channel handshake before commands"))
 override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,channel=true,inputSwitching=true,mediaControls=true)
}
