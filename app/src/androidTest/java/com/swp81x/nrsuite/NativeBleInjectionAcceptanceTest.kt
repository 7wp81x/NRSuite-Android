package com.swp81x.nrsuite

import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swp81x.nrsuite.core.hardware.NativePhoneTransport
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.session.NrSession
import com.swp81x.nrsuite.ui.NativeBleInjectionScreen
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Negative gates only. Neither test submits a packet to any radio. */
@RunWith(AndroidJUnit4::class)
class NativeBleInjectionAcceptanceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun enabled() = assumeTrue(InstrumentationRegistry.getArguments().getString("bleInjectionAcceptance") == "true")

    @Test fun builtInPhoneModeRejectsInjectionWithoutUsingAndroidBluetooth(): Unit = runBlocking {
        enabled()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val local = NrSession(NativePhoneTransport(context), scope, deviceLabel = "BLE injection refusal fixture")
        val beforeBt = Settings.Global.getString(context.contentResolver, "bluetooth_on")
        val beforeWifi = Settings.Global.getString(context.contentResolver, "wifi_on")
        try {
            local.connect()
            val connected = local.state.value as ConnectionState.Connected
            assertFalse("ble_inject" in connected.features)
            val result = local.sendCommand("BLE_INJECT_START", JSONObject().put("pdu", "420F0100000000C008094E52532D4C4142"))!!
            assertFalse(result.optBoolean("ok"))
            assertTrue(result.optString("msg").contains("USB Bluetooth"))
            assertEquals(beforeBt, Settings.Global.getString(context.contentResolver, "bluetooth_on"))
            assertEquals(beforeWifi, Settings.Global.getString(context.contentResolver, "wifi_on"))
            File(context.filesDir, "acceptance-ble-injection-native-gate.json").writeText(JSONObject()
                .put("built_in_injection_rejected", true).put("android_bluetooth_state_preserved", true)
                .put("wifi_state_preserved", true).put("radio_transmission_tested", false).toString(2))
        } finally { local.disconnect(); scope.cancel() }
    }

    @Test fun injectionScreenRequiresAnInjectionCapableUsbSession() {
        enabled()
        val vm = (context.applicationContext as NrSuiteApplication).controller
        compose.activity.setContent { MaterialTheme { NativeBleInjectionScreen(vm) } }
        compose.onNodeWithText("Start injection").assertIsNotEnabled()
        compose.onNodeWithText("Stop").assertIsNotEnabled()
        compose.onNodeWithText("BLE packet injection").assertExists()
        compose.onNodeWithText("Firmware accepted: 0 / 0").assertExists()
        File(context.filesDir, "acceptance-ble-injection-ui-gate.json").writeText(JSONObject()
            .put("injection_screen_reachable", true).put("start_disabled_without_capable_usb_session", true)
            .put("radio_transmission_tested", false).toString(2))
    }
}
