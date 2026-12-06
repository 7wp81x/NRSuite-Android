package com.swp81x.nrsuite.core.terminal

import org.junit.Assert.assertFalse
import org.junit.Test

class TerminalSettingsDefaultsTest {
    @Test
    fun terminalLauncherCardIsHiddenOnHomeByDefault() {
        assertFalse(TerminalUiSettings().showLauncherOnHome)
    }
}
