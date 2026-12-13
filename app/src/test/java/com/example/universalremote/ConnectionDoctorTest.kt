package com.example.universalremote

import com.example.universalremote.core.diagnostics.ConnectionDoctor
import com.example.universalremote.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionDoctorTest {
 @Test fun reportsEveryDiagnosticStageWithoutSendingCommands()=runBlocking { val result=ConnectionDoctor().probe(Device("test","Test",DeviceCategory.TV,ProtocolId.ROKU,"127.0.0.1",9));assertEquals(DiagnosticStage.entries.toSet(),result.map{it.stage}.toSet());assertTrue(result.any{it.stage==DiagnosticStage.COMMAND_SEND&&!it.success}) }
}
