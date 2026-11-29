package com.swp81x.nrsuite

import android.provider.Settings
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.core.hardware.NativePhoneTransport
import com.swp81x.nrsuite.core.protocol.FrameCodec
import com.swp81x.nrsuite.core.protocol.FrameDecoder
import com.swp81x.nrsuite.core.protocol.FrameType
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.session.NrSession
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Opt-in passive USB discovery. No connection, pairing, HID input or injection. */
@RunWith(AndroidJUnit4::class)
class NativeUsbBluetoothAcceptanceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private fun setting(name:String)=Settings.Global.getString(context.contentResolver,name)

    @Test fun absentUsbBluetoothNeverFallsBackToAndroid():Unit=runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("usbBluetoothAbsentAcceptance")=="true")
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val local=NrSession(NativePhoneTransport(context,usbBluetooth=true),scope,deviceLabel="USB Bluetooth absent fixture")
        val before=setting("bluetooth_on")
        try {
            // NrSession retries replace endpoint errors with its generic closed-transport message.
            // Check the native refusal before those retries, then the final session failure below.
            val transport=NativePhoneTransport(context,usbBluetooth=true)
            try {
                transport.open()
                transport.write(FrameCodec.encode(FrameType.COMMAND,1,JSONObject().put("cmd","PING").toString().toByteArray()),1000)
                val response=withContext(Dispatchers.IO) {
                    val decoder=FrameDecoder();val buffer=ByteArray(8192)
                    val deadline=android.os.SystemClock.elapsedRealtime()+15000
                    while(android.os.SystemClock.elapsedRealtime()<deadline) {
                        val count=transport.read(buffer,250)
                        val frame=decoder.feed(buffer.copyOf(count)).firstOrNull { it.type==FrameType.RESPONSE && it.id==1 }
                        if(frame!=null) return@withContext JSONObject(frame.payloadAsString)
                    }
                    error("Missing native USB Bluetooth refusal")
                }
                assertFalse(response.optBoolean("ok"))
                assertTrue(response.toString(),response.optString("msg").contains("USB Bluetooth",ignoreCase=true))
            } finally { transport.close() }
            local.connect()
            assertTrue(local.state.value is ConnectionState.Failed)
            assertEquals(before,setting("bluetooth_on"))
        } finally { local.disconnect();scope.cancel() }
    }

    private suspend fun fixture(block:suspend (MainViewModel,NrSession)->Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("usbBluetoothAcceptance")=="true")
        val activity=ActivityScenario.launch(MainActivity::class.java)
        val vm=(context.applicationContext as NrSuiteApplication).controller
        val closing=MainViewModel::class.java.getDeclaredField("phoneCloseJob").apply { isAccessible=true }
        try {
            withContext(Dispatchers.Main) { vm.useUsbHardware() }
            withTimeout(15000) { (closing.get(vm) as? Job)?.join() }
            withContext(Dispatchers.Main) { vm.usePhoneHardware(usbBluetooth=true) }
            withTimeout(30000) { while(vm.connectionState.value !is ConnectionState.Connected) delay(100) }
            val state=vm.connectionState.value as ConnectionState.Connected
            assertEquals("usb",state.nativeBluetoothSource)
            assertFalse(state.nativeBluetoothAdapter.isNullOrBlank())
            assertFalse("ble_profile" in state.features)
            assertFalse("android_hid" in state.features)
            block(vm,vm.phoneSession!!)
        } finally {
            withContext(Dispatchers.Main) { vm.useUsbHardware() }
            withTimeout(18000) { (closing.get(vm) as? Job)?.join() }
            activity.close()
        }
    }

    @Test fun selectedUsbBluetoothScansStopsAndCanReopen():Unit=runBlocking {
        fixture { _,session ->
            val beforeBt=setting("bluetooth_on");val beforeWifi=setting("wifi_on")
            val events=AtomicInteger();val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
            val collector=scope.launch(start=CoroutineStart.UNDISPATCHED) { session.events.collect { if(it.optString("type")=="ble_device") events.incrementAndGet() } }
            val counts=JSONArray()
            try {
                repeat(3) {
                    val before=events.get()
                    assertTrue(session.sendCommand("BLE_SCAN_START",timeoutMs=15000)!!.optBoolean("ok"))
                    withTimeout(12000) { while(events.get()==before) delay(100) }
                    assertTrue(session.sendCommand("STATUS")!!.optBoolean("ble_scanning"))
                    assertTrue(session.sendCommand("BLE_SCAN_STOP",timeoutMs=8000)!!.optBoolean("ok"))
                    assertFalse(session.sendCommand("STATUS")!!.optBoolean("ble_scanning"))
                    delay(300);val stopped=events.get();delay(500)
                    assertEquals(stopped,events.get())
                    counts.put(stopped-before)
                }
                assertEquals(beforeBt,setting("bluetooth_on"));assertEquals(beforeWifi,setting("wifi_on"))
                val rejected=session.sendCommand("BLE_PROFILE_START",JSONObject().put("address","invalid-fixture-address"))!!
                assertFalse(rejected.optBoolean("ok"))
                assertTrue(rejected.optString("msg").contains("USB Bluetooth"))
                File(context.filesDir,"acceptance-usb-bluetooth.json").writeText(JSONObject()
                    .put("cycles",3).put("advertisement_events_per_cycle",counts).put("callbacks_stopped",true)
                    .put("android_bluetooth_state_preserved",true).put("wifi_state_preserved",true)
                    .put("no_gatt_fallback",true).put("injection_or_peer_input_tested",false).toString(2))
            } finally { session.sendCommand("STOP_ALL",timeoutMs=10000);collector.cancel();scope.cancel() }
        }
    }

    @Test fun changingHardwareStopsOwnedUsbBluetooth():Unit=runBlocking {
        fixture { vm,session ->
            assertTrue(session.sendCommand("BLE_SCAN_START",timeoutMs=15000)!!.optBoolean("ok"))
            val closing=MainViewModel::class.java.getDeclaredField("phoneCloseJob").apply { isAccessible=true }
            withContext(Dispatchers.Main) { vm.useUsbHardware() }
            withTimeout(18000) { (closing.get(vm) as? Job)?.join() }
            assertEquals(ConnectionState.Disconnected,session.state.value)
            assertNull(vm.phoneSession)
            withContext(Dispatchers.Main) { vm.usePhoneHardware(usbBluetooth=true) }
            withTimeout(30000) { while(vm.connectionState.value !is ConnectionState.Connected) delay(100) }
            val reopened=vm.phoneSession!!
            assertTrue(reopened.sendCommand("BLE_SCAN_START",timeoutMs=15000)!!.optBoolean("ok"))
            assertTrue(reopened.sendCommand("STOP_ALL",timeoutMs=10000)!!.optBoolean("ok"))
        }
    }
}
