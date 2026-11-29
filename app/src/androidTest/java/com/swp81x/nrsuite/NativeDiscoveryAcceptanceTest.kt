package com.swp81x.nrsuite

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wps.filterWpsPixieTargets
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Passive discovery only. Never starts a WPS attempt, HID input or a GATT connection. */
@RunWith(AndroidJUnit4::class)
class NativeDiscoveryAcceptanceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private suspend fun fixture(block:suspend (MainViewModel)->Unit) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("nativeHardwareAcceptance")=="true")
        val activity=ActivityScenario.launch(MainActivity::class.java)
        val vm=(context.applicationContext as NrSuiteApplication).controller
        try {
            withContext(Dispatchers.Main) { vm.usePhoneHardware() }
            withTimeout(25000) { while(vm.connectionState.value !is ConnectionState.Connected) delay(100) }
            block(vm)
        } finally {
            withContext(Dispatchers.Main) { vm.useUsbHardware() }
            val closing=MainViewModel::class.java.getDeclaredField("phoneCloseJob").apply { isAccessible=true }
            withTimeout(18000) { (closing.get(vm) as? Job)?.join() }
            activity.close()
        }
    }

    @Test fun passiveWpsScanDeliversObservedRowsToTheFoundModel():Unit=runBlocking {
        fixture { vm ->
            val observed=ConcurrentHashMap<String,NetworkTarget>()
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
            val collector=scope.launch(start=CoroutineStart.UNDISPATCHED) {
                vm.phoneSession!!.events.collect { event ->
                    if(event.optString("type")=="wps_lock_ap" && event.optInt("channel")>0) {
                        val bssid=event.optString("bssid").uppercase()
                        observed[bssid]=NetworkTarget(event.optString("ssid"),bssid,event.optInt("channel"),event.optInt("rssi"),event.optString("security"),event.optBoolean("wps"))
                    }
                }
            }
            try {
                withContext(Dispatchers.Main) { vm.scanWpsTargets() }
                withTimeout(60000) { while(vm.wpsPixieLive.value.scanning) delay(100) }
                assertNull(vm.wpsPixieLive.value.error)
                assertTrue("No passive AP beacons were observed",observed.isNotEmpty())
                withTimeout(3000) { while(vm.wpsPixieLive.value.targets.size<observed.size) delay(50) }
                val state=vm.wpsPixieLive.value
                assertEquals(observed.keys,state.targets.map { it.bssid.uppercase() }.toSet())
                val expected=filterWpsPixieTargets(observed.values.toList(),true).map { it.bssid.uppercase() }.toSet()
                val visible=filterWpsPixieTargets(state.targets,true).map { it.bssid.uppercase() }.toSet()
                assertEquals(expected,visible)
                File(context.filesDir,"acceptance-native-wps-discovery.json").writeText(JSONObject()
                    .put("observed_ap_count",observed.size).put("found_model_count",state.targets.size)
                    .put("eligible_wps_count",visible.size).put("all_observed_rows_reached_found_model",true)
                    .put("active_wps_attempt_started",false).toString(2))
            } finally { collector.cancel();scope.cancel() }
        }
    }

    @Test fun nativeBluetoothScanStopsAndReleasesCallbacks():Unit=runBlocking {
        assumeTrue(context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled==true)
        assumeTrue(ContextCompat.checkSelfPermission(context,if(android.os.Build.VERSION.SDK_INT>=31) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)
        fixture { vm ->
            val session=vm.phoneSession!!
            val callbacks=AtomicInteger()
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
            val collector=scope.launch(start=CoroutineStart.UNDISPATCHED) { session.events.collect { if(it.optString("type")=="ble_device") callbacks.incrementAndGet() } }
            try {
                assertTrue(session.sendCommand("BLE_SCAN_START")!!.optBoolean("ok"))
                delay(3500)
                assertTrue(session.sendCommand("STATUS")!!.optBoolean("ble_scanning"))
                assertTrue(session.sendCommand("STOP_ALL",timeoutMs=15000)!!.optBoolean("ok"))
                assertFalse(session.sendCommand("STATUS")!!.optBoolean("ble_scanning"))
                delay(500);val stopped=callbacks.get();delay(1000)
                assertEquals(stopped,callbacks.get())
                File(context.filesDir,"acceptance-native-bluetooth.json").writeText(JSONObject()
                    .put("scan_started",true).put("advertisement_events",stopped).put("scan_stopped",true)
                    .put("callbacks_stopped",true).put("gatt_or_hid_peer_input_tested",false).toString(2))
            } finally { collector.cancel();scope.cancel() }
        }
    }
}
