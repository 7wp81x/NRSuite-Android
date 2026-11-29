package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeToolCommandsTest {
    private val kali="/data/local/nhsystem/kali-arm64"
    @Test fun pixieUsesNativeToolsAndOneAttemptWithoutAnUnverifiedPin() {
        val command=NativeToolCommands.reaver(kali,"wlan0","02:11:22:33:44:55",6,"12345670",true)
        assertTrue(command.contains("/usr/bin/reaver"));assertTrue(command.contains("-K"));assertTrue(command.contains("-g 1"));assertFalse(command.contains("-p "))
    }
    @Test fun manualPinIsBoundedAndArgumentsRejectShellInjection() {
        assertTrue(NativeToolCommands.reaver(kali,"wlan0","02:11:22:33:44:55",6,"00000000",false).contains("-p '00000000'"))
        listOf("02:11:22:33:44:55;id","$(id)","bad").forEach { bad ->
            try { NativeToolCommands.reaver(kali,"wlan0",bad,6,"12345670",true);fail("Accepted invalid BSSID") } catch(_:IllegalArgumentException) { }
        }
    }
    @Test fun resultParserKeepsSyntheticSecretsOutOfProgress() {
        val output=NativeReaverOutput()
        val pinMessage=output.consume("[+] WPS PIN: '00000000'")!!
        val keyMessage=output.consume("[+] WPA PSK: 'fixture-passphrase'")!!
        assertEquals("00000000",output.pin);assertEquals("fixture-passphrase",output.psk)
        assertFalse(pinMessage.contains("00000000"));assertFalse(keyMessage.contains("fixture-passphrase"))
        output.consume("[!] Detected AP rate limiting")
        assertTrue(output.locked)
    }
}
