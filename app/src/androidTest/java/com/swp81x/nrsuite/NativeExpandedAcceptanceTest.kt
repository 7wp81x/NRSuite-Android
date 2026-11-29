package com.swp81x.nrsuite

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.core.hardware.*
import com.swp81x.nrsuite.core.session.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** Owned-phone acceptance. Never sends firmware commands to a USB device. */
@RunWith(AndroidJUnit4::class)
class NativeExpandedAcceptanceTest {
    private val args get()=InstrumentationRegistry.getArguments()
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun root(command:String):String {
        val p=ProcessBuilder("su","-c",command).redirectErrorStream(true).start()
        val output=StringBuilder()
        val reader=Thread { p.inputStream.bufferedReader().useLines { lines -> lines.forEach { if(output.length<64000) output.append(it).append('\n') } } }.apply { start() }
        check(p.waitFor(12,TimeUnit.SECONDS)) { "Root verification timed out" };reader.join(1000)
        check(p.exitValue()==0) { "Root verification failed" };return output.toString()
    }
    private fun restored() {
        assertEquals("Driver not restored","0",root("cat /sys/module/wlan/parameters/con_mode").trim())
        assertEquals("Wi-Fi enabled state not restored","1",root("settings get global wifi_on").trim())
        assertTrue("Managed interface missing",root("iw dev").contains("type managed"))
    }
    private suspend fun fixture(name:String,block:suspend (NrSession,CopyOnWriteArrayList<JSONObject>,JSONObject)->Unit) {
        assumeTrue(args.getString("nativeHardwareAcceptance")=="true")
        val activity=ActivityScenario.launch(MainActivity::class.java)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val session=NrSession(NativePhoneTransport(context),scope)
        val events=CopyOnWriteArrayList<JSONObject>()
        val listener=scope.launch { session.events.collect { events+=it } }
        val report=JSONObject().put("test",name).put("passed",false)
        try {
            session.connect();assertTrue(session.state.value is ConnectionState.Connected)
            block(session,events,report);report.put("passed",true)
        } finally {
            runCatching { session.sendCommand("STOP_ALL",timeoutMs=15000) }
            session.disconnect();listener.cancel();scope.cancel();activity.close()
            File(context.filesDir,"expanded-$name.json").writeText(report.toString(2))
        }
    }
    @Test fun validationAndMissingGadgetsDoNotChangeUsbOrRadio():Unit=runBlocking {
        fixture("validation") { session,_,result ->
            val usbBefore=root("getprop sys.usb.config").trim()
            val media=session.sendCommand("PHONE_MSC_STATUS")!!
            result.put("media_available",media.optBoolean("available"))
            val state=session.state.value as ConnectionState.Connected
            if("usb_hid" !in state.features) {
                val response=session.sendCommand("PHONE_USB_RUN",JSONObject().put("script","STRING fixture"))!!
                assertFalse(response.optBoolean("ok"));assertTrue(response.optString("msg").contains("keyboard HID endpoint"))
                result.put("missing_hid_gated",true)
            }
            if(!media.optBoolean("available")) {
                val response=session.sendCommand("PHONE_MSC_ATTACH",JSONObject().put("uri","content://invalid-fixture/no-image"))!!
                assertFalse(response.optBoolean("ok"));assertTrue(response.optString("msg").contains("USB mass-storage"))
                result.put("missing_media_gated",true)
            }
            for((command,request) in listOf(
                "BLE_PROFILE_START" to JSONObject().put("address","invalid"),
                "START_SNIFF" to JSONObject().put("channel",0),
                "START_SNIFF" to JSONObject().put("channel",197),
                "START_SNIFF" to JSONObject().put("mode","invalid"),
                "WPS_PIXIE_ATTEMPT" to JSONObject().put("run_id","invalid/id"),
                "NO_SUCH_NATIVE_MODULE" to JSONObject())) {
                val response=session.sendCommand(command,request,timeoutMs=15000)!!
                assertFalse("Invalid $command accepted",response.optBoolean("ok"))
            }
            assertEquals(usbBefore,root("getprop sys.usb.config").trim());restored()
            result.put("invalid_requests_rejected",6).put("usb_configuration_unchanged",true).put("radio_unchanged",true)
        }
    }
    @Test fun repeatedBleNfcAndHidStopAllReleasesResources():Unit=runBlocking {
        fixture("resource-cycles") { session,events,result ->
            val state=session.state.value as ConnectionState.Connected
            repeat(3) {
                assertTrue(session.sendCommand("BLE_SCAN_START")!!.optBoolean("ok"))
                if("nfc_reader" in state.features && session.sendCommand("RFID_STATUS")!!.optBoolean("connected"))
                    assertTrue(session.sendCommand("RFID_SCAN_START")!!.optBoolean("ok"))
                if("android_hid" in state.features) assertTrue(session.sendCommand("BLE_START",JSONObject().put("name","NRSuite owned lifecycle fixture"),timeoutMs=10000)!!.optBoolean("ok"))
                delay(1200)
                assertTrue(session.sendCommand("STOP_ALL",timeoutMs=15000)!!.optBoolean("ok"))
                assertFalse(session.sendCommand("STATUS")!!.optBoolean("ble_scanning"))
                assertFalse(session.sendCommand("RFID_STATUS")!!.optBoolean("scanning"))
                assertFalse(session.sendCommand("BLE_STATUS")!!.optBoolean("active"))
                delay(400);val callbacks=events.count { it.optString("type")=="ble_device" };delay(700)
                assertEquals("BLE callbacks continued after Stop",callbacks,events.count { it.optString("type")=="ble_device" })
                assertTrue(session.sendCommand("STOP_ALL",timeoutMs=15000)!!.optBoolean("ok"))
            }
            result.put("cycles",3).put("ble_callbacks_stopped",true).put("nfc_hid_released",true)
        }
    }
    @Test fun passiveTwoAndFiveGhzCaptureRestoreManagedMode():Unit=runBlocking {
        fixture("radio-bands") { session,_,result ->
            val five=NativeWifiChannels.available(root("iw list"),"5g")
            val two=session.sendCommand("START_SNIFF",JSONObject().put("mode","hop").put("band","2g").put("channel",1).put("interval_ms",250),timeoutMs=15000)
            assertTrue("2GHz hopping failed: $two",two!!.optBoolean("ok"));delay(2200)
            assertTrue(session.sendCommand("STOP_SNIFF",timeoutMs=15000)!!.optBoolean("ok"));restored()
            result.put("two_ghz_hop_restored",true)
            if(five.isNotEmpty()) {
                val response=session.sendCommand("START_SNIFF",JSONObject().put("mode","fixed").put("band","5g").put("channel",five.first()),timeoutMs=15000)
                assertTrue("5GHz capture failed: $response",response!!.optBoolean("ok"));delay(1600)
                assertTrue(session.sendCommand("STOP_ALL",timeoutMs=15000)!!.optBoolean("ok"));restored()
                result.put("five_ghz_fixed_restored",true)
            } else result.put("five_ghz_fixed_restored",false).put("five_ghz_limit","No enabled driver channel")
        }
    }
    @Test fun sessionCloseReleasesMultipleNativeResources():Unit=runBlocking {
        fixture("session-close") { session,_,result ->
            val state=session.state.value as ConnectionState.Connected
            assertTrue(session.sendCommand("BLE_SCAN_START")!!.optBoolean("ok"))
            if("nfc_reader" in state.features && session.sendCommand("RFID_STATUS")!!.optBoolean("connected"))
                assertTrue(session.sendCommand("RFID_SCAN_START")!!.optBoolean("ok"))
            if("android_hid" in state.features) assertTrue(session.sendCommand("BLE_START",JSONObject().put("name","NRSuite owned close fixture"),timeoutMs=10000)!!.optBoolean("ok"))
            assertTrue(session.sendCommand("START_SNIFF",JSONObject().put("channel",1),timeoutMs=15000)!!.optBoolean("ok"))
            session.disconnect();restored()
            result.put("disconnected",true).put("radio_restored",true)
            val freshScope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
            val fresh=NrSession(NativePhoneTransport(context),freshScope)
            try {
                fresh.connect();assertTrue(fresh.state.value is ConnectionState.Connected)
                assertFalse(fresh.sendCommand("RFID_STATUS")!!.optBoolean("scanning"))
                assertTrue(fresh.sendCommand("BLE_START",JSONObject().put("name","NRSuite owned reopen fixture"),timeoutMs=10000)!!.optBoolean("ok"))
                assertTrue(fresh.sendCommand("BLE_STOP")!!.optBoolean("ok"));result.put("nfc_hid_reusable",true)
            } finally { fresh.disconnect();freshScope.cancel() }
        }
    }
    @Test fun gattMetadataFromExplicitOwnedFixture():Unit=runBlocking {
        val service=args.getString("nativeGattService").orEmpty()
        val peer=args.getString("nativeGattPeerName").orEmpty()
        assumeTrue("Needs advertised owned GATT fixture",service.isNotBlank() || peer.isNotBlank())
        fixture("gatt-peer") { session,events,result ->
            assertTrue(session.sendCommand("BLE_SCAN_START")!!.optBoolean("ok"))
            val target=withTimeout(22000) {
                while(true) {
                    val found=events.firstOrNull { it.optString("type")=="ble_device" && it.optBoolean("connectable") &&
                        (if(peer.isNotBlank()) it.optString("name")==peer else it.optJSONArray("services")?.toString()?.contains(service,ignoreCase=true)==true) }
                    if(found!=null) return@withTimeout found
                    delay(100)
                }
                @Suppress("UNREACHABLE_CODE") JSONObject()
            }
            assertTrue(session.sendCommand("BLE_SCAN_STOP")!!.optBoolean("ok"));events.clear()
            assertTrue(session.sendCommand("BLE_PROFILE_START",JSONObject().put("address",target.getString("address")))!!.optBoolean("ok"))
            withTimeout(24000) {
                while(events.none { it.optString("type")=="ble_profile" && it.optString("status") in listOf("done","failed") }) delay(100)
            }
            val terminal=events.last { it.optString("type")=="ble_profile" && it.optString("status") in listOf("done","failed") }
            assertEquals(terminal.optString("msg"),"done",terminal.optString("status"))
            assertTrue(events.any { it.optString("type")=="ble_service" })
            assertTrue(events.any { it.optString("type")=="ble_characteristic" })
            assertTrue(session.sendCommand("BLE_PROFILE_STOP")!!.optBoolean("ok"))
            result.put("owned_peer_discovery",true).put("services",events.count { it.optString("type")=="ble_service" }).put("characteristics",events.count { it.optString("type")=="ble_characteristic" })
        }
    }
    @Test fun physicalNfcTagFromUser():Unit=runBlocking {
        assumeTrue("User-supplied physical NFC tag required",args.getString("nativeTagAcceptance")=="true")
        fixture("nfc-tag") { session,events,result ->
            assertTrue(session.sendCommand("RFID_SCAN_START")!!.optBoolean("ok"))
            File(context.filesDir,"expanded-nfc-ready.json").writeText("{\"ready\":true}")
            withTimeout(60000) { while(events.none { it.optString("type")=="rfid_tag" }) delay(100) }
            val tag=events.first { it.optString("type")=="rfid_tag" }
            assertTrue(tag.optBoolean("read_only"));assertTrue(tag.optString("uid").isNotBlank())
            assertTrue(session.sendCommand("RFID_SCAN_STOP")!!.optBoolean("ok"))
            result.put("physical_tag_callback",true).put("read_only",true).put("tag_identity_redacted",true)
        }
    }
}
