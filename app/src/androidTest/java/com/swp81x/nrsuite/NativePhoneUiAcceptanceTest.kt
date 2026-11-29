package com.swp81x.nrsuite



import androidx.compose.ui.test.*

import androidx.compose.ui.test.junit4.createAndroidComposeRule

import androidx.test.ext.junit.runners.AndroidJUnit4

import androidx.test.platform.app.InstrumentationRegistry

import kotlinx.coroutines.*

import org.json.JSONObject

import org.junit.Assert.*

import org.junit.Rule

import org.junit.Test

import org.junit.runner.RunWith



/** Exercises the actual hardware selector with passive capture only. */

@RunWith(AndroidJUnit4::class)

class NativePhoneUiAcceptanceTest {

    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    private fun connectPhone() {

        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("nativeHardwareAcceptance")=="true")

        compose.onNodeWithText("Use phone").performClick()
        compose.onNodeWithText("Phone Wi-Fi").performClick()

        compose.waitUntil(timeoutMillis=20000) {

            runCatching { compose.onAllNodesWithText("Android phone",substring=true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

        }

    }

    private fun waitForClose(vm:MainViewModel) {

        compose.waitUntil(timeoutMillis=12000) {

            val field=MainViewModel::class.java.getDeclaredField("phoneCloseJob").apply { isAccessible=true }

            (field.get(vm) as? Job)?.isActive!=true

        }

    }

    @Test fun usePhoneConnectsAndCanReturnToEspMode() {

        connectPhone()

        compose.onNodeWithText("Phone \u00b7 root").assertIsDisplayed().performClick()

        compose.onNodeWithText("Use phone").assertIsDisplayed()

        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NrSuiteApplication

        waitForClose(app.controller)

    }

    @Test fun leavingPhoneDuringPassiveCaptureRestoresRadio():Unit=runBlocking {

        connectPhone()

        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NrSuiteApplication

        val vm=app.controller

        val owner=vm.phoneSession ?: error("Phone selector has no local session")

        try {

            val response=owner.sendCommand("START_SNIFF",JSONObject().put("mode","fixed").put("band","2g").put("channel",1),timeoutMs=15000)

            assertTrue("Passive selector fixture failed: $response",response?.optBoolean("ok")==true)

            delay(1000)

            compose.onNodeWithText("Phone \u00b7 root").performClick()

            compose.onNodeWithText("Use phone").assertIsDisplayed()

            withTimeout(20000) {

                while(true) {

                    val restored=withContext(Dispatchers.IO) {

                        val p=ProcessBuilder("su","-c","[ \"\$(cat /sys/module/wlan/parameters/con_mode)\" = 0 ] && [ \"\$(settings get global wifi_on)\" = 1 ] && iw dev | grep -q 'type managed'").start()

                        p.waitFor(5,java.util.concurrent.TimeUnit.SECONDS) && p.exitValue()==0

                    }

                    if(restored) break

                    delay(250)

                }

            }

            assertFalse(vm.phoneMode.value)

            assertNull(vm.phoneSession)

            // A second connection proves the former close job released the selector.

            compose.waitUntil(timeoutMillis=12000) {

                val method=MainViewModel::class.java.getDeclaredField("phoneCloseJob").apply { isAccessible=true }

                (method.get(vm) as? Job)?.isActive!=true

            }

            connectPhone()

            compose.onNodeWithText("Phone \u00b7 root").performClick()

            waitForClose(vm)

        } finally {

            withContext(Dispatchers.Main) { if(vm.phoneMode.value) vm.useUsbHardware() }

        }

    }

}
