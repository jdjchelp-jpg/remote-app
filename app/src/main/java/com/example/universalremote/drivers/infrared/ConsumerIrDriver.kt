package com.example.universalremote.drivers.infrared

import android.content.Context
import android.hardware.ConsumerIrManager
import com.example.universalremote.core.model.*
import com.example.universalremote.core.protocol.*

class ConsumerIrDriver(context:Context):ProtocolDriver {
 private val ir=context.applicationContext.getSystemService(ConsumerIrManager::class.java)
 override val protocol=ProtocolId.INFRARED
 fun hasIrEmitter():Boolean=ir?.hasIrEmitter()==true
 override suspend fun connect(device:Device):Result<Unit> = if(hasIrEmitter())Result.success(Unit) else Result.failure(UnsupportedOperationException("This phone has no IR emitter"))
 override suspend fun send(device:Device,command:RemoteCommand):Result<Unit> = Result.failure(UnsupportedOperationException("IR code set is device-specific and must be configured before transmitting"))
 override fun capabilities(device:Device)=if(hasIrEmitter())DeviceCapabilities(power=true,navigation=true,volume=true,mute=true,channel=true,inputSwitching=true,mediaControls=true) else DeviceCapabilities()
 fun transmit(frequencyHz:Int,patternMicros:IntArray):Result<Unit> = runCatching { if(!hasIrEmitter()) error("This phone has no IR emitter"); require(frequencyHz in 30000..60000); require(patternMicros.isNotEmpty()); ir!!.transmit(frequencyHz,patternMicros) }
}
