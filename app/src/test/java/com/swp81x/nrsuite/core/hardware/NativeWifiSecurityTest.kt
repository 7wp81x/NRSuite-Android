package com.swp81x.nrsuite.core.hardware

import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wps.filterWpsPixieTargets
import org.junit.Assert.*
import org.junit.Test

class NativeWifiSecurityTest {
    private fun suite(type:Int,wpa:Boolean=false)=if(wpa) byteArrayOf(0,0x50,0xf2.toByte(),type.toByte()) else byteArrayOf(0,0x0f,0xac.toByte(),type.toByte())
    private fun security(types:List<Int>,wpa:Boolean=false)=byteArrayOf(1,0)+suite(if(wpa) 2 else 4,wpa)+byteArrayOf(1,0)+suite(if(wpa) 2 else 4,wpa)+byteArrayOf(types.size.toByte(),0)+types.fold(byteArrayOf()) { bytes,type -> bytes+suite(type,wpa) }+byteArrayOf(0,0)
    private fun beacon(types:List<Int>,wpa:Boolean=false,wps:Boolean=true,malformed:Boolean=false):NativeWpsBeacon {
        val frame=ByteArray(44);frame[2]=8;frame[8]=0x80.toByte();frame[42]=0x10
        val address=byteArrayOf(2,0,0,0,0,1)
        address.copyInto(frame,18);address.copyInto(frame,24)
        val payload=security(types,wpa).also { if(malformed) { it[6]=0xff.toByte();it[7]=0xff.toByte() } }
        val crypto=if(wpa) byteArrayOf(221.toByte(),(payload.size+4).toByte(),0,0x50,0xf2.toByte(),1)+payload else byteArrayOf(48,payload.size.toByte())+payload
        val vendor=if(wps) byteArrayOf(221.toByte(),4,0,0x50,0xf2.toByte(),4) else byteArrayOf()
        return NativeWpsBeacons.parse(frame+byteArrayOf(0,3)+"lab".toByteArray()+byteArrayOf(3,1,6)+crypto+vendor)!!
    }
    private fun actionable(row:NativeWpsBeacon):Boolean = filterWpsPixieTargets(listOf(NetworkTarget(
        row.ap.ssid.orEmpty(),row.ap.bssid,row.ap.channel,row.ap.rssi,row.security,row.wps)),true).isNotEmpty()

    @Test fun wpa2WpsBeaconsReachTheActionableFoundList() {
        val row=beacon(listOf(2))
        assertEquals("WPA2-PSK",row.security);assertEquals(6,row.ap.channel)
        assertTrue(row.wps);assertTrue(actionable(row))
    }
    @Test fun enterpriseSaeAndOweBeaconsDoNotBecomePixieTargets() {
        for(type in listOf(1,8,18)) assertFalse(actionable(beacon(listOf(type))))
    }
    @Test fun transitionPskSaeAdvertisesAnEligiblePskMode() {
        val row=beacon(listOf(2,8))
        assertEquals("WPA2/WPA3-PSK",row.security);assertTrue(actionable(row))
    }
    @Test fun legacyWpaPskHasItsOwnSecurityLabel() {
        val row=beacon(listOf(2),wpa=true)
        assertEquals("WPA-PSK",row.security);assertTrue(actionable(row))
    }
    @Test fun malformedCryptoAndMissingWpsNeverBecomeActionable() {
        val bad=beacon(listOf(2),malformed=true)
        assertEquals("PROTECTED",bad.security);assertFalse(actionable(bad))
        assertFalse(actionable(beacon(listOf(2),wps=false)))
        assertNull(NativeWifiSecurity.akmSuites(byteArrayOf(1,0),true))
    }
    @Test fun usbIwSecurityUsesAuthenticationSuitesRatherThanGenericRsn() {
        val text="BSS 02:00:00:00:00:01(on wlan1)\n\tfreq: 2412\n\tsignal: -50.0 dBm\n\tSSID: fixture\n\tRSN:\n\t\t* Authentication suites: PSK\n\tWPS:\n"
        val row=NativeIwScan.parse(text).single()
        assertTrue(row.security.contains("WPA2-PSK"));assertTrue(row.security.contains("[WPS]"))
        assertTrue(filterWpsPixieTargets(listOf(NetworkTarget(row.ssid,row.bssid,row.channel,row.rssi,row.security,true)),true).isNotEmpty())
        assertTrue(NativeIwScan.parse(text.replace("suites: PSK","suites: IEEE 802.1X")).single().security.contains("ENTERPRISE"))
    }
    @Test fun unknownAuthenticationIsNotGuessedAsPsk() {
        assertEquals("PROTECTED",NativeWifiSecurity.iwLabel(null,null,true,false,true))
        assertEquals("WPA3-SAE",NativeWifiSecurity.iwLabel("SAE",null,true,false,true))
    }
}
