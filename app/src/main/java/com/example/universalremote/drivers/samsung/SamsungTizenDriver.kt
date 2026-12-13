package com.example.universalremote.drivers.samsung

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import java.net.HttpURLConnection
import java.net.URL

/** Read-only Tizen probe. Pairing and commands remain disabled until the user accepts the TV prompt. */
class SamsungTizenDriver : ProtocolDriver {
 override val protocol=ProtocolId.SAMSUNG_TIZEN
 override suspend fun connect(device:Device):Result<Unit> = runCatching { val c=URL("http://${device.host}:8001/api/v2/").openConnection() as HttpURLConnection; c.connectTimeout=1200; c.readTimeout=1200; c.requestMethod="GET"; if(c.responseCode !in 200..299) error("Tizen info returned ${c.responseCode}"); c.disconnect() }
 override suspend fun send(device:Device,command:RemoteCommand):Result<Unit> = Result.failure(UnsupportedOperationException("Tizen pairing is required before commands can be sent"))
 override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,channel=true,inputSwitching=true,textInput=true,mediaControls=true)
}
