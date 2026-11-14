package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.cc1101.CC1101_DEFAULT_END_MHZ
import com.swp81x.nrsuite.core.cc1101.CC1101_DEFAULT_START_MHZ
import com.swp81x.nrsuite.core.cc1101.appendBoundedCc1101Frame
import com.swp81x.nrsuite.core.cc1101.parseCc1101Pins
import com.swp81x.nrsuite.core.cc1101.parseCc1101SpectrumFrame
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.session.ConnectionState
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val CC1101_FEATURE = "cc1101"

private fun MainViewModel.cc1101FeatureAvailable(): Boolean {
    val connected = session?.state?.value as? ConnectionState.Connected ?: return false
    return CC1101_FEATURE in connected.features
}

private fun cc1101CommandError(response: JSONObject?): String {
    if (response == null) return "No command response from firmware."
    val code = response.optString("error").ifBlank {
        if (!response.optBoolean("ok", true)) response.optString("msg") else ""
    }.trim()
    val message = response.optString("msg").trim()
    return when {
        code == "module_slot_busy" ->
            "Another external module is active. Stop it before starting CC1101."
        code == "module_not_supported" ->
            "This firmware board profile does not support CC1101."
        code.isBlank() && message.isBlank() -> "CC1101 command failed."
        code.isBlank() -> message
        message.isBlank() || message.equals(code, ignoreCase = true) -> code
        else -> "$code ($message)"
    }
}

internal fun MainViewModel.refreshCc1101StatusImpl() {
    val activeSession = session ?: run {
        _cc1101.update {
            it.copy(
                supported = false,
                connected = false,
                streaming = false,
                starting = false,
                stopping = false,
                statusMessage = "Connect an NRSuite ESP32 with CC1101 support.",
            )
        }
        return
    }
    val supported = cc1101FeatureAvailable()
    _cc1101.update { it.copy(supported = supported) }
    if (!supported) {
        _cc1101.update {
            it.copy(
                connected = false,
                streaming = false,
                starting = false,
                stopping = false,
                errorMessage = "The connected firmware does not advertise CC1101 support.",
            )
        }
        return
    }
    scope.launch {
        try {
            val response = activeSession.sendCommand("CC1101_STATUS", timeoutMs = 8_000)
            if (response == null) {
                _cc1101.update { it.copy(errorMessage = "CC1101 status timed out.") }
                return@launch
            }
            applyCc1101Status(response)
        } catch (t: Throwable) {
            _cc1101.update {
                it.copy(errorMessage = t.message ?: "Could not read CC1101 status.")
            }
            appendLog("CC1101 status failed: ${t.message ?: t.javaClass.simpleName}", level = LogLevel.ERROR, tag = "cc1101")
        }
    }
}

