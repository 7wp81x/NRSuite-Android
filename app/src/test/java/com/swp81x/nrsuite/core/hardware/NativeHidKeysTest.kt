package com.swp81x.nrsuite.core.hardware

import org.junit.Assert.*
import org.junit.Test

class NativeHidKeysTest {
    @Test fun usKeyboardUsesCorrectUsageAndShiftBits() {
        assertEquals(NativeHidKeys.Key(0,4),NativeHidKeys.character('a'))
        assertEquals(NativeHidKeys.Key(2,4),NativeHidKeys.character('A'))
        assertEquals(NativeHidKeys.Key(2,52),NativeHidKeys.character('"'))
        assertEquals(NativeHidKeys.Key(2,39),NativeHidKeys.character(')'))
        assertEquals(listOf(NativeHidKeys.Key(1),NativeHidKeys.Key(4),NativeHidKeys.Key(0,76)),NativeHidKeys.chord("CTRL ALT DELETE"))
    }
    @Test fun scriptsAreValidatedBeforeExecutionAndKeepTextSpaces() {
        val steps=NativeHidScript.parse("REM fixture\nSTRING a b\nDELAY 100\nENTER")
        assertEquals(5,steps.size);assertEquals(44,steps[1].keys.single().usage);assertEquals(100,steps[3].delayMs)
        assertTrue(runCatching { NativeHidScript.parse("STRING lab\nUNSUPPORTED_COMMAND") }.isFailure)
        assertTrue(runCatching { NativeHidScript.parse("DELAY 5000\nDELAY 5000") }.isFailure)
        assertTrue(runCatching { NativeHidKeys.character('\u2603') }.isFailure)
    }
}
