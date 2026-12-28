package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.swp81x.nrsuite.ContinuousScanMode
import com.swp81x.nrsuite.MainViewModel
import com.swp81x.nrsuite.onContinuousScanAppBackgrounded
import com.swp81x.nrsuite.onContinuousScanScreenClosed
import com.swp81x.nrsuite.onContinuousScanScreenForegrounded
import com.swp81x.nrsuite.onContinuousScanScreenOpened

/**
 * Binds a target-selection screen to the foreground continuous scanner:
 * optionally starts scanning on open, stops on app background, and stops when
 * the screen leaves composition.
 */
@Composable
internal fun ContinuousScanRouteEffect(
    viewModel: MainViewModel,
    mode: ContinuousScanMode,
    enabled: Boolean = true,
    autoStartAllowed: Boolean = true,
) {
    val autoScanOnOpen by viewModel.wifiAutoScanOnOpen.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(enabled, autoScanOnOpen, autoStartAllowed) {
        if (enabled) {
            viewModel.onContinuousScanScreenOpened(
                mode = mode,
                autoStart = autoScanOnOpen && autoStartAllowed,
            )
        }
    }

    DisposableEffect(lifecycleOwner, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onContinuousScanAppBackgrounded()
                Lifecycle.Event.ON_START -> viewModel.onContinuousScanScreenForegrounded(mode)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (enabled) {
                viewModel.onContinuousScanScreenClosed(mode)
            }
        }
    }
}
