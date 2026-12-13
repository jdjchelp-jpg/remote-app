package com.example.universalremote

import com.example.universalremote.core.model.ProtocolId
import com.example.universalremote.core.protocol.DriverCatalog
import org.junit.Assert.assertNotNull
import org.junit.Test

class DriverCatalogTest {
 @Test fun everyProtocolHasARegisteredDriver(){ProtocolId.entries.forEach{assertNotNull("Missing driver for $it",DriverCatalog.forProtocol(it))}}
}
