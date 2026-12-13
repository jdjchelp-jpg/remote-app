package com.example.universalremote.drivers.roku

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import java.net.HttpURLConnection
import java.net.URL

class RokuEcpDriver : ProtocolDriver {
 override val protocol=ProtocolId.ROKU
 override suspend fun connect(device:Device)=runCatching { val c=URL("http://${device.host}:8060/query/device-info").openConnection() as HttpURLConnection; c.connectTimeout=1200; if(c.responseCode !in 200..299) error("Roku ECP returned ${c.responseCode}"); c.disconnect() }
 override suspend fun send(device:Device,command:RemoteCommand)=runCatching {
  val key=when(command){RemoteCommand.PowerToggle->"Power";is RemoteCommand.Navigation->mapOf("up" to "Up","down" to "Down","left" to "Left","right" to "Right","ok" to "Select","back" to "Back","home" to "Home")[command.key.lowercase()] ?: error("Unsupported Roku navigation key");is RemoteCommand.Volume->if(command.delta>0)"VolumeUp" else "VolumeDown";is RemoteCommand.Text->error("Roku ECP text input is not supported by this driver")}
  val c=URL("http://${device.host}:8060/keypress/$key").openConnection() as HttpURLConnection; c.requestMethod="POST"; c.connectTimeout=1200; c.readTimeout=1200; if(c.responseCode !in 200..299) error("Roku ECP returned ${c.responseCode}"); c.disconnect()
 }
 override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,channel=true,inputSwitching=true,mediaControls=true)
}
