package com.example.universalremote

import com.example.universalremote.core.model.*
import com.example.universalremote.drivers.AndroidTvRemoteDriver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Test

class AndroidTvSecurityTest {
 @Test fun connectionRequiresCertificatePin(){runBlocking{val result=AndroidTvRemoteDriver().connect(Device("1","TV",DeviceCategory.TV,ProtocolId.ANDROID_TV,"127.0.0.1",6466));assertFalse(result.isSuccess)}}
}
