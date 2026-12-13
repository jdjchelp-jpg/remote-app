package com.example.universalremote

import com.example.universalremote.drivers.AndroidTvFrame
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AndroidTvFrameTest {
 @Test fun roundTrip(){val data=ByteArray(200){it.toByte()};val out=ByteArrayOutputStream();AndroidTvFrame.write(out,data);assertArrayEquals(data,AndroidTvFrame.read(ByteArrayInputStream(out.toByteArray())))}
 @Test fun truncatedFrameFails(){assertThrows(IllegalStateException::class.java){AndroidTvFrame.read(ByteArrayInputStream(byteArrayOf(3,1)))}}
}
