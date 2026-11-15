package com.swp81x.nrsuite.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.swp81x.nrsuite.ui.theme.RemoteStatusCyan
import com.swp81x.nrsuite.ui.theme.StatusAmber
import com.swp81x.nrsuite.ui.theme.StatusGreen
import com.swp81x.nrsuite.ui.theme.StatusNeutral
import com.swp81x.nrsuite.ui.theme.StatusRed

/**
 * Generic activity state for module and category cards.
 *
 * ACTIVE     = foreground operation currently running
 * BACKGROUND = remote/background service is available or active
 * ATTENTION  = configured but unreachable/needs action
 * ERROR      = authentication or device mismatch failure
 */
enum class ModuleActivityState {
    IDLE,
    ACTIVE,
    BACKGROUND,
    ATTENTION,
    ERROR,
}

@Composable
fun moduleActivityColor(state: ModuleActivityState): Color = when (state) {
    ModuleActivityState.ACTIVE -> StatusGreen
    ModuleActivityState.BACKGROUND -> RemoteStatusCyan
    ModuleActivityState.ATTENTION -> StatusAmber
    ModuleActivityState.ERROR -> StatusRed
    ModuleActivityState.IDLE -> StatusNeutral
}
