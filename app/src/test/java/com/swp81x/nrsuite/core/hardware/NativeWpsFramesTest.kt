package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeWpsFramesTest {
    private fun frame(type:Int=4,flags:Int=0):ByteArray {
        val radio=byteArrayOf(0,0,8,0,0,0,0,0)
        val header=ByteArray(24);header[0]=8;header[1]=1
        for(i in 4..21) header[i]=i.toByte()
        val eap=byteArrayOf(2,1,0,19,254.toByte(),0,0x37,0x2a,0,0,0,1,4,flags.toByte(),0x10,0x22,0,1,type.toByte())
        return radio+header+byteArrayOf(0xaa.toByte(),0xaa.toByte(),3,0,0,0,0x88.toByte(),0x8e.toByte(),2,0,0,eap.size.toByte())+eap
    }
    @Test fun wscStagesKeepCorrectApAndClientAddresses() {
        val row=NativeWpsFrames.parse(frame())!!
        assertEquals("M1",row.stage);assertEquals(4,row.messageType)
        assertEquals("04:05:06:07:08:09",row.bssid);assertEquals("0A:0B:0C:0D:0E:0F",row.client)
        assertEquals("M8",NativeWpsFrames.parse(frame(12))!!.stage)
    }
    @Test fun malformedAndFragmentedWscNeverBecomeAttempts() {
        val good=frame()
        for(i in good.indices) assertNull(NativeWpsFrames.parse(good.copyOf(i)))
        assertNull(NativeWpsFrames.parse(frame(flags=1)))
        assertNull(NativeWpsFrames.parse(frame(type=99)))
        assertNull(NativeWpsFrames.parse(good.copyOf().also { it[9]=0x41 }))
    }
    @Test fun absentWpsLockAttributeRemainsUnknown() {
        val ap=ByteArray(8+24+12);ap[2]=8;ap[8]=0x80.toByte()
        val ssid=byteArrayOf(0,3)+"lab".toByteArray()
        val wps=byteArrayOf(221.toByte(),9,0,0x50,0xf2.toByte(),4,0x10,0x57,0,1,1)
        val known=NativeWpsBeacons.parse(ap+ssid+wps)!!
        assertTrue(known.wps);assertEquals(true,known.lock)
        val unknown=NativeWpsBeacons.parse(ap+ssid+byteArrayOf(221.toByte(),4,0,0x50,0xf2.toByte(),4))!!
        assertTrue(unknown.wps);assertNull(unknown.lock)
        assertFalse(NativeWpsBeacons.parse(ap+ssid)!!.wps)
    }
}