internal fun MainViewModel.initCc1101Impl() {
    val activeSession = session ?: run {
        _cc1101.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!cc1101FeatureAvailable()) {
        _cc1101.update { it.copy(errorMessage = "Firmware does not advertise CC1101 support.") }
        return
    }
    if (_cc1101.value.starting || _cc1101.value.stopping) return
    _cc1101.update { it.copy(starting = true, errorMessage = null, statusMessage = "Detecting CC1101…") }
    scope.launch {
        try {
            val response = activeSession.sendCommand("CC1101_INIT", timeoutMs = 10_000)
            applyCc1101Status(response)
            if (response?.optBoolean("ok") == true) {
                _cc1101.update { it.copy(statusMessage = "CC1101 detected; radio idle.") }
                appendLog("CC1101 detected; radio idle.", tag = "cc1101")
                addHistory("cc1101", "CC1101 detected", HistoryLevel.SUCCESS)
            } else {
                val message = cc1101CommandError(response)
                _cc1101.update { it.copy(errorMessage = message, statusMessage = null) }
                appendLog("CC1101 initialization failed: $message", level = LogLevel.ERROR, tag = "cc1101")
            }
        } catch (t: Throwable) {
            _cc1101.update { it.copy(errorMessage = t.message ?: "CC1101 initialization failed.") }
            appendLog("CC1101 initialization failed: ${t.message ?: t.javaClass.simpleName}", level = LogLevel.ERROR, tag = "cc1101")
        } finally {
            _cc1101.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.startCc1101SpectrumImpl() {
    val activeSession = session ?: run {
        _cc1101.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!cc1101FeatureAvailable()) {
        _cc1101.update { it.copy(errorMessage = "Firmware does not advertise CC1101 support.") }
        return
    }
    if (_cc1101.value.streaming || _cc1101.value.starting || _cc1101.value.stopping) return
    val token = ++cc1101OperationToken
    _cc1101.update {
        it.copy(
            streaming = true,
            starting = true,
            stopping = false,
            errorMessage = null,
            statusMessage = "Starting CC1101 spectrum stream…",
            frames = emptyList(),
            latestFrame = null,
        )
    }
    scope.launch {
        try {
            val args = JSONObject()
                .put("start_mhz", CC1101_DEFAULT_START_MHZ.toDouble())
                .put("end_mhz", CC1101_DEFAULT_END_MHZ.toDouble())
                .put("settle_ms", 2)
                .put("frame_ms", 250)
            val response = activeSession.sendCommand("CC1101_SPECTRUM_START", args, timeoutMs = 8_000)
            if (token != cc1101OperationToken) return@launch
            applyCc1101Status(response)
            if (response?.optBoolean("ok") == true) {
                _cc1101.update {
                    it.copy(
                        streaming = true,
                        starting = false,
                        stopping = false,
                        errorMessage = null,
                        statusMessage = "Live CC1101 spectrum running.",
                    )
                }
                appendLog("CC1101 spectrum stream started.", tag = "cc1101")
                addHistory("cc1101", "CC1101 spectrum stream started", HistoryLevel.INFO)
            } else {
                val message = cc1101CommandError(response)
                _cc1101.update {
                    it.copy(
                        streaming = false,
                        starting = false,
                        errorMessage = message,
                        statusMessage = null,
                    )
                }
                appendLog("CC1101 spectrum start failed: $message", level = LogLevel.ERROR, tag = "cc1101")
            }
        } catch (t: Throwable) {
            if (token == cc1101OperationToken) {
                _cc1101.update {
                    it.copy(
                        streaming = false,
                        starting = false,
                        errorMessage = t.message ?: "CC1101 spectrum start failed.",
                    )
                }
                appendLog("CC1101 spectrum start failed: ${t.message ?: t.javaClass.simpleName}", level = LogLevel.ERROR, tag = "cc1101")
            }
        } finally {
            updateForegroundService()
        }
    }
    updateForegroundService()
}

internal fun MainViewModel.stopCc1101Impl(showStatus: Boolean = true) {
    if (_cc1101.value.stopping) return
    val token = ++cc1101OperationToken
    val activeSession = session
    val shouldStop = _cc1101.value.running || _cc1101.value.initialized || _cc1101.value.connected
    _cc1101.update {
        it.copy(streaming = false, starting = false, stopping = shouldStop)
    }
    if (activeSession == null || !shouldStop) {
        updateForegroundService()
        return
    }
    scope.launch {
        try {
            val response = activeSession.sendCommand("CC1101_STOP", timeoutMs = 6_000)
            if (token == cc1101OperationToken && response != null) applyCc1101Status(response)
            if (showStatus && token == cc1101OperationToken) {
                _cc1101.update { it.copy(statusMessage = "CC1101 stopped.") }
                appendLog("CC1101 stopped.", tag = "cc1101")
            }
        } catch (t: Throwable) {
            if (showStatus && token == cc1101OperationToken) {
                appendLog("CC1101 stop failed: ${t.message ?: t.javaClass.simpleName}", level = LogLevel.ERROR, tag = "cc1101")
            }
        } finally {
            if (token == cc1101OperationToken) {
                _cc1101.update { it.copy(streaming = false, starting = false, stopping = false) }
            }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.refreshCc1101DiagnosticsImpl() {
    val activeSession = session ?: run {
        _cc1101.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!cc1101FeatureAvailable()) {
        _cc1101.update { it.copy(errorMessage = "Firmware does not advertise CC1101 support.") }
        return
    }
    if (_cc1101.value.starting || _cc1101.value.stopping) return
    _cc1101.update { it.copy(starting = true, errorMessage = null, statusMessage = "Running CC1101 diagnostics…") }
    scope.launch {
        try {
            val response = activeSession.sendCommand("CC1101_DIAG", timeoutMs = 10_000)
            applyCc1101Status(response)
            if (response?.optBoolean("ok") == true) {
                val text = buildString {
                    append("version=").append(response.optInt("version"))
                    append(" marcstate=0x").append(response.optInt("marcstate").toString(16).uppercase())
                    append(" pktstatus=0x").append(response.optInt("pktstatus").toString(16).uppercase())
                    append(" rssi=").append(response.optInt("rssi_dbm")).append(" dBm")
                }
                _cc1101.update { it.copy(diagnosticsText = text, statusMessage = "CC1101 diagnostics complete.") }
                appendLog("CC1101 diagnostics completed.", tag = "cc1101")
            } else {
                val message = cc1101CommandError(response)
                _cc1101.update { it.copy(errorMessage = message, diagnosticsText = null) }
                appendLog("CC1101 diagnostics failed: $message", level = LogLevel.ERROR, tag = "cc1101")
            }
        } catch (t: Throwable) {
            _cc1101.update { it.copy(errorMessage = t.message ?: "CC1101 diagnostics failed.") }
            appendLog("CC1101 diagnostics failed: ${t.message ?: t.javaClass.simpleName}", level = LogLevel.ERROR, tag = "cc1101")
        } finally {
            _cc1101.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.handleCc1101DisconnectedImpl() {
    ++cc1101OperationToken
    _cc1101.value = com.swp81x.nrsuite.core.cc1101.Cc1101UiState(
        statusMessage = "ESP32 disconnected. CC1101 stopped.",
    )
    updateForegroundService()
}

internal fun MainViewModel.handleCc1101SpectrumFrameImpl(event: JSONObject) {
    if (!_cc1101.value.streaming) return
    val frame = parseCc1101SpectrumFrame(event)
    _cc1101.update { state ->
        state.copy(
            supported = true,
            connected = true,
            streaming = true,
            activeBins = frame.activeBins,
            peakBin = frame.peakBin,
            peakFreqMhz = frame.peakFreqMhz,
            peakRssiDbm = frame.peakRssiDbm,
            latestFrame = frame,
            frames = appendBoundedCc1101Frame(state.frames, frame),
            lastUpdatedAtMs = frame.receivedAtMs,
        )
    }
}

private fun MainViewModel.applyCc1101Status(json: JSONObject?) {
    if (json == null) return
    val pins = parseCc1101Pins(json.optJSONObject("pins"))
    val ok = json.optBoolean("ok", true)
    val message = json.optString("msg").ifBlank { json.optString("error") }
    _cc1101.update {
        it.copy(
            supported = true,
            connected = json.optBoolean("connected", it.connected),
            initialized = json.optBoolean("initialized", it.initialized),
            streaming = json.optBoolean("spectrum_streaming", it.streaming),
            version = json.optInt("version", it.version ?: -1).takeIf { value -> value >= 0 },
            startMhz = json.optDouble("start_mhz", it.startMhz.toDouble()).toFloat(),
            endMhz = json.optDouble("end_mhz", it.endMhz.toDouble()).toFloat(),
            bins = json.optInt("bins", it.bins),
            settleMs = json.optInt("settle_ms", it.settleMs),
            frameMs = json.optInt("frame_ms", it.frameMs),
            activeBins = json.optInt("active_bins", it.activeBins),
            peakBin = json.optInt("peak_bin", it.peakBin),
            peakFreqMhz = json.optDouble("peak_freq_mhz", it.peakFreqMhz.toDouble()).toFloat(),
            peakRssiDbm = json.optInt("peak_rssi_dbm", it.peakRssiDbm),
            pins = pins ?: it.pins,
            freeHeap = json.optLong("free_heap", -1L).takeIf { value -> value >= 0L }
                ?: it.freeHeap,
            largestBlock = json.optLong("largest_block", -1L).takeIf { value -> value >= 0L }
                ?: it.largestBlock,
            statusMessage = if (ok) it.statusMessage else it.statusMessage,
            errorMessage = if (!ok && message.isNotBlank()) message else null,
            lastUpdatedAtMs = System.currentTimeMillis(),
        )
    }
}
