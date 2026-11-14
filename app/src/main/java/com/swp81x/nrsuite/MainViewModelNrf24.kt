package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.nrf24.Nrf24Pins
import com.swp81x.nrsuite.core.nrf24.appendBoundedNrf24MonitorBucket
import com.swp81x.nrsuite.core.nrf24.isValidNrf24Address
import com.swp81x.nrsuite.core.nrf24.normalizeNrf24Address
import com.swp81x.nrsuite.core.nrf24.parseNrf24MonitorBucket
import com.swp81x.nrsuite.core.nrf24.parseNrf24MonitorComplete
import com.swp81x.nrsuite.core.nrf24.parseNrf24Packet
import com.swp81x.nrsuite.core.nrf24.parseNrf24ScanResult
import com.swp81x.nrsuite.core.nrf24.prependBoundedNrf24Packet
import com.swp81x.nrsuite.core.nrf24.sanitizeNrf24Channel
import com.swp81x.nrsuite.core.nrf24.sanitizeNrf24PayloadSize
import com.swp81x.nrsuite.core.session.ConnectionState
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val NRF24_FEATURE = "nrf24"

private fun MainViewModel.nrf24FeatureAvailable(): Boolean {
    val connected = session?.state?.value as? ConnectionState.Connected ?: return false
    return NRF24_FEATURE in connected.features
}

private fun nrf24CommandError(response: JSONObject?): String {
    if (response == null) return "No command response from firmware."
    val code = response.optString("error").ifBlank {
        if (!response.optBoolean("ok", true)) response.optString("msg") else ""
    }.trim()
    val message = response.optString("msg").trim()
    return when {
        code == "module_slot_busy" ->
            "Another external module is active. Stop it before starting NRF24."
        code == "module_not_supported" ->
            "This firmware board profile does not support NRF24."
        code == "insufficient_heap" ->
            "Not enough heap to start NRF24. $message"
        code.isBlank() && message.isBlank() -> "NRF24 command failed."
        code.isBlank() -> message
        message.isBlank() || message.equals(code, ignoreCase = true) -> code
        else -> "$code ($message)"
    }
}

internal fun MainViewModel.refreshNrf24StatusImpl() {
    val activeSession = session ?: run {
        _nrf24.update {
            it.copy(
                supported = false,
                connected = false,
                listening = false,
                scanning = false,
                monitoring = false,
                statusMessage = "Connect an NRSuite ESP32 with NRF24 support.",
            )
        }
        return
    }
    val supported = nrf24FeatureAvailable()
    _nrf24.update { it.copy(supported = supported) }
    if (!supported) {
        _nrf24.update {
            it.copy(
                connected = false,
                listening = false,
                scanning = false,
                monitoring = false,
                errorMessage = "The connected firmware does not advertise NRF24 support.",
            )
        }
        return
    }
    scope.launch {
        try {
            val response = activeSession.sendCommand("NRF24_STATUS", timeoutMs = 8_000)
            if (response == null) {
                _nrf24.update { it.copy(errorMessage = "NRF24 status timed out.") }
                return@launch
            }
            applyNrf24Status(response)
        } catch (t: Throwable) {
            _nrf24.update {
                it.copy(errorMessage = t.message ?: "Could not read NRF24 status.")
            }
            appendLog(
                "NRF24 status failed: ${t.message ?: t.javaClass.simpleName}",
                level = LogLevel.ERROR,
                tag = "nrf24",
            )
        }
    }
}

