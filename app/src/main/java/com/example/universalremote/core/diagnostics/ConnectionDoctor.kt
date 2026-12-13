package com.example.universalremote.core.diagnostics

import com.example.universalremote.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

class ConnectionDoctor {
 suspend fun probe(device: Device, ports: List<Int> = listOfNotNull(device.port,80,8001,8002,3000,3001,6466,6467,6444,6445)): List<DiagnosticResult> = withContext(Dispatchers.IO) {
  buildList { add(DiagnosticResult(DiagnosticStage.DISCOVERY,true,"Device address available: ${device.host}")); ports.distinct().forEach { port ->
    val ok=runCatching { Socket().use { it.connect(InetSocketAddress(device.host,port),700) } }.isSuccess
    add(DiagnosticResult(DiagnosticStage.PORT_PROBE,ok,"Port $port ${if(ok) "open" else "closed"}",if(!ok) "Confirm the device is on the same Wi‑Fi network." else null))
  }; add(DiagnosticResult(DiagnosticStage.TCP_CONNECTION,false,"TCP command connection is not established by a diagnostic probe","Select a driver and run its authenticated connection check.")); add(DiagnosticResult(DiagnosticStage.TLS_HANDSHAKE,false,"TLS was not attempted during the read-only port scan","Provide a stored per-device certificate pin before attempting TLS.")); add(DiagnosticResult(DiagnosticStage.PAIRING_AUTH,false,"Pairing was not attempted","Accept the pairing prompt on the device when shown.")); add(DiagnosticResult(DiagnosticStage.COMMAND_SEND,false,"No command was sent","Diagnostics are read-only by design."))
 }
 }
}
