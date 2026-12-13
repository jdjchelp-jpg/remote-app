package com.example.universalremote.drivers.sony

import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import java.net.HttpURLConnection
import java.net.URL

/** Separates the IRCC SOAP endpoint from REST JSON-RPC; credential injection is intentionally explicit. */
class SonyBraviaDriver(private val authPsk:String?=null):ProtocolDriver {
 override val protocol=ProtocolId.SONY_IRCC
 override suspend fun connect(device:Device):Result<Unit> = if(authPsk.isNullOrBlank()) Result.failure(IllegalStateException("Sony X-Auth-PSK is required")) else runCatching { request(device,"""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1"><IRCCCode>AAAAAQAAAAEAAAAVAw==</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>""") }
 override suspend fun send(device:Device,command:RemoteCommand)=runCatching { val code=when(command){RemoteCommand.PowerToggle->"AAAAAQAAAAEAAAAVAw==";is RemoteCommand.Navigation->mapOf("up" to "AAAAAQAAAAEAAAB0Aw==","down" to "AAAAAQAAAAEAAAB1Aw==","left" to "AAAAAQAAAAEAAAA0Aw==","right" to "AAAAAQAAAAEAAAAzAw==","ok" to "AAAAAQAAAAEAAABlAw==")[command.key.lowercase()] ?: error("Unsupported Sony navigation key");is RemoteCommand.Volume->if(command.delta>0)"AAAAAQAAAAEAAAASAw==" else "AAAAAQAAAAEAAAATAw==";is RemoteCommand.Text->error("Sony IRCC text input is not supported")}; request(device,"""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1"><IRCCCode>$code</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>""") }
 private fun request(device:Device,body:String){ val c=URL("http://${device.host}:80/sony/IRCC").openConnection() as HttpURLConnection; c.requestMethod="POST"; c.doOutput=true;c.connectTimeout=1200;c.readTimeout=1200;c.setRequestProperty("Content-Type","text/xml; charset=utf-8");c.setRequestProperty("SOAPACTION","\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"");c.setRequestProperty("X-Auth-PSK",authPsk ?: error("Sony X-Auth-PSK is required"));c.outputStream.use{it.write(body.toByteArray())};if(c.responseCode !in 200..299)error("Sony IRCC returned ${c.responseCode}");c.disconnect() }
 override fun capabilities(device:Device)=DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,inputSwitching=true,mediaControls=true)
}
