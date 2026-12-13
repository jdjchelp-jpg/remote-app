package com.example.universalremote.core.protocol

import com.example.universalremote.core.model.*

sealed interface RemoteCommand { data object PowerToggle:RemoteCommand; data class Navigation(val key:String):RemoteCommand; data class Text(val value:String):RemoteCommand; data class Volume(val delta:Int):RemoteCommand }
interface ProtocolDriver { val protocol: ProtocolId; suspend fun connect(device:Device):Result<Unit>; suspend fun send(device:Device, command:RemoteCommand):Result<Unit>; fun capabilities(device:Device):DeviceCapabilities }
class UnsupportedDriver(override val protocol:ProtocolId):ProtocolDriver { override suspend fun connect(device:Device):Result<Unit> = Result.failure(UnsupportedOperationException("${protocol.name} driver is not enabled for ${device.host}")); override suspend fun send(device:Device,command:RemoteCommand):Result<Unit> = Result.failure(UnsupportedOperationException("No command transport configured")); override fun capabilities(device:Device)=DeviceCapabilities() }
