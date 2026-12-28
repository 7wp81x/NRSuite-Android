package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.defense.OuiRuleAction
import com.swp81x.nrsuite.core.defense.matchOuiRule
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.wps.BssidLockSnapshot
import com.swp81x.nrsuite.core.wps.WpsLockAccessPoint
import com.swp81x.nrsuite.core.wps.WpsLockObservationSource
import com.swp81x.nrsuite.core.wps.shouldRetryWpsTargetScan
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

internal fun MainViewModel.startWpsLockScanImpl() {
    startWpsLockScanOnceImpl(preserveExisting = false)
}

internal fun MainViewModel.startWpsLockScanOnceImpl(preserveExisting: Boolean) {
    val activeSession = session
    if (activeSession == null) {
        appendLog("WPS Lock Detector: connect to a device before scanning.", level = LogLevel.ERROR)
        _toastMessage.value = "Connect a device before scanning."
        return
    }
    if (_wpsLockDetector.value.scanning) return
    if (!ensureRadioIdle("WPS Lock Detector")) return

    wpsLockScanJob?.cancel()
    wpsLockScanBatchSeen.clear()
    _wpsLockDetector.update { state ->
        if (preserveExisting) {
            state.copy(scanning = true, error = null)
        } else {
            state.copy(
                scanning = true,
                accessPoints = emptyList(),
                error = null,
            )
        }
    }
    if (!preserveExisting) {
        appendLog("WPS Lock Detector: scanning for WPS-enabled access points...")
    }
    updateForegroundService()

    wpsLockScanJob = scope.launch(Dispatchers.IO) {
        var success = false
        try {
            val scan = runWpsLockScanWithRecovery(activeSession, destination = null)
            val visibleCount = _wpsLockDetector.value.accessPoints.size
            if (scan.response?.optBoolean("ok") == true) {
                success = true
                if (shouldRetryWpsTargetScan(scan.reportedCount, scan.receivedCount)) {
                    appendLog(
                        "WPS Lock Detector: scan returned ${scan.reportedCount} WPS AP(s) but only " +
                            "${scan.receivedCount} complete result(s) arrived" +
                            (scan.transportError?.let { " ($it)" } ?: "") +
                            "; kept $visibleCount partial AP(s).",
                        level = LogLevel.ERROR,
                    )
                } else if (!preserveExisting) {
                    appendLog("WPS Lock Detector: scan complete (${scan.reportedCount} WPS AP(s)).")
                }
            } else {
                val message = scan.response?.optString("msg")?.takeIf { it.isNotBlank() }
                    ?: scan.response?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "scan timed out"
                _wpsLockDetector.update { it.copy(error = message) }
                appendLog("WPS Lock Detector: scan failed: $message", level = LogLevel.ERROR)
                _toastMessage.value = "WPS lock scan failed: $message"
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            val message = error.message ?: error.javaClass.simpleName
            _wpsLockDetector.update { it.copy(error = message) }
            appendLog("WPS Lock Detector: scan failed: $message", level = LogLevel.ERROR)
            _toastMessage.value = "WPS lock scan failed: $message"
        } finally {
            val seen = wpsLockScanBatchSeen.toSet()
            _wpsLockDetector.update { state ->
                val filtered = if (preserveExisting && success) {
                    state.accessPoints.filter { it.bssid.uppercase() in seen && it.rssi >= -95 }
                } else {
                    state.accessPoints
                }
                state.copy(
                    scanning = false,
                    accessPoints = filtered.sortedByDescending { it.rssi },
                    lastScanAtMs = if (success) System.currentTimeMillis() else state.lastScanAtMs,
                )
            }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.handleWpsLockApEventImpl(
    event: JSONObject,
    destination: WifiScanDestination? = wifiScanDestination,
    allowNonWps: Boolean = false,
) {
    val bssid = event.optString("bssid").trim().uppercase()
    val channel = event.optInt("channel", 0)
    if (bssid.isBlank() || channel <= 0) return
    wpsLockScanBatchSeen.add(bssid.uppercase())
    val vendor = ouiDatabaseRepository.lookup(bssid)?.vendor
    val ouiRule = matchOuiRule(bssid, _ouiRules.value)

    // WPS_LOCK_SCAN is WPS-only by default. WPS Pixie may explicitly request
    // non-WPS records so its WPS-only filter can be switched off. Those rows
    // are display-only candidates and are never passed into WPS lock state.
    if (!event.optBoolean("wps", true)) {
        if (!allowNonWps) return
        val nonWpsTarget = NetworkTarget(
            ssid = event.optString("ssid").ifBlank { "(hidden)" },
            bssid = bssid,
            channel = channel,
            rssi = event.optInt("rssi", -127),
            security = event.optString("security", "?"),
            wps = false,
            vendor = vendor,
            ouiWhitelisted = ouiRule?.action == OuiRuleAction.WHITELIST,
            ouiBlacklisted = ouiRule?.action == OuiRuleAction.BLACKLIST,
        )
        if (destination == WifiScanDestination.WPS) {
            _wpsPixieLive.update { state ->
                state.copy(
                    targets = (state.targets.filterNot {
                        it.bssid.equals(bssid, ignoreCase = true)
                    } + nonWpsTarget).sortedByDescending { it.rssi },
                )
            }
        }
        return
    }
    val ap = WpsLockAccessPoint(
        ssid = event.optString("ssid").ifBlank { "(hidden)" },
        bssid = bssid,
        channel = channel,
        rssi = event.optInt("rssi", -127),
        security = event.optString("security", "?"),
        wpsParsed = event.optBoolean("wps_parsed", true),
        lockReported = event.optBoolean("lock_reported", false),
        apSetupLocked = event.optBoolean("ap_setup_locked", false),
        wpsVersion = event.optInt("wps_version", 0),
        configMethods = event.optInt("config_methods", 0),
        selectedRegistrar = event.optBoolean("selected_registrar", false),
        lastSeenMs = event.optLong("last_seen_ms", System.currentTimeMillis()),
        vendor = vendor,
        ouiWhitelisted = ouiRule?.action == OuiRuleAction.WHITELIST,
        ouiBlacklisted = ouiRule?.action == OuiRuleAction.BLACKLIST,
    )
    _wpsLockDetector.update { state ->
        state.copy(
            accessPoints = (state.accessPoints.filterNot {
                it.bssid.equals(bssid, ignoreCase = true)
            } + ap).sortedByDescending { it.rssi },
        )
    }
    if (destination == WifiScanDestination.WPS) {
        observeWpsLockScanTargetImpl(ap)
    }
    if (destination == WifiScanDestination.WPS_ATTEMPT_TARGETS) {
        val target = NetworkTarget(
            ssid = ap.ssid,
            bssid = ap.bssid,
            channel = ap.channel,
            rssi = ap.rssi,
            security = ap.security,
            wps = true,
            vendor = ap.vendor,
            ouiWhitelisted = ap.ouiWhitelisted,
            ouiBlacklisted = ap.ouiBlacklisted,
            wpsLockState = ap.lockState,
        )
        _wpsAttemptDetector.update { state ->
            state.copy(
                scanCandidates = (state.scanCandidates.filterNot {
                    it.bssid.equals(ap.bssid, ignoreCase = true)
                } + target).sortedByDescending { it.rssi },
                lockSnapshots = state.lockSnapshots + (
                    ap.bssid to BssidLockSnapshot(
                        state = ap.lockState,
                        lockReported = ap.lockReported,
                        wpsParsed = ap.wpsParsed,
                        source = WpsLockObservationSource.WPS_LOCK_SCAN,
                        receivedAtElapsedMs = android.os.SystemClock.elapsedRealtime(),
                    )
                ),
            )
        }
    }
}

internal fun MainViewModel.resetWpsLockDetectorImpl() {
    wpsLockScanJob?.cancel()
    wpsLockScanJob = null
    _wpsLockDetector.value = com.swp81x.nrsuite.core.wps.WpsLockDetectorUiState()
}
