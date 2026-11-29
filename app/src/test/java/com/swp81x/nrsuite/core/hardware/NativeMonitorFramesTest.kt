package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeMonitorFramesTest {
    private fun frame(subtype:Int,body:ByteArray,flags:Int=0):ByteArray {
        val radio=byteArrayOf(0,0,15,0,0x28,0,0,0,0x6c,0x09,0,0,(-47).toByte(),0,0)
        val header=ByteArray(24);header[0]=(subtype shl 4).toByte();header[1]=flags.toByte()
        for(i in 4..21) header[i]=i.toByte()
        return radio+header+body
    }
    @Test fun probeCarriesClientAndRadiotapMetadata() {
        val row=NativeMonitorFrames.parse(frame(4,byteArrayOf(0,3)+"lab".toByteArray()))!!
        assertEquals("probe",row.kind);assertEquals("lab",row.ssid);assertEquals(1,row.channel);assertEquals(-47,row.rssi)
        assertEquals("0A:0B:0C:0D:0E:0F",row.client)
    }
    @Test fun hiddenAndAssociationNamesAreDistinct() {
        assertEquals("",NativeMonitorFrames.parse(frame(8,ByteArray(12)+byteArrayOf(0,0)))!!.ssid)
        val row=NativeMonitorFrames.parse(frame(0,ByteArray(4)+byteArrayOf(0,3)+"lab".toByteArray()))!!
        assertEquals("association",row.kind);assertEquals("lab",row.ssid)
    }
    @Test fun deauthCarriesSeparateTransmitterDestinationAndReason() {
        val row=NativeMonitorFrames.parse(frame(12,byteArrayOf(7,0)))!!
        assertEquals("deauth",row.kind);assertEquals(7,row.reason)
        assertEquals("04:05:06:07:08:09",row.client);assertEquals("0A:0B:0C:0D:0E:0F",row.source)
    }
    @Test fun malformedEncryptedAndFragmentedFramesAreRejected() {
        val good=frame(4,byteArrayOf(0,3)+"lab".toByteArray())
        for(i in 0 until 39) assertNull(NativeMonitorFrames.parse(good.copyOf(i)))
        assertNull(NativeMonitorFrames.parse(frame(4,byteArrayOf(0,33)+ByteArray(33))))
        assertNull(NativeMonitorFrames.parse(frame(4,byteArrayOf(0,2,1))))
        assertNull(NativeMonitorFrames.parse(frame(4,byteArrayOf(0,0),0x40)))
        assertNull(NativeMonitorFrames.parse(frame(4,byteArrayOf(0,0),0x04)))
    }
}
