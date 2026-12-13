package com.example.universalremote.core.control

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*

class UnifiedControlApi(private val driverFor:(ProtocolId)->ProtocolDriver= { DriverCatalog.forProtocol(it) }) {
 suspend fun connect(device:Device):Result<Unit> = driverFor(device.protocol).connect(device)
 suspend fun send(device:Device,command:RemoteCommand):Result<Unit> {
  val caps=driverFor(device.protocol).capabilities(device)
  val allowed=when(command){RemoteCommand.PowerToggle->caps.power;is RemoteCommand.Navigation->caps.navigation;is RemoteCommand.Volume->caps.volume;is RemoteCommand.Text->caps.textInput}
  if(!allowed)return Result.failure(IllegalStateException("${command::class.simpleName} is unavailable for ${device.name}"))
  return driverFor(device.protocol).send(device,command)
 }
}
