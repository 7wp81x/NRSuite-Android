package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.wifi.WifiBand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ContinuousScanMode {
    WIFI_SCAN,
    TARGETS,
    WPS_PIXIE,
    WPS_LOCK,
}

private const val CONTINUOUS_SCAN_INTERVAL_MS = 400L
private const val CONTINUOUS_SCAN_STALE_MS = 20_000L
private const val CONTINUOUS_SCAN_MIN_RSSI_DBM = -95
private const val CONTINUOUS_SCAN_IDLE_WAIT_MS = 12_000L
private const val CONTINUOUS_SCAN_SETTLE_MS = 350

internal fun MainViewModel.startContinuousWifiScanImpl(mode: ContinuousScanMode) {
    // Auto-scan preferences must be a silent no-op when no device is connected.
    if (session == null || _connectionState.value !is ConnectionState.Connected) {
        _wifiContinuousScanActive.value = false
        return
    }

    val active = activeRadioLabel()
    if (active != null && active != "WiFi Scan" && !continuousScanPausedForModule) {
        appendLog("Cannot start continuous scan while $active is active.", level = LogLevel.ERROR)
        return
    }

    if (continuousScanJob?.isActive == true &&
        continuousScanMode == mode &&
        _wifiContinuousScanActive.value
    ) {
        continuousScanUserStopped = false
        continuousScanPausedForModule = false
        continuousScanResumeAfterModule = false
        return
    }

    continuousScanUserStopped = false
    continuousScanPausedForModule = false
    continuousScanResumeAfterModule = false
    continuousScanMode = mode
    _wifiContinuousScanActive.value = true

    continuousScanJob = scope.launch {
        try {
            while (isActive &&
                _wifiContinuousScanActive.value &&
                continuousScanMode == mode &&
                !continuousScanPausedForModule &&
                session != null &&
                _connectionState.value is ConnectionState.Connected
            ) {
                when (mode) {
                    ContinuousScanMode.WIFI_SCAN ->
                        runContinuousSharedScanPass(_wifiBand.value, WifiScanDestination.WIFI)
                    ContinuousScanMode.TARGETS ->
                        runContinuousSharedScanPass(WifiBand.AUTO, WifiScanDestination.TARGETS)
                    ContinuousScanMode.WPS_PIXIE -> runContinuousWpsPixieScanPass()
                    ContinuousScanMode.WPS_LOCK -> runContinuousWpsLockScanPass()
                }

                var waited = 0L
                while (waited < CONTINUOUS_SCAN_INTERVAL_MS &&
                    isActive &&
                    _wifiContinuousScanActive.value &&
                    continuousScanMode == mode &&
                    !continuousScanPausedForModule
                ) {
                    delay(100)
                    waited += 100
                }
            }
        } finally {
            if (continuousScanMode == mode && !continuousScanPausedForModule) {
                _wifiContinuousScanActive.value = false
                continuousScanJob = null
            }
        }
    }
}

internal fun MainViewModel.stopContinuousWifiScanImpl(userInitiated: Boolean = true) {
    if (userInitiated) {
        continuousScanUserStopped = true
    }
    continuousScanPausedForModule = false
    continuousScanResumeAfterModule = false
    _wifiContinuousScanActive.value = false
}

internal fun MainViewModel.onContinuousScanScreenOpened(
    mode: ContinuousScanMode,
    autoStart: Boolean,
) {
    if (_wifiContinuousScanActive.value && continuousScanMode != mode) {
        stopContinuousWifiScanImpl(userInitiated = false)
    }
    continuousScanScreenMode = mode
    continuousScanScreenActive = true
    continuousScanUserStopped = false
    continuousScanPausedForModule = false
    continuousScanResumeAfterModule = false
    if (autoStart) {
        startContinuousWifiScanImpl(mode)
    }
}

internal fun MainViewModel.onContinuousScanScreenClosed(mode: ContinuousScanMode) {
    if (continuousScanScreenMode != mode) return
    continuousScanScreenActive = false
    continuousScanUserStopped = true
    continuousScanPausedForModule = false
    continuousScanResumeAfterModule = false
    _wifiContinuousScanActive.value = false
}

internal fun MainViewModel.onContinuousScanAppBackgrounded() {
    continuousScanScreenActive = false
    continuousScanUserStopped = true
    continuousScanPausedForModule = false
    continuousScanResumeAfterModule = false
    _wifiContinuousScanActive.value = false
}

internal fun MainViewModel.onContinuousScanScreenForegrounded(mode: ContinuousScanMode) {
    if (continuousScanScreenMode == mode) {
        continuousScanScreenActive = true
    }
}

internal fun MainViewModel.onContinuousScanTargetSelected() {
    // Selection does not stop scanning; the module start action pauses it.
}

/**
 * Defers a module start until any active one-shot scan or continuous scan pass
 * has fully released the radio. Returns true when the action was deferred.
 */
