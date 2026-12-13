package com.example.universalremote

import com.example.universalremote.core.discovery.ManualIpDiscovery
import com.example.universalremote.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscoveryTest {
 @Test fun manualMideaAddressProducesAcDevice()=runBlocking{val device=ManualIpDiscovery("192.168.1.20",ProtocolId.MIDEA_LAN).discover().single();assertEquals(DeviceCategory.AIR_CONDITIONER,device.category);assertEquals("192.168.1.20",device.host)}
}
