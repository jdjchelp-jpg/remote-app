package com.example.universalremote

import com.example.universalremote.drivers.midea.MideaFraming
import org.junit.Assert.*
import org.junit.Test

class MideaFramingTest {
 @Test fun roundTripPreservesVersionAndPayload(){val payload=byteArrayOf(1,2,3,4);val decoded=MideaFraming.decode(MideaFraming.encode(2,payload));assertNotNull(decoded);assertEquals(2,decoded!!.version);assertArrayEquals(payload,decoded.payload)}
 @Test fun rejectsInvalidMagic(){assertNull(MideaFraming.decode(byteArrayOf(0,0,0,0,1,0,0,0)))}
}