internal fun MainViewModel.deferStartUntilContinuousScanStopped(
    requested: String,
    action: () -> Unit,
): Boolean {
    val loopActive = _wifiContinuousScanActive.value && !continuousScanPausedForModule
    val scanBusy = _scanning.value ||
        _wpsPixieLive.value.scanning ||
        _wpsLockDetector.value.scanning ||
        continuousScanJob?.isActive == true
    if (!loopActive && !scanBusy) return false

    _moduleStartPending.value = true
    if (loopActive) {
        continuousScanResumeAfterModule =
            _wifiResumeScanAfterModule.value && !continuousScanUserStopped
        continuousScanPausedForModule = true
        _wifiContinuousScanActive.value = false
    }

    scope.launch {
        try {
            var waited = 0L
            while (waited < CONTINUOUS_SCAN_IDLE_WAIT_MS &&
                (continuousScanJob?.isActive == true ||
                    _scanning.value ||
                    _wpsPixieLive.value.scanning ||
                    _wpsLockDetector.value.scanning)
            ) {
                delay(100)
                waited += 100
            }
            if (waited >= CONTINUOUS_SCAN_IDLE_WAIT_MS) {
                appendLog(
                    "Timed out waiting for WiFi scan to stop before starting $requested.",
                    level = LogLevel.ERROR,
                )
            }
            if (!continuousScanScreenActive) return@launch
            action()
        } finally {
            _moduleStartPending.value = false
        }
    }
    return true
}

internal fun MainViewModel.resumeContinuousScanAfterModuleImpl() {
    val moduleStillActive =
            _pmkidCaptureState.value.running ||
            _pmkidCaptureState.value.stopping ||
            _autoPmkidState.value.running ||
            _wifiAutoAuditState.value.running ||
            _sniffing.value ||
            _deauthRunning.value ||
            _portalRunning.value ||
            _portalStarting.value ||
            _wpsPixieLive.value.running ||
            _wpsPixieLive.value.autoPixieRunning ||
            _deauthDetectorRunning.value ||
            _clientPresenceRunning.value
    if (moduleStillActive) return

    val mode = continuousScanMode
    val shouldResume = continuousScanPausedForModule &&
        continuousScanResumeAfterModule &&
        !continuousScanUserStopped &&
        _wifiResumeScanAfterModule.value &&
        continuousScanScreenActive &&
        mode != null
    continuousScanPausedForModule = false
    continuousScanResumeAfterModule = false
    if (shouldResume && mode != null) {
        startContinuousWifiScanImpl(mode)
    }
}

private suspend fun MainViewModel.runContinuousSharedScanPass(
    band: WifiBand,
    destination: WifiScanDestination,
) {
    waitForAnyScanPassToFinish()
    if (!_wifiContinuousScanActive.value || continuousScanPausedForModule) return
    scanWifiInternalImpl(
        band,
        destination,
        preserveExisting = true,
        settleMsOverride = CONTINUOUS_SCAN_SETTLE_MS,
    )
    while (_wifiContinuousScanActive.value &&
        !continuousScanPausedForModule &&
        _scanning.value
    ) {
        delay(100)
    }
    pruneSharedContinuousScanResults()
}

private suspend fun MainViewModel.runContinuousWpsPixieScanPass() {
    waitForAnyScanPassToFinish()
    if (!_wifiContinuousScanActive.value || continuousScanPausedForModule) return
    scanWpsTargetsOnceImpl(preserveExisting = true)
    while (_wifiContinuousScanActive.value &&
        !continuousScanPausedForModule &&
        _wpsPixieLive.value.scanning
    ) {
        delay(100)
    }
}

private suspend fun MainViewModel.runContinuousWpsLockScanPass() {
    waitForAnyScanPassToFinish()
    if (!_wifiContinuousScanActive.value || continuousScanPausedForModule) return
    startWpsLockScanOnceImpl(preserveExisting = true)
    while (_wifiContinuousScanActive.value &&
        !continuousScanPausedForModule &&
        _wpsLockDetector.value.scanning
    ) {
        delay(100)
    }
}

private suspend fun MainViewModel.waitForAnyScanPassToFinish() {
    var waited = 0L
    while (waited < CONTINUOUS_SCAN_IDLE_WAIT_MS &&
        (_scanning.value ||
            _wpsPixieLive.value.scanning ||
            _wpsLockDetector.value.scanning)
    ) {
        delay(100)
        waited += 100
    }
}

private fun MainViewModel.pruneSharedContinuousScanResults() {
    val now = System.currentTimeMillis()
    _networks.update { current ->
        current
            .filter {
                it.optLong("last_seen_ms", now) >= now - CONTINUOUS_SCAN_STALE_MS &&
                    it.optInt("rssi", -100) >= CONTINUOUS_SCAN_MIN_RSSI_DBM
            }
            .sortedByDescending { it.optInt("rssi", -999) }
    }
}
