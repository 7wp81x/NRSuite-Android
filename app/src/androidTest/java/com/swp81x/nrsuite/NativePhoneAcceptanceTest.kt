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
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Explicit hardware acceptance. Passive discovery/capture only; no target connections. */
@RunWith(AndroidJUnit4::class)
class NativePhoneAcceptanceTest {
    @Test fun phoneRootDiscoveryAndCaptureWithoutUsb(): Unit = runBlocking {
        org.junit.Assume.assumeTrue("Opt-in device test", InstrumentationRegistry.getArguments().getString("nativeHardwareAcceptance") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val activity = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        val usb = context.getSystemService(android.hardware.usb.UsbManager::class.java)
        assertFalse("Detach ESP32 from phone for this test", usb.deviceList.values.any { it.vendorId == 0x303a })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val session = NrSession(NativePhoneTransport(context), scope, deviceLabel = "Native acceptance")
        val results = JSONObject()
        val packets = AtomicInteger()
        val aps = AtomicInteger()
        val ble = AtomicInteger()
        val packetJob = scope.launch { session.pcap.collect { packets.incrementAndGet() } }
        val eventJob = scope.launch { session.events.collect {
            when (it.optString("type")) { "scan_ap" -> aps.incrementAndGet(); "ble_device" -> ble.incrementAndGet() }
        } }
        try {
            session.connect()
            assertTrue("Root phone handshake failed: ${session.state.value}", session.state.value is ConnectionState.Connected)
            val state = session.state.value as ConnectionState.Connected
            assertEquals("phone_root", state.transport)
            assertTrue("Native Pixie Dust route missing despite installed tools", "wps_pixie" in state.features)
            results.put("native_pixie_route_available",true)
            results.put("root_connected", true)
            if("portal" in state.features) {
                val started=session.sendCommand("START_PORTAL",JSONObject().put("ssid","NRSuite-local-acceptance").put("band","2g").put("channel",6).put("show_notice",true),timeoutMs=20000)
                assertTrue("Owned native portal failed: $started",started?.optBoolean("ok")==true)
                try {
                    val html="<p>NRSuite local acceptance fixture</p>".toByteArray()
                    assertTrue(session.sendCommand("RESET_HTML",JSONObject().put("size",html.size))?.optBoolean("ok")==true)
                    val uploaded=session.sendCommand("SET_HTML_CHUNK",JSONObject().put("offset",0).put("last",true).put("data",java.util.Base64.getEncoder().encodeToString(html)))
                    assertTrue("Native portal HTML upload failed: $uploaded",uploaded?.optBoolean("html_complete")==true)
                    val body=java.net.Socket().use { socket ->
                        socket.connect(java.net.InetSocketAddress("192.168.77.1",80),3000);socket.soTimeout=3000
                        socket.getOutputStream().write("GET / HTTP/1.0\r\nHost: local-fixture\r\n\r\n".toByteArray())
                        socket.getInputStream().bufferedReader().readText()
                    }
                    assertTrue("Local portal did not serve uploaded fixture",body.contains("NRSuite local acceptance fixture"))
                    results.put("owned_native_portal_http",true)
                } finally { assertTrue("Native portal did not stop",session.sendCommand("STOP_PORTAL",timeoutMs=12000)?.optBoolean("ok")==true) }
            }
            results.put("native_features",org.json.JSONArray(state.features.sorted()))
            for(cmd in listOf("START_CLIENT_DETECT","START_HIDDEN_AP","DEAUTH_DETECT_START","WPS_ATTEMPT_DETECT_START")) {
                val start=session.sendCommand(cmd,JSONObject().put("mode","fixed").put("band","2g").put("channel",1),timeoutMs=15000)
                assertTrue("Native passive route failed $cmd: $start",start?.optBoolean("ok")==true)
                delay(2500)
                val stop=when(cmd) { "START_CLIENT_DETECT" -> "STOP_CLIENT_DETECT";"START_HIDDEN_AP" -> "STOP_HIDDEN_AP";"WPS_ATTEMPT_DETECT_START" -> "WPS_ATTEMPT_DETECT_STOP";else -> "DEAUTH_DETECT_STOP" }
                assertTrue("Native passive stop failed $stop",session.sendCommand(stop,timeoutMs=10000)?.optBoolean("ok")==true)
                results.put(cmd,true)
            }
            if("nfc_reader" in state.features) {
                val status=session.sendCommand("RFID_STATUS")!!
                assertEquals("android_nfc",status.optString("interface"))
                results.put("phone_nfc_available",true).put("phone_nfc_enabled",status.optBoolean("connected"))
                if(status.optBoolean("connected")) {
                    assertTrue("Native NFC start failed",session.sendCommand("RFID_SCAN_START")?.optBoolean("ok")==true)
                    assertTrue("Native NFC stop failed",session.sendCommand("RFID_SCAN_STOP")?.optBoolean("ok")==true)
                    results.put("nfc_reader_start_stop",true)
                }
            }
            if("android_hid" in state.features) {
                assertTrue("Android HID registration failed",session.sendCommand("BLE_START",JSONObject().put("name","NRSuite passive acceptance"),timeoutMs=10000)?.optBoolean("ok")==true)
                assertTrue("Android HID stop failed",session.sendCommand("BLE_STOP")?.optBoolean("ok")==true)
                results.put("android_hid_register_stop",true)
            }
            val unsupported = session.sendCommand("NO_SUCH_NATIVE_TOOL")
            assertFalse(unsupported?.optBoolean("ok") ?: true)
            results.put("unsupported_command_rejected", true)
            val scan = session.sendCommand("SCAN_WIFI", timeoutMs = 20000)
            assertTrue("Phone Wi-Fi scan failed: $scan", scan?.optBoolean("ok") == true)
            delay(500)
            assertTrue("No real Wi-Fi rows observed", aps.get() > 0)
            results.put("wifi_rows", aps.get()).put("wifi_response_count", scan?.optInt("count"))
            val wpsScan=session.sendCommand("WPS_LOCK_SCAN",JSONObject().put("include_non_wps",true),timeoutMs=20000)
            assertTrue("Native WPS target discovery failed: $wpsScan",wpsScan?.optBoolean("ok")==true)
            results.put("wps_discovery_rows",wpsScan?.optInt("count"))
            val startBle = session.sendCommand("BLE_SCAN_START")
            assertTrue("BLE scan failed: $startBle", startBle?.optBoolean("ok") == true)
            delay(12000)
            assertTrue(session.sendCommand("BLE_SCAN_STOP")?.optBoolean("ok") == true)
            results.put("ble_advertisements", ble.get()).put("ble_stopped", true)
            val capture = session.sendCommand("START_SNIFF", JSONObject().put("mode", "fixed").put("band", "2g").put("channel", 1), timeoutMs = 15000)
            assertTrue("Monitor capture failed: $capture", capture?.optBoolean("ok") == true)
            delay(8000)
            assertTrue(session.sendCommand("STOP_SNIFF", timeoutMs = 10000)?.optBoolean("ok") == true)
            results.put("radiotap_packets", packets.get()).put("capture_stopped", true)
            val verify=ProcessBuilder("su","-c","[ \"\$(settings get global wifi_on)\" = 1 ] && iw dev | grep -q 'type managed' && { [ ! -r /sys/module/wlan/parameters/con_mode ] || [ \"\$(cat /sys/module/wlan/parameters/con_mode)\" = 0 ]; }").start()
            assertTrue("Radio verification timed out",verify.waitFor(10,java.util.concurrent.TimeUnit.SECONDS))
            assertEquals("Radio mode was not restored after Stop",0,verify.exitValue())
            results.put("radio_restoration_verified",true)
            assertTrue(session.sendCommand("STOP_ALL", timeoutMs = 10000)?.optBoolean("ok") == true)
            repeat(2) {
                val pending=async { session.sendCommand("START_SNIFF",JSONObject().put("mode","fixed").put("band","2g").put("channel",1),timeoutMs=15000) }
                delay(15)
                assertTrue("Stop/setup race did not confirm cleanup",session.sendCommand("STOP_ALL",timeoutMs=15000)?.optBoolean("ok")==true)
                pending.await()
                assertFalse("A native start ran after Stop",session.sendCommand("STATUS")!!.optBoolean("sniffing"))
            }
            results.put("stop_during_setup_verified",true)
            results.put("completed", true)
        } finally {
            runCatching { session.sendCommand("STOP_ALL", timeoutMs = 10000) }
            session.disconnect()
            packetJob.cancel()
            eventJob.cancel()
            scope.cancel()
            File(context.filesDir, "native-acceptance.json").writeText(results.toString(2))
            activity.close()
        }
    }

    @Test fun captureWaitsForExternalProcessDeathTest(): Unit = runBlocking {
        org.junit.Assume.assumeTrue("Opt-in process-death fixture", InstrumentationRegistry.getArguments().getString("nativeCrashFixture") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val session = NrSession(NativePhoneTransport(context), scope, deviceLabel = "Native process-death fixture")
        try {
            session.connect()
            assertTrue(session.state.value is ConnectionState.Connected)
            val ap=InstrumentationRegistry.getArguments().getString("nativeCrashAp")=="true"
            val response=if(ap) session.sendCommand("START_PORTAL",JSONObject().put("ssid","NRSuite-owned-crash-fixture").put("band","2g").put("channel",6),timeoutMs=20000)
                else session.sendCommand("START_SNIFF", JSONObject().put("mode", "fixed").put("band", "2g").put("channel", 1), timeoutMs = 15000)
            assertTrue("Radio fixture startup failed: $response", response?.optBoolean("ok") == true)
            File(context.filesDir, "native-crash-ready.json").writeText(JSONObject().put("radio_started",true).put("ap",ap)
                .put("marker",InstrumentationRegistry.getArguments().getString("nativeCrashMarker")).toString())
            delay(120000) // External harness force-stops this app to verify the shell watcher.
        } finally {
            runCatching { session.sendCommand("STOP_ALL", timeoutMs = 10000) }
            session.disconnect()
            scope.cancel()
        }
    }
}
