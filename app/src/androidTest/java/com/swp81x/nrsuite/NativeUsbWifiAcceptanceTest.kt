package com.swp81x.nrsuite

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.core.hardware.NativePhoneTransport
import com.swp81x.nrsuite.core.session.NrSession
import com.swp81x.nrsuite.core.session.ConnectionState
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Explicitly opted-in USB acceptance. Discovery and passive capture only. */
@RunWith(AndroidJUnit4::class)
class NativeUsbWifiAcceptanceTest {
    private fun root(cmd:String):String {
        val child=ProcessBuilder("su","-c",cmd).redirectErrorStream(true).start()
        val output=child.inputStream.bufferedReader().readText()
        check(child.waitFor()==0) { output };return output.trim()
    }
    @Test fun usbDiscoveryAndCapturePreserveInternalWifi():Unit=runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("usbWifiAcceptance")=="true")
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val session=NrSession(NativePhoneTransport(context,true),scope,deviceLabel="USB Wi-Fi acceptance")
        val beforeWifi=root("settings get global wifi_on")
        val beforeInternal=root("iw dev wlan0 link")
        val beforeFlags=root("cat /sys/class/net/wlan1/flags")
        val packets=java.util.concurrent.atomic.AtomicInteger()
        val drain=scope.launch { session.pcap.collect { packets.incrementAndGet() } }
        val events=scope.launch { session.events.collect { } }
        try {
            session.connect()
            assertTrue("USB handshake: ${session.state.value}",session.state.value is ConnectionState.Connected)
            val status=session.sendCommand("STATUS")!!
            assertEquals("usb",status.optString("wifi_source"));assertEquals("wlan1",status.optString("wifi_interface"))
            val scan=session.sendCommand("SCAN_WIFI",timeoutMs=25000)
            assertTrue("USB scan: $scan",scan?.optBoolean("ok")==true)
            assertTrue("No USB scan rows",scan!!.optInt("count")>0)
            assertEquals(beforeWifi,root("settings get global wifi_on"))
            assertEquals(beforeFlags,root("cat /sys/class/net/wlan1/flags"))
            for(channel in listOf(1,36)) {
                val response=session.sendCommand("START_SNIFF",JSONObject().put("channel",channel).put("band",if(channel==1) "2g" else "5g").put("mode","fixed"),timeoutMs=15000)
                assertTrue("USB capture channel $channel: $response",response?.optBoolean("ok")==true)
                try {
                    assertTrue(root("iw dev wlan1 info").contains("type monitor"))
                    val supervisor=context.filesDir.listFiles()!!.filter { it.name.startsWith("native-capture-") && it.extension=="sh" }.maxBy { it.lastModified() }.readText()
                    assertFalse(supervisor.contains("cmd wifi set-wifi-enabled"))
                    assertFalse(supervisor.contains("con_mode"))
                    assertTrue(root("iw dev wlan0 info").contains("type managed"))
                    assertEquals(beforeWifi,root("settings get global wifi_on"))
                    delay(3000)
                } finally { assertTrue("USB Stop",session.sendCommand("STOP_SNIFF",timeoutMs=12000)?.optBoolean("ok")==true) }
                assertTrue(root("iw dev wlan1 info").contains("type managed"))
                assertEquals(beforeFlags,root("cat /sys/class/net/wlan1/flags"))
            }
            assertEquals(beforeWifi,root("settings get global wifi_on"))
            // Association identity can be stable while timing, signal and counters vary.
            assertEquals(beforeInternal.lineSequence().firstOrNull(),root("iw dev wlan0 link").lineSequence().firstOrNull())
            java.io.File(context.filesDir,"native-usb-wifi-acceptance.json").writeText(JSONObject()
                .put("usb_id","0bda:8812").put("driver","rtl88XXau").put("interface","wlan1")
                .put("scan_rows",scan.optInt("count")).put("capture_packets",packets.get())
                .put("channels",org.json.JSONArray(listOf(1,36))).put("internal_wifi_preserved",true)
                .put("usb_link_flags_restored",true).toString(2))
        } finally {
            runCatching { session.sendCommand("STOP_ALL",timeoutMs=12000) }
            session.disconnect();drain.cancel();events.cancel();scope.cancel()
        }
    }
}
