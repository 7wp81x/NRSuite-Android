package com.swp81x.nrsuite

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import com.swp81x.nrsuite.core.session.ConnectionState

class NativeUsbWifiUiAcceptanceTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    @Test fun chooseUsbWifiAndReturnToEsp() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("usbWifiAcceptance")=="true")
        compose.onNodeWithText("Use phone").performClick()
        Thread.sleep(500)
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            java.io.File(context.filesDir,"usb-selector.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        }
        compose.waitUntil(timeoutMillis=8000) {
            runCatching { compose.onNodeWithText("USB Wi-Fi").isDisplayed() }.getOrDefault(false)
        }
        compose.onNodeWithText("USB Wi-Fi").performClick()
        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NrSuiteApplication
        compose.waitUntil(30000) { app.controller.phoneSession?.state?.value is ConnectionState.Connected }
        val identity=(app.controller.phoneSession!!.state.value as ConnectionState.Connected).nativeWifiAdapter
        assertFalse("Connected adapter identity missing",identity.isNullOrBlank())
        compose.onNodeWithText("Connected adapter: $identity").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            java.io.File(context.filesDir,"usb-adapter-connected.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        }
        java.io.File(context.filesDir,"usb-adapter-label.json").writeText(org.json.JSONObject().put("menu_label","USB Wi-Fi").put("connected_adapter",identity).toString(2))
        compose.onNodeWithText("USB Wi-Fi").assertIsDisplayed().performClick()
        compose.onNodeWithText("Use phone").assertIsDisplayed()
        compose.waitUntil(15000) { app.controller.phoneSession==null }
    }
}
