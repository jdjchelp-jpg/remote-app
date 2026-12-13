package com.example.universalremote

import com.example.universalremote.core.control.UnifiedControlApi
import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedControlApiTest {
 @Test fun rejectsUnavailableCapability()=runBlocking { val driver=object:ProtocolDriver{override val protocol=ProtocolId.ROKU;override suspend fun connect(d:Device)=Result.success(Unit);override suspend fun send(d:Device,c:RemoteCommand)=error("must not be called");override fun capabilities(d:Device)=DeviceCapabilities()};val api=UnifiedControlApi{driver};val result=api.send(Device("1","test",DeviceCategory.TV,ProtocolId.ROKU,"127.0.0.1",8060),RemoteCommand.PowerToggle);assertFalse(result.isSuccess);assertTrue(result.exceptionOrNull() is IllegalStateException) }
}
