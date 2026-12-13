package com.example.universalremote

import com.example.universalremote.core.control.RemoteStateStore
import com.example.universalremote.core.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteStateStoreTest {
 @Test fun selectsFirstDeviceAndSupportsExplicitSelection(){val store=RemoteStateStore();val first=Device("1","One",DeviceCategory.TV,ProtocolId.ROKU,"10.0.0.2",8060);val second=first.copy(id="2",name="Two");store.setDevices(listOf(first,second));assertEquals("1",store.active.value?.id);store.select("2");assertEquals("2",store.active.value?.id)}
}