internal fun MainViewModel.initNrf24Impl() {
    val activeSession = session ?: run {
        _nrf24.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!nrf24FeatureAvailable()) {
        _nrf24.update { it.copy(errorMessage = "Firmware does not advertise NRF24 support.") }
        return
    }
    if (_nrf24.value.starting) return
    _nrf24.update { it.copy(starting = true, errorMessage = null, statusMessage = "Detecting NRF24…") }
    scope.launch {
        try {
            val response = activeSession.sendCommand("NRF24_INIT", timeoutMs = 10_000)
            applyNrf24Status(response)
            if (response?.optBoolean("ok") == true) {
                appendLog("NRF24 initialized.", tag = "nrf24")
                addHistory("nrf24", "NRF24 initialized", HistoryLevel.SUCCESS)
            } else {
                val message = nrf24CommandError(response)
                _nrf24.update { it.copy(errorMessage = message, statusMessage = null) }
                appendLog("NRF24 initialization failed: $message", level = LogLevel.ERROR, tag = "nrf24")
            }
        } catch (t: Throwable) {
            _nrf24.update { it.copy(errorMessage = t.message ?: "NRF24 initialization failed.") }
            appendLog(
                "NRF24 initialization failed: ${t.message ?: t.javaClass.simpleName}",
                level = LogLevel.ERROR,
                tag = "nrf24",
            )
        } finally {
            _nrf24.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.startNrf24ListeningImpl(
    channel: Int,
    rate: String,
    address: String,
    payloadSize: Int,
    dynamicPayload: Boolean,
) {
    val activeSession = session ?: run {
        _nrf24.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!nrf24FeatureAvailable()) {
        _nrf24.update { it.copy(errorMessage = "Firmware does not advertise NRF24 support.") }
        return
    }
    val normalizedAddress = normalizeNrf24Address(address)
    if (!isValidNrf24Address(normalizedAddress)) {
        _nrf24.update { it.copy(errorMessage = "NRF24 address must be 5 bytes (10 hex characters).") }
        return
    }
    if (_nrf24.value.starting || _nrf24.value.listening) return

    val safeChannel = sanitizeNrf24Channel(channel)
    val safePayload = sanitizeNrf24PayloadSize(payloadSize)
    _nrf24.update {
        it.copy(
            starting = true,
            stopping = false,
            scanning = false,
            monitoring = false,
            channel = safeChannel,
            rate = rate,
            address = normalizedAddress,
            payloadSize = safePayload,
            dynamicPayload = dynamicPayload,
            errorMessage = null,
            statusMessage = "Starting NRF24 listener…",
        )
    }
    scope.launch {
        try {
            val args = JSONObject()
                .put("channel", safeChannel)
                .put("rate", rate)
                .put("address", normalizedAddress)
                .put("payload_size", safePayload)
                .put("dynamic_payload", dynamicPayload)
            val response = activeSession.sendCommand("NRF24_START", args, timeoutMs = 12_000)
            applyNrf24Status(response)
            if (response?.optBoolean("ok") == true) {
                _nrf24.update {
                    it.copy(
                        listening = true,
                        starting = false,
                        statusMessage = "Listening on channel $safeChannel · $rate.",
                    )
                }
                appendLog("NRF24 listening on channel $safeChannel ($rate).", tag = "nrf24")
                addHistory("nrf24", "NRF24 listener started on channel $safeChannel", HistoryLevel.SUCCESS)
            } else {
                val message = nrf24CommandError(response)
                _nrf24.update { it.copy(listening = false, errorMessage = message, statusMessage = null) }
                appendLog("NRF24 start failed: $message", level = LogLevel.ERROR, tag = "nrf24")
            }
        } catch (t: Throwable) {
            _nrf24.update {
                it.copy(listening = false, errorMessage = t.message ?: "NRF24 start failed.")
            }
            appendLog(
                "NRF24 start failed: ${t.message ?: t.javaClass.simpleName}",
                level = LogLevel.ERROR,
                tag = "nrf24",
            )
        } finally {
            _nrf24.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.stopNrf24Impl(showStatus: Boolean = true) {
    val activeSession = session
    val current = _nrf24.value
    val shouldStop = current.running || current.initialized || current.connected
    _nrf24.update {
        it.copy(
            listening = false,
            scanning = false,
            monitoring = false,
            starting = false,
        )
    }
    if (activeSession == null || !shouldStop) {
        updateForegroundService()
        return
    }
    if (_nrf24.value.stopping) return
    _nrf24.update { it.copy(stopping = true) }
    scope.launch {
        try {
            val response = activeSession.sendCommand("NRF24_STOP", timeoutMs = 6_000)
            if (response != null) applyNrf24Status(response)
            if (showStatus) {
                _nrf24.update { it.copy(statusMessage = "NRF24 stopped.") }
                appendLog("NRF24 stopped.", tag = "nrf24")
            }
        } catch (t: Throwable) {
            if (showStatus) {
                appendLog(
                    "NRF24 stop failed: ${t.message ?: t.javaClass.simpleName}",
                    level = LogLevel.ERROR,
                    tag = "nrf24",
                )
            }
        } finally {
            _nrf24.update {
                it.copy(
                    stopping = false,
                    listening = false,
                    scanning = false,
                    monitoring = false,
                    starting = false,
                )
            }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.scanNrf24Impl(
    dwellMs: Int = 5,
    sampleIntervalMs: Int = 2,
    passes: Int = 1,
    includeCarrier: Boolean = false,
) {
    val activeSession = session ?: run {
        _nrf24.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!nrf24FeatureAvailable()) {
        _nrf24.update { it.copy(errorMessage = "Firmware does not advertise NRF24 support.") }
        return
    }
    if (_nrf24.value.scanning || _nrf24.value.starting) return
    _nrf24.update {
        it.copy(
            scanning = true,
            starting = true,
            listening = false,
            monitoring = false,
            errorMessage = null,
            statusMessage = "Scanning NRF24 channels…",
            scanResult = null,
            liveScanChannels = emptyList(),
        )
    }
    scope.launch {
        try {
            val args = JSONObject()
                .put("dwell_ms", dwellMs.coerceIn(2, 1_000))
                .put("sample_interval_ms", sampleIntervalMs.coerceIn(1, 1_000))
                .put("passes", passes.coerceIn(1, 50))
                .put("include_carrier", includeCarrier)
                .put("emit_events", true)
            val response = activeSession.sendCommand("NRF24_SCAN", args, timeoutMs = 15_000)
            applyNrf24Status(response)
            if (response?.optBoolean("ok") == true) {
                _nrf24.update {
                    it.copy(
                        scanning = true,
                        statusMessage = "Scanning channels 0–125…",
                    )
                }
                appendLog("NRF24 channel scan started.", tag = "nrf24")
                addHistory("nrf24", "NRF24 channel scan started", HistoryLevel.INFO)
            } else {
                val message = nrf24CommandError(response)
                _nrf24.update { it.copy(scanning = false, errorMessage = message, statusMessage = null) }
                appendLog("NRF24 scan failed: $message", level = LogLevel.ERROR, tag = "nrf24")
            }
        } catch (t: Throwable) {
            _nrf24.update {
                it.copy(scanning = false, errorMessage = t.message ?: "NRF24 scan failed.")
            }
            appendLog(
                "NRF24 scan failed: ${t.message ?: t.javaClass.simpleName}",
                level = LogLevel.ERROR,
                tag = "nrf24",
            )
        } finally {
            _nrf24.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.monitorNrf24Impl(
    channel: Int,
    durationMs: Int = 10_000,
    bucketMs: Int = 500,
    sampleIntervalMs: Int = 1,
    rxWindowUs: Int = 200,
) {
    val activeSession = session ?: run {
        _nrf24.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!nrf24FeatureAvailable()) {
        _nrf24.update { it.copy(errorMessage = "Firmware does not advertise NRF24 support.") }
        return
    }
    if (_nrf24.value.monitoring || _nrf24.value.starting) return
    val safeChannel = sanitizeNrf24Channel(channel)
    _nrf24.update {
        it.copy(
            monitoring = true,
            starting = true,
            listening = false,
            scanning = false,
            channel = safeChannel,
            monitorBuckets = emptyList(),
            lastMonitor = null,
            errorMessage = null,
            statusMessage = "Monitoring channel $safeChannel…",
        )
    }
    scope.launch {
        try {
            val args = JSONObject()
                .put("channel", safeChannel)
                .put("duration_ms", durationMs.coerceIn(100, 600_000))
                .put("bucket_ms", bucketMs.coerceIn(0, 5_000))
                .put("sample_interval_ms", sampleIntervalMs.coerceIn(1, 1_000))
                .put("rx_window_us", rxWindowUs.coerceIn(50, 5_000))
            val response = activeSession.sendCommand("NRF24_MONITOR", args, timeoutMs = 12_000)
            applyNrf24Status(response)
            if (response?.optBoolean("ok") == true) {
                _nrf24.update {
                    it.copy(monitoring = true, statusMessage = "Monitoring channel $safeChannel…")
                }
                appendLog("NRF24 channel monitor started on $safeChannel.", tag = "nrf24")
                addHistory("nrf24", "NRF24 channel monitor started on $safeChannel", HistoryLevel.INFO)
            } else {
                val message = nrf24CommandError(response)
                _nrf24.update { it.copy(monitoring = false, errorMessage = message, statusMessage = null) }
                appendLog("NRF24 monitor failed: $message", level = LogLevel.ERROR, tag = "nrf24")
            }
        } catch (t: Throwable) {
            _nrf24.update {
                it.copy(monitoring = false, errorMessage = t.message ?: "NRF24 monitor failed.")
            }
            appendLog(
                "NRF24 monitor failed: ${t.message ?: t.javaClass.simpleName}",
                level = LogLevel.ERROR,
                tag = "nrf24",
            )
        } finally {
            _nrf24.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.refreshNrf24DiagnosticsImpl() {
    val activeSession = session ?: run {
        _nrf24.update { it.copy(errorMessage = "Connect an NRSuite ESP32 first.") }
        return
    }
    if (!nrf24FeatureAvailable()) {
        _nrf24.update { it.copy(errorMessage = "Firmware does not advertise NRF24 support.") }
        return
    }
    _nrf24.update { it.copy(starting = true, errorMessage = null, statusMessage = "Running NRF24 diagnostics…") }
    scope.launch {
        try {
            val response = activeSession.sendCommand("NRF24_DIAG", timeoutMs = 10_000)
            applyNrf24Status(response)
            if (response?.optBoolean("ok") == true) {
                val registers = response.optJSONObject("registers")
                _nrf24.update {
                    it.copy(
                        diagnosticsText = buildString {
                            append("diag_ok=").append(response.optBoolean("diag_ok"))
                            append(" spi_ok=").append(response.optBoolean("spi_ok"))
                            append(" setup_aw_ok=").append(response.optBoolean("setup_aw_ok"))
                            registers?.let { raw ->
                                raw.keys().asSequence().sorted().forEach { key ->
                                    append('\n').append(key).append("=0x")
                                        .append(raw.optInt(key).toString(16).uppercase())
                                }
                            }
                        },
                        statusMessage = "NRF24 diagnostics complete.",
                    )
                }
                appendLog("NRF24 diagnostics completed.", tag = "nrf24")
            } else {
                val message = nrf24CommandError(response)
                _nrf24.update { it.copy(errorMessage = message, diagnosticsText = null) }
                appendLog("NRF24 diagnostics failed: $message", level = LogLevel.ERROR, tag = "nrf24")
            }
        } catch (t: Throwable) {
            _nrf24.update {
                it.copy(errorMessage = t.message ?: "NRF24 diagnostics failed.")
            }
            appendLog(
                "NRF24 diagnostics failed: ${t.message ?: t.javaClass.simpleName}",
                level = LogLevel.ERROR,
                tag = "nrf24",
            )
        } finally {
            _nrf24.update { it.copy(starting = false) }
            updateForegroundService()
        }
    }
}

internal fun MainViewModel.clearNrf24PacketsImpl() {
    _nrf24.update { it.copy(packets = emptyList(), packetCount = 0L) }
}

internal fun MainViewModel.clearNrf24ScanImpl() {
    _nrf24.update {
        it.copy(
            scanResult = null,
            liveScanChannels = emptyList(),
            monitorBuckets = emptyList(),
            lastMonitor = null,
            lastEventType = null,
            lastEventJson = null,
            recentEvents = emptyList(),
        )
    }
}

internal fun MainViewModel.handleNrf24DisconnectedImpl() {
    val wasActive = _nrf24.value.running
    _nrf24.value = com.swp81x.nrsuite.core.nrf24.Nrf24UiState(
        statusMessage = if (wasActive) "ESP32 disconnected. NRF24 stopped." else null,
    )
    if (wasActive) {
        appendLog("ESP32 disconnected; NRF24 stopped.", level = LogLevel.ERROR, tag = "nrf24")
        updateForegroundService()
    }
}

internal fun MainViewModel.handleNrf24EventImpl(event: JSONObject) {
    val eventType = event.optString("type")
    val eventText = event.toString().take(2_000)
    _nrf24.update {
        it.copy(
            lastEventType = eventType,
            lastEventJson = eventText,
            recentEvents = (it.recentEvents + "[$eventType] $eventText").takeLast(80),
            lastUpdatedAtMs = System.currentTimeMillis(),
        )
    }
    when (eventType) {
        "nrf24_packet" -> handleNrf24PacketEvent(event)
        "nrf24_channel" -> {
            val hit = com.swp81x.nrsuite.core.nrf24.Nrf24LiveChannel(
                channel = event.optInt("channel", -1).coerceIn(0, 125),
                rpd = event.optBoolean("rpd", false),
                carrier = event.optBoolean("carrier", false),
                pass = event.optInt("pass", 0),
            )
            _nrf24.update { state ->
                val updated = state.liveScanChannels
                    .filterNot { it.channel == hit.channel }
                    .plus(hit)
                    .sortedBy { it.channel }
                    .take(126)
                state.copy(
                    supported = true,
                    scanning = true,
                    liveScanChannels = updated,
                    lastUpdatedAtMs = System.currentTimeMillis(),
                )
            }
        }
        "nrf24_monitor_bucket" -> handleNrf24MonitorBucket(event)
        "nrf24_monitor_complete" -> handleNrf24MonitorComplete(event)
        "nrf24_scan_complete" -> handleNrf24ScanComplete(event)
    }
}

private fun MainViewModel.handleNrf24PacketEvent(event: JSONObject) {
    val packet = parseNrf24Packet(event)
    _nrf24.update {
        it.copy(
            supported = true,
            connected = true,
            listening = true,
            scanning = false,
            monitoring = false,
            packetCount = maxOf(it.packetCount, packet.counter),
            packets = prependBoundedNrf24Packet(it.packets, packet),
            lastUpdatedAtMs = packet.receivedAtMs,
            statusMessage = null,
        )
    }
}

private fun MainViewModel.handleNrf24MonitorBucket(event: JSONObject) {
    val bucket = parseNrf24MonitorBucket(event)
    _nrf24.update {
        it.copy(
            supported = true,
            monitoring = true,
            monitorBuckets = appendBoundedNrf24MonitorBucket(it.monitorBuckets, bucket),
            lastUpdatedAtMs = bucket.receivedAtMs,
        )
    }
}

private fun MainViewModel.handleNrf24MonitorComplete(event: JSONObject) {
    val complete = parseNrf24MonitorComplete(event)
    _nrf24.update {
        it.copy(
            supported = true,
            monitoring = false,
            listening = event.optBoolean("listening", false),
            lastMonitor = complete,
            statusMessage = "Monitor complete on channel ${complete.channel}.",
            lastUpdatedAtMs = System.currentTimeMillis(),
        )
    }
    appendLog(
        "NRF24 monitor complete on ${complete.channel}: " +
            "${complete.rpdHits}/${complete.samples} RPD hits.",
        tag = "nrf24",
    )
    addHistory(
        "nrf24",
        "NRF24 monitor complete on channel ${complete.channel}",
        HistoryLevel.SUCCESS,
    )
    updateForegroundService()
}

private fun MainViewModel.handleNrf24ScanComplete(event: JSONObject) {
    val result = parseNrf24ScanResult(event)
    _nrf24.update {
        it.copy(
            supported = true,
            scanning = false,
            listening = event.optBoolean("listening", false),
            scanResult = result,
            liveScanChannels = result.channels
                .filter { it.score > 0 }
                .map {
                    com.swp81x.nrsuite.core.nrf24.Nrf24LiveChannel(
                        channel = it.channel,
                        rpd = it.rpdHits > 0,
                        carrier = it.carrierHits > 0,
                    )
                },
            statusMessage = "Scan complete: ${result.activeChannels} active channel(s).",
            lastUpdatedAtMs = result.receivedAtMs,
        )
    }
    appendLog(
        "NRF24 scan complete: ${result.activeChannels} active channel(s), " +
            "${result.channelsScanned} scanned.",
        tag = "nrf24",
    )
    addHistory(
        "nrf24",
        "NRF24 scan complete: ${result.activeChannels} active channel(s)",
        HistoryLevel.SUCCESS,
    )
    updateForegroundService()
}

private fun MainViewModel.applyNrf24Status(json: JSONObject?) {
    if (json == null) return
    val pinsJson = json.optJSONObject("pins")
    val pins = Nrf24Pins(
        csn = pinsJson?.optionalInt("csn"),
        ce = pinsJson?.optionalInt("ce"),
        sck = pinsJson?.optionalInt("sck"),
        miso = pinsJson?.optionalInt("miso"),
        mosi = pinsJson?.optionalInt("mosi"),
    )
    val responseOk = json.optBoolean("ok", true)
    val message = json.optString("msg").ifBlank { json.optString("error") }
    _nrf24.update {
        it.copy(
            supported = true,
            connected = json.optBoolean("connected", json.optBoolean("chip_connected", it.connected)),
            initialized = json.optBoolean("initialized", it.initialized),
            beginOk = json.optBoolean("begin_ok", it.beginOk),
            listening = json.optBoolean("listening", it.listening),
            scanning = json.optBoolean("scanning", it.scanning),
            monitoring = json.optBoolean("monitoring", it.monitoring),
            channel = sanitizeNrf24Channel(json.optInt("channel", it.channel)),
            rate = json.optString("rate").ifBlank {
                json.optString("data_rate", it.rate)
            },
            address = json.optString("address").ifBlank { it.address },
            payloadSize = sanitizeNrf24PayloadSize(
                json.optInt("payload_size", it.payloadSize),
            ),
            dynamicPayload = json.optBoolean(
                "dynamic_payload",
                json.optBoolean("dynamic_payloads", it.dynamicPayload),
            ),
            packetCount = json.optLong("packet_count", json.optLong("packets", it.packetCount)),
            pins = if (pins.configured) pins else it.pins,
            spiHz = json.optionalLong("spi_hz") ?: it.spiHz,
            freeHeap = json.optionalLong("free_heap") ?: it.freeHeap,
            largestBlock = json.optionalLong("largest_block") ?: it.largestBlock,
            heapGuardOk = if (json.has("heap_guard_ok")) {
                json.optBoolean("heap_guard_ok")
            } else {
                it.heapGuardOk
            },
            statusMessage = when {
                !responseOk && message.isNotBlank() -> it.statusMessage
                json.optBoolean("scanning", false) -> "Scanning channels 0–125…"
                json.optBoolean("monitoring", false) -> "Monitoring channel ${json.optInt("channel", it.channel)}…"
                json.optBoolean("listening", false) -> "Listening on channel ${json.optInt("channel", it.channel)}."
                else -> it.statusMessage
            },
            errorMessage = if (!responseOk && message.isNotBlank()) message else null,
            lastUpdatedAtMs = System.currentTimeMillis(),
        )
    }
}

private fun JSONObject.optionalInt(name: String): Int? =
    if (has(name) && !isNull(name)) optInt(name, -1).takeIf { it >= 0 } else null

private fun JSONObject.optionalLong(name: String): Long? =
    if (has(name) && !isNull(name)) optLong(name, -1L).takeIf { it >= 0L } else null
