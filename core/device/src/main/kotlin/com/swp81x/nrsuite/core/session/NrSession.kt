package com.swp81x.nrsuite.core.session

import com.swp81x.nrsuite.core.protocol.Frame
import com.swp81x.nrsuite.core.protocol.FrameCodec
import com.swp81x.nrsuite.core.protocol.FrameDecoder
import com.swp81x.nrsuite.core.protocol.FrameType
import com.swp81x.nrsuite.core.scan.FEATURE_SCAN_RESULTS_PULL
import com.swp81x.nrsuite.core.scan.ScanResultPullCodec
import com.swp81x.nrsuite.core.scan.ScanResultChunkException
import com.swp81x.nrsuite.core.usb.NrTransport
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import com.swp81x.nrsuite.core.log.NrSuiteMemoryLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * High-level NRSuite bridge session.
 *
 * Responsibilities:
 *  - correlate CMD/RESP frames by id,
 *  - emit async EVENT frames,
 *  - emit raw PCAP frames and ACK them back to the firmware,
 *  - expose a simple [ConnectionState] stream.
 */
class NrSession(
    private val transport: NrTransport,
    private val scope: CoroutineScope,
    private val defaultTimeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val deviceLabel: String = "unknown-device",
) {
    private val writeMutex = Mutex()
    private val decoder = FrameDecoder()
    private val nextFrameId = AtomicInteger(1)
    private val pendingResponses = ConcurrentHashMap<Int, CompletableDeferred<JSONObject>>()
    private val invalidEventPayloads = AtomicInteger()

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<JSONObject>(extraBufferCapacity = 128)
    val events: SharedFlow<JSONObject> = _events.asSharedFlow()

    private val _pcap = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val pcap: SharedFlow<ByteArray> = _pcap.asSharedFlow()

    private val _logs = MutableSharedFlow<String>(extraBufferCapacity = 128)
    val logs: SharedFlow<String> = _logs.asSharedFlow()

    private var readerJob: Job? = null
    @Volatile private var closed = false
    @Volatile private var lastInboundDataAtMs = 0L
    @Volatile private var scanOperationDepth = 0
    @Volatile private var nrf24TraceEnabled = false

    /** True while a scan command and its pull-based retrieval are in flight. */
    val isScanOperationActive: Boolean
        get() = scanOperationDepth > 0

    // Connection diagnostics are collected during both handshake attempts and
    // exposed only if the connection ultimately fails.
    @Volatile private var diagnosticPortOpened = false
    @Volatile private var diagnosticPingAttempts = 0
    @Volatile private var diagnosticSawDeviceActivity = false
    @Volatile private var diagnosticSawRomBootLog = false
    @Volatile private var diagnosticSawInvalidHeader = false
    @Volatile private var diagnosticSawProtocolFrame = false
    @Volatile private var diagnosticSawNrsuiteHeartbeat = false
    @Volatile private var diagnosticDetectedChip: String? = null
    @Volatile private var diagnosticTransportError: String? = null
    private val diagnosticRawLog = StringBuilder()
    private val diagnosticRawLogLock = Any()

    suspend fun connect(permissionGranted: Boolean = true) {
        if (_state.value is ConnectionState.Connected) return

        closed = false
        lastInboundDataAtMs = 0L
        diagnosticPortOpened = false
        diagnosticPingAttempts = 0
        diagnosticSawDeviceActivity = false
        diagnosticSawRomBootLog = false
        diagnosticSawInvalidHeader = false
        diagnosticSawProtocolFrame = false
        diagnosticSawNrsuiteHeartbeat = false
        diagnosticDetectedChip = null
        diagnosticTransportError = null
        synchronized(diagnosticRawLogLock) { diagnosticRawLog.setLength(0) }
        android.util.Log.i("NRSuiteWire", "NrSession.connect start")
        _state.value = ConnectionState.Connecting

        var lastFailureMessage = "No valid PING response from device"
        var lastFailureWasStatus = false

        repeat(AUTO_CONNECT_ATTEMPTS) { attempt ->
            if (attempt > 0) {
                log("Retrying NRSuite handshake automatically...")
                _state.value = ConnectionState.Diagnosing
                delay(AUTO_RETRY_DELAY_MS)
            }

            try {
                decoder.reset()
                withContext(Dispatchers.IO) { transport.open() }
                diagnosticPortOpened = true
                readerJob = scope.launch(Dispatchers.IO) { readLoop() }

                // UART bridges can take a moment after the port opens and modem
                // lines change before host->device data is forwarded. This also
                // gives native USB CDC devices time after a reconnect.
                delay(HANDSHAKE_SETTLE_MS)

                var ping = pingUntilResponds()
                diagnosticPingAttempts += ping.attempts
                if (ping.response?.optBoolean("ok") != true) {
                    // The serial-monitor workaround shows the device may still be
                    // booting or the first TX window may be missed. If it starts
                    // sending heartbeats/events, wait for that sign of life and
                    // retry the PING once.
                    log("No PING yet; waiting for device activity before retrying")
                    if (awaitDeviceActivity(DEVICE_ACTIVITY_TIMEOUT_MS)) {
                        android.util.Log.i("NRSuiteWire", "device activity observed; retrying PING")
                        delay(POST_ACTIVITY_SETTLE_MS)
                        ping = pingUntilResponds()
                        diagnosticPingAttempts += ping.attempts
                    } else {
                        android.util.Log.i("NRSuiteWire", "no device activity observed during retry wait")
                    }
                }
                if (ping.response?.optBoolean("ok") != true) {
                    lastFailureMessage = "No valid PING response from device"
                    lastFailureWasStatus = false
                    log("No valid PING response after handshake retries")
                } else {
                    val status = sendCommand("STATUS", timeoutMs = 5_000)
                    if (status == null) {
                        lastFailureMessage = "No STATUS response from device"
                        lastFailureWasStatus = true
                        log(lastFailureMessage)
                    } else {
                        val connected = connectedFromStatus(status)
                        _state.value = connected
                        log(
                            "Connected to ${connected.chip ?: "NRSuite device"}" +
                                (connected.deviceId?.let { " ($it)" } ?: "") +
                                (connected.transport?.let { " · $it" } ?: "") +
                                (connected.country?.let { " · regulatory $it" } ?: "")
                        )
                        return
                    }
                }
            } catch (e: CancellationException) {
                closeTransportForRetry()
                throw e
            } catch (t: Throwable) {
                lastFailureMessage = t.message ?: "Connection failed"
                lastFailureWasStatus = false
                diagnosticTransportError = lastFailureMessage
                log("Connection attempt failed: $lastFailureMessage")
            }

            closeTransportForRetry()
        }

        _state.value = ConnectionState.Diagnosing
        delay(DIAGNOSTIC_SETTLE_MS)
        val diagnostic = ConnectionDiagnostic(
            permissionGranted = permissionGranted,
            deviceDetected = permissionGranted,
            portOpened = diagnosticPortOpened,
            handshakeAttempts = diagnosticPingAttempts,
            sawDeviceActivity = diagnosticSawDeviceActivity,
            sawRomBootLog = diagnosticSawRomBootLog,
            sawInvalidFirmwareHeader = diagnosticSawInvalidHeader,
            sawProtocolFrame = diagnosticSawProtocolFrame,
            sawNrsuiteHeartbeat = diagnosticSawNrsuiteHeartbeat,
            detectedChip = diagnosticDetectedChip,
            transportError = diagnosticTransportError,
            rawLogPreview = synchronized(diagnosticRawLogLock) {
                diagnosticRawLog.toString().trim().takeIf { it.isNotEmpty() }?.take(1_200)
            },
        )
        val fallbackMessage = if (lastFailureWasStatus) {
            "Device responded, but the STATUS request failed."
        } else {
            lastFailureMessage
        }
        log("Connection diagnosis: ${diagnostic.summary}")
        _state.value = ConnectionState.Failed(fallbackMessage, diagnostic)
    }

    private suspend fun closeTransportForRetry() {
        closed = true
        readerJob?.cancel()
        readerJob = null
        pendingResponses.values.forEach { it.cancel() }
        pendingResponses.clear()
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching { transport.close() }
        }
        closed = false
    }

    /**
     * Prepare an already-open transport for a second handshake. This clears
     * stale endpoint toggles on native USB bridges without a close/reopen.
     */
    suspend fun prepareForReuse() {
        withContext(Dispatchers.IO) {
            runCatching { transport.prepareForReuse() }
        }
    }

    suspend fun disconnect() {
        closed = true
        readerJob?.cancel()
        readerJob = null
        pendingResponses.values.forEach { it.cancel() }
        pendingResponses.clear()
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching { transport.close() }
        }
        _state.value = ConnectionState.Disconnected
    }

    suspend fun scanWifi(
        band: String? = null,
        timeoutMs: Long = 45_000,
        settleMs: Int? = null,
    ): Int? {
        val args = org.json.JSONObject()
        if (!band.isNullOrBlank()) args.put("band", band)
        if (settleMs != null) args.put("settle_ms", settleMs.coerceIn(250, 5_000))
        val response = sendCommand("SCAN_WIFI", args, timeoutMs = timeoutMs) ?: return null
        if (!response.optBoolean("ok")) return -1
        return response.optInt("count", 0)
    }

    /**
     * Run `SCAN_WIFI` and, when the connected firmware advertises
     * `scan_results_pull`, retrieve the result snapshot in verified chunks.
     *
     * Older firmware keeps the legacy asynchronous `scan_ap` behavior; the
     * caller detects this from [ScanSnapshotResult.pulled] and drains events
     * as before.
     */
    suspend fun scanWifiSnapshot(
        band: String? = null,
        timeoutMs: Long = 45_000,
        settleMs: Int? = null,
    ): ScanSnapshotResult = withScanOperation {
        val pullSupported = supportsFeature(FEATURE_SCAN_RESULTS_PULL)
        val args = JSONObject()
        if (!band.isNullOrBlank()) args.put("band", band)
        if (settleMs != null) args.put("settle_ms", settleMs.coerceIn(250, 5_000))
        if (pullSupported) args.put("pull_results", true)

        val response = sendCommand("SCAN_WIFI", args, timeoutMs = timeoutMs)
        if (response == null) {
            return@withScanOperation ScanSnapshotResult(
                response = null,
                results = emptyList(),
                pulled = pullSupported,
                expectedCount = 0,
                receivedCount = 0,
                error = "scan timed out",
            )
        }
        if (!response.optBoolean("ok")) {
            return@withScanOperation ScanSnapshotResult(
                response = response,
                results = emptyList(),
                pulled = pullSupported,
                expectedCount = 0,
                receivedCount = 0,
                error = response.optString("msg").ifBlank { "scan failed" },
            )
        }

        val scanId = response.optInt("scan_id", 0)
        if (scanId > 0) {
            pullScanResults(
                response = response,
                scanId = scanId,
                kind = response.optString("kind", "wifi").ifBlank { "wifi" },
                expectedCount = response.optInt("count", 0),
            )
        } else {
            ScanSnapshotResult(
                response = response,
                results = emptyList(),
                pulled = false,
                expectedCount = response.optInt("count", 0),
                receivedCount = 0,
            )
        }
    }

    /**
     * Pull-based equivalent of `WPS_LOCK_SCAN`. Returns `wps_lock_ap`-shaped
     * JSON objects in [ScanSnapshotResult.results] when supported.
     */
    suspend fun scanWpsLockSnapshot(
        timeoutMs: Long = 45_000,
        dwellMs: Int = 120,
        includeNonWps: Boolean = false,
    ): ScanSnapshotResult = withScanOperation {
        val pullSupported = supportsFeature(FEATURE_SCAN_RESULTS_PULL)
        val args = JSONObject().apply {
            put("band", "auto")
            put("dwell_ms", dwellMs.coerceIn(60, 1_000))
            if (includeNonWps) put("include_non_wps", true)
            if (pullSupported) put("pull_results", true)
        }
        val response = sendCommand("WPS_LOCK_SCAN", args, timeoutMs = timeoutMs)
        if (response == null) {
            return@withScanOperation ScanSnapshotResult(
                response = null,
                results = emptyList(),
                pulled = pullSupported,
                expectedCount = 0,
                receivedCount = 0,
                error = "WPS scan timed out",
            )
        }
        if (!response.optBoolean("ok")) {
            return@withScanOperation ScanSnapshotResult(
                response = response,
                results = emptyList(),
                pulled = pullSupported,
                expectedCount = 0,
                receivedCount = 0,
                error = response.optString("msg").ifBlank { "WPS scan failed" },
            )
        }

        val scanId = response.optInt("scan_id", 0)
        if (scanId > 0) {
            pullScanResults(
                response = response,
                scanId = scanId,
                kind = response.optString("kind", "wps").ifBlank { "wps" },
                expectedCount = response.optInt("count", 0),
            )
        } else {
            ScanSnapshotResult(
                response = response,
                results = emptyList(),
                pulled = false,
                expectedCount = response.optInt("count", 0),
                receivedCount = 0,
            )
        }
    }

    private suspend fun pullScanResults(
        response: JSONObject,
        scanId: Int,
        kind: String,
        expectedCount: Int,
    ): ScanSnapshotResult {
        val collected = mutableListOf<JSONObject>()
        var offset = 0
        var failure: String? = null
        // WPS records are substantially larger than scan_ap records. Keeping a
        // WPS chunk to one record gives the UART bridge the same small-frame
        // profile that proved reliable for normal WiFi scan chunks.
        val chunkLimit = if (kind.equals("wps", ignoreCase = true)) {
            SCAN_RESULT_WPS_CHUNK_LIMIT
        } else {
            SCAN_RESULT_CHUNK_LIMIT
        }

        while (offset < expectedCount) {
            var chunk: com.swp81x.nrsuite.core.scan.ScanResultPullChunk? = null
            var lastError: String? = null
            for (attempt in 1..SCAN_RESULT_CHUNK_ATTEMPTS) {
                val chunkResponse = sendCommand(
                    "SCAN_RESULTS",
                    JSONObject().apply {
                        put("scan_id", scanId)
                        put("offset", offset)
                        put("limit", chunkLimit)
                    },
                    timeoutMs = SCAN_RESULT_CHUNK_TIMEOUT_MS,
                )
                if (chunkResponse == null) {
                    lastError = "chunk timeout at offset $offset"
                } else {
                    try {
                        val decoded = ScanResultPullCodec.decode(
                            response = chunkResponse,
                            expectedScanId = scanId,
                            expectedKind = kind,
                            expectedOffset = offset,
                        )
                        if (decoded.total != expectedCount) {
                            throw ScanResultChunkException(
                                "scan total changed: command=$expectedCount chunk=${decoded.total}",
                            )
                        }
                        chunk = decoded
                        break
                    } catch (t: Throwable) {
                        lastError = t.message ?: t.javaClass.simpleName
                    }
                }
                android.util.Log.w(
                    "NRSuiteWire",
                    "SCAN_RESULTS retry $attempt/$SCAN_RESULT_CHUNK_ATTEMPTS " +
                        "scan_id=$scanId offset=$offset: $lastError",
                )
                if (attempt < SCAN_RESULT_CHUNK_ATTEMPTS) {
                    delay(120L * attempt)
                }
            }

            val accepted = chunk
            if (accepted == null) {
                failure = lastError ?: "scan result chunk failed"
                android.util.Log.w(
                    "NRSuiteWire",
                    "SCAN_RESULTS abandoned scan_id=$scanId kind=$kind offset=$offset: $failure",
                )
                break
            }
            android.util.Log.i(
                "NRSuiteWire",
                "SCAN_RESULTS accepted scan_id=$scanId kind=$kind offset=$offset " +
                    "next=${accepted.nextOffset} count=${accepted.results.size} " +
                    "total=${accepted.total} crc=${accepted.crc32.toString(16)}",
            )
            collected += accepted.results
            if (accepted.nextOffset <= offset) {
                failure = "scan result chunk made no progress at offset $offset"
                break
            }
            offset = accepted.nextOffset
        }

        return ScanSnapshotResult(
            response = response,
            results = collected,
            pulled = true,
            expectedCount = expectedCount,
            receivedCount = collected.size,
            error = failure,
        )
    }

    private fun supportsFeature(feature: String): Boolean {
        val connected = _state.value as? ConnectionState.Connected ?: return false
        return feature in connected.features
    }

    private suspend fun <T> withScanOperation(block: suspend () -> T): T {
        synchronized(this) { scanOperationDepth++ }
        try {
            return block()
        } finally {
            synchronized(this) { scanOperationDepth-- }
        }
    }

    /**
     * Apply a regulatory country in firmware and refresh the channel lists
     * exposed through the connected state. The caller is responsible for
     * choosing the user's actual legal country.
     */
    suspend fun setWifiCountry(country: String): JSONObject? {
        val response = sendCommand(
            "SET_COUNTRY",
            JSONObject().put("country", country.trim().uppercase()),
            timeoutMs = 8_000,
        ) ?: return null
        if (response.optBoolean("ok")) {
            updateCountryFromResponse(response)
        }
        return response
    }

    private fun connectedFromStatus(status: JSONObject): ConnectionState.Connected {
        val features = mutableSetOf<String>()
        status.optJSONArray("features")?.let { array ->
            for (index in 0 until array.length()) {
                val value = array.optString(index)
                if (value.isNotBlank()) features += value
            }
        }
        return ConnectionState.Connected(
            chip = status.optString("chip").takeIf { it.isNotBlank() },
            firmwareVersion = status.optString("fw").takeIf { it.isNotBlank() },
            features = features,
            deviceId = status.optString("device_id").takeIf { it.isNotBlank() },
            country = status.optString("country").takeIf { it.isNotBlank() },
            allowed2gChannels = parseChannelArray(status, "allowed_2ghz_channels"),
            allowed5gChannels = parseChannelArray(status, "allowed_5ghz_channels"),
            irTxGpio = parseOptionalGpio(status, "ir_tx_gpio"),
            irRxGpio = parseOptionalGpio(status, "ir_rx_gpio"),
            irTxGpios = parseIntArray(status, "ir_tx_gpios"),
            irRxGpios = parseIntArray(status, "ir_rx_gpios"),
            irRxActive = status.optBoolean("ir_rx_active", false),
            networkRunning = status.optBoolean("network_running", false),
            networkMode = status.optString("network_mode").takeIf { it.isNotBlank() },
            networkSsid = status.optString("network_ssid", ""),
            networkIp = status.optString("network_ip", ""),
            networkStaConnected = status.optBoolean("network_sta_connected", false),
            networkHidden = status.optBoolean("network_hidden", false),
            webModeActive = status.optBoolean("web_mode_active", false),
            uptimeMs = optionalLong(status, "uptime"),
            heapFree = optionalLong(status, "heap"),
            heapTotal = optionalLong(status, "heap_total"),
            heapUsed = optionalLong(status, "heap_used"),
            heapMinFree = optionalLong(status, "heap_min_free"),
            heapMaxAlloc = optionalLong(status, "heap_max_alloc"),
            psramFree = optionalLong(status, "psram_free"),
            psramTotal = optionalLong(status, "psram_total"),
            chipCores = optionalInt(status, "chip_cores"),
            cpuMhz = optionalInt(status, "cpu_mhz"),
            temperatureC = optionalDouble(status, "temp_c"),
            flashSize = optionalLong(status, "flash_size"),
            sdkVersion = status.optString("sdk").takeIf { it.isNotBlank() },
            protocolVersion = optionalInt(status, "proto"),
            protocolMinor = optionalInt(status, "proto_minor"),
            transport = status.optString("transport").takeIf { it.isNotBlank() },
        )
    }

    /**
     * Refresh the Connected snapshot from a new STATUS response. This is
     * intentionally non-destructive: a transient STATUS timeout must not tear
     * down an otherwise healthy USB session.
     */
    suspend fun refreshStatus(timeoutMs: Long = 5_000): Boolean {
        if (_state.value !is ConnectionState.Connected) return false
        // Do not inject STATUS traffic while a scan command/result transfer is
        // active; UART bridges are most vulnerable during the result burst.
        if (isScanOperationActive) return false
        val status = sendCommand("STATUS", timeoutMs = timeoutMs) ?: return false
        if (!status.optBoolean("ok")) return false
        _state.value = connectedFromStatus(status)
        return true
    }

    /** Update the connected state from an IR_STATUS or IR_SET_PINS response. */
    fun updateIrStatus(response: JSONObject) {
        val current = _state.value as? ConnectionState.Connected ?: return
        _state.value = current.copy(
            irTxGpio = if (response.has("ir_tx_gpio")) {
                parseOptionalGpio(response, "ir_tx_gpio")
            } else {
                current.irTxGpio
            },
            irRxGpio = if (response.has("ir_rx_gpio")) {
                parseOptionalGpio(response, "ir_rx_gpio")
            } else {
                current.irRxGpio
            },
            irTxGpios = parseIntArray(response, "ir_tx_gpios").ifEmpty { current.irTxGpios },
            irRxGpios = parseIntArray(response, "ir_rx_gpios").ifEmpty { current.irRxGpios },
            irRxActive = response.optBoolean("ir_rx_active", current.irRxActive),
        )
    }

    private fun updateCountryFromResponse(response: JSONObject) {
        val current = _state.value as? ConnectionState.Connected ?: return
        _state.value = current.copy(
            country = response.optString("country").takeIf { it.isNotBlank() } ?: current.country,
            allowed2gChannels = parseChannelArray(response, "allowed_2ghz_channels")
                .ifEmpty { current.allowed2gChannels },
            allowed5gChannels = parseChannelArray(response, "allowed_5ghz_channels")
                .ifEmpty { current.allowed5gChannels },
        )
    }

    private fun optionalLong(source: JSONObject, key: String): Long? =
        if (!source.has(key) || source.isNull(key)) null else source.optLong(key, 0L)

    private fun optionalInt(source: JSONObject, key: String): Int? =
        if (!source.has(key) || source.isNull(key)) null else source.optInt(key, 0)

    private fun optionalDouble(source: JSONObject, key: String): Double? {
        if (!source.has(key) || source.isNull(key)) return null
        val value = source.optDouble(key, Double.NaN)
        return value.takeIf { it.isFinite() }
    }

    private fun parseChannelArray(source: JSONObject, key: String): List<Int> {
        val array = source.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val channel = array.optInt(index, 0)
                if (channel > 0) add(channel)
            }
        }.distinct()
    }

    private fun parseIntArray(source: JSONObject, key: String): List<Int> {
        val array = source.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                add(array.optInt(index, -1))
            }
        }.filter { it >= 0 }.distinct()
    }

    private fun parseOptionalGpio(source: JSONObject, key: String): Int? =
        source.optInt(key, -1).takeIf { it >= 0 }

    suspend fun sendCommand(
        cmd: String,
        args: JSONObject? = null,
        timeoutMs: Long = defaultTimeoutMs,
    ): JSONObject? {
        val id = allocateFrameId()
        val deferred = CompletableDeferred<JSONObject>()
        pendingResponses[id] = deferred
        val startedAtMs = android.os.SystemClock.elapsedRealtime()

        val payload = JSONObject().apply {
            put("cmd", cmd)
            put("args", args ?: JSONObject())
        }.toString().toByteArray(Charsets.UTF_8)

        return try {
            if (cmd.startsWith("NRF24_")) {
                nrf24TraceEnabled = true
                android.util.Log.d("NRSuiteWire", "TX id=$id cmd=$cmd args=$args")
            }
            sendFrame(FrameType.COMMAND, id, payload)
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } finally {
            pendingResponses.remove(id)
            logLifecycleOperation(cmd, startedAtMs)
        }
    }

    private fun logLifecycleOperation(command: String, startedAtMs: Long) {
        if (!isLifecycleCommand(command)) return
        NrSuiteMemoryLogger.logOperation(
            deviceLabel = deviceLabel,
            command = command,
            startedAtMs = startedAtMs,
            endedAtMs = android.os.SystemClock.elapsedRealtime(),
            connectionState = state.value,
        )
    }

    private fun isLifecycleCommand(command: String): Boolean =
        command == "STOP_ALL" ||
            command == "DEAUTH" ||
            command == "DEAUTH_BURST" ||
            command == "WPS_PIXIE_ATTEMPT" ||
            command.startsWith("START_") ||
            command.startsWith("STOP_") ||
            command.endsWith("_START") ||
            command.endsWith("_STOP") ||
            command.startsWith("SCAN_")

    /**
     * Fire-and-forget command used for latency-sensitive realtime HID input.
     * The firmware still sends a response, but this side does not wait for it.
     */
    suspend fun sendCommandNoWait(
        cmd: String,
        args: JSONObject? = null,
    ): Boolean {
        val id = allocateFrameId()
        val payload = JSONObject().apply {
            put("cmd", cmd)
            put("args", args ?: JSONObject())
        }.toString().toByteArray(Charsets.UTF_8)

        return runCatching {
            sendFrame(FrameType.COMMAND, id, payload)
        }.isSuccess
    }

    private fun allocateFrameId(): Int = synchronized(nextFrameId) {
        if (nextFrameId.get() >= 0xFF) {
            nextFrameId.set(1)
        }
        nextFrameId.getAndIncrement()
    }

    private suspend fun sendFrame(type: FrameType, id: Int, payload: ByteArray) {
        val encoded = FrameCodec.encode(type, id, payload)
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                transport.write(encoded, WRITE_TIMEOUT_MS)
            }
        }
    }

    private suspend fun readLoop() {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        try {
            while (!closed &&
                currentCoroutineContext().isActive &&
                transport.isOpen
            ) {
                val count = transport.read(buffer, READ_TIMEOUT_MS)
                if (count > 0) {
                    lastInboundDataAtMs = System.currentTimeMillis()
                    diagnosticSawDeviceActivity = true
                    val received = buffer.copyOf(count)
                    inspectDiagnosticBytes(received)
                    val frames = decoder.feed(received)
                    if (frames.isNotEmpty()) diagnosticSawProtocolFrame = true
                    for (frame in frames) {
                        if (nrf24TraceEnabled) {
                            android.util.Log.d(
                                "NRSuiteWire",
                                "RX FRAME type=${frame.type} id=${frame.id} " +
                                    "len=${frame.payload.size} " +
                                    "payload=${frame.payloadAsString.replace("\n", " ").take(1_200)}",
                            )
                        }
                        handleFrame(frame)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (!closed) {
                log("Reader stopped: ${t.message ?: t.javaClass.simpleName}")
                // A USB unplug surfaces as a read/write exception. Treat it as
                // a clean disconnect instead of a red "Connection problem".
                _state.value = ConnectionState.Disconnected
            }
        }
    }

    private suspend fun handleFrame(frame: Frame) {
        when (frame.type) {
            FrameType.RESPONSE -> handleResponse(frame)
            FrameType.EVENT -> handleEvent(frame)
            FrameType.PCAP -> handlePcap(frame)
            FrameType.ACK, FrameType.COMMAND, FrameType.HTML -> Unit
        }
    }

    private fun handleResponse(frame: Frame) {
        val payloadText = frame.payloadAsString
        val parseResult = runCatching { JSONObject(payloadText) }
        val json = parseResult.getOrNull()
        if (json == null) {
            val errorText = parseResult.exceptionOrNull()?.message ?: "unknown JSON error"
            val oneLine = payloadText.replace("\n", " ").replace("\r", " ")
            log(
                "Invalid JSON response for frame id=${frame.id} len=${frame.payload.size} " +
                    "error=$errorText payload=$oneLine",
            )
            android.util.Log.w(
                "NRSuiteWire",
                "Invalid JSON response id=${frame.id} len=${frame.payload.size} " +
                    "error=$errorText payload=$oneLine " +
                    "hex=${frame.payload.joinToString(" ") { "%02X".format(it) }}",
            )
            return
        }
        pendingResponses.remove(frame.id)?.complete(json)
    }

    private suspend fun handleEvent(frame: Frame) {
        val payloadText = frame.payloadAsString
        val parseResult = runCatching { JSONObject(payloadText) }
        val json = parseResult.getOrNull()
        if (json == null) {
            invalidEventPayloads.incrementAndGet()
            val errorText = parseResult.exceptionOrNull()?.message ?: "unknown JSON error"
            val oneLine = payloadText.replace("\n", " ").replace("\r", " ")
            android.util.Log.w(
                "NRSuiteWire",
                "Invalid JSON event id=${frame.id} len=${frame.payload.size} " +
                    "invalidEvents=${invalidEventPayloads.get()} error=$errorText " +
                    "payload=$oneLine " +
                    "hex=${frame.payload.joinToString(" ") { "%02X".format(it) }}",
            )
            return
        }
        val eventType = json.optString("type")
        if (eventType.startsWith("nrf24_") &&
            eventType != "nrf24_spectrum_frame") {
            // Spectrum frames are high-rate visualization data. Avoid
            // flooding logcat with the full 126-level payload for every frame.
            android.util.Log.d(
                "NRSuiteWire",
                "RX NRF24 event id=${frame.id} len=${frame.payload.size} " +
                    "payload=${frame.payloadAsString.take(1_200)}",
            )
        }
        if (eventType.equals("heartbeat", ignoreCase = true)) {
            diagnosticSawNrsuiteHeartbeat = true
        }
        _events.emit(json)
    }

    private suspend fun handlePcap(frame: Frame) {
        _pcap.emit(frame.payload)
        // Firmware uses a small sliding window; ACK after the frame has been
        // accepted by the application.
        val ack = JSONObject().put("chunk", frame.id).toString().toByteArray(Charsets.UTF_8)
        sendFrame(FrameType.ACK, 0, ack)
    }

    private fun parseJson(frame: Frame): JSONObject? {
        return runCatching { JSONObject(frame.payloadAsString) }.getOrNull()
    }

    private data class PingResult(
        val response: JSONObject?,
        val attempts: Int,
    )

    private suspend fun pingUntilResponds(): PingResult {
        var pong: JSONObject? = null
        var attempts = 0
        for (attempt in 0 until MAX_PING_ATTEMPTS) {
            if (attempt > 0) delay(PING_RETRY_DELAY_MS)
            attempts = attempt + 1
            android.util.Log.d("NRSuiteWire", "sending PING attempt ${attempt + 1}")
            // Keep the PING payload off the USB max-packet boundary. Some
            // CH34x/Android bulk stacks do not flush a 32-byte full packet
            // until a short packet arrives. The firmware ignores extra args.
            pong = sendCommand(
                "PING",
                org.json.JSONObject().put("pad", attempt),
                timeoutMs = PING_TIMEOUT_MS,
            )
            android.util.Log.d(
                "NRSuiteWire",
                "PING attempt ${attempt + 1} result=${pong?.toString() ?: "timeout"}",
            )
            if (pong?.optBoolean("ok") == true) break
        }
        return PingResult(pong, attempts)
    }

    private fun inspectDiagnosticBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val text = buildString {
            for (byte in bytes) {
                val value = byte.toInt() and 0xFF
                append(if (value == 10 || value == 13 || value in 32..126) value.toChar() else '.')
            }
        }
        val lower = text.lowercase()
        // A heartbeat is valid NRSuite activity even when the frame header is
        // still visible as binary garbage in a serial-monitor capture.
        if (lower.contains("\"type\":\"heartbeat\"") ||
            lower.contains("\"type\": \"heartbeat\"")
        ) {
            diagnosticSawNrsuiteHeartbeat = true
        }
        if (bytes.size >= 2 &&
            bytes[0] == FrameCodec.MAGIC_0.toByte() &&
            bytes[1] == FrameCodec.MAGIC_1.toByte()
        ) {
            return
        }
        if (lower.contains("esp-rom:") || lower.contains("rst:0x") ||
            lower.contains("ets_flash_boot") || lower.contains("boot:0x")
        ) {
            diagnosticSawRomBootLog = true
        }
        if (lower.contains("invalid header") || lower.contains("assertion") ||
            lower.contains("guru meditation")
        ) {
            diagnosticSawInvalidHeader = true
        }
        if (diagnosticDetectedChip == null) {
            diagnosticDetectedChip = when {
                lower.contains("esp32c5") -> "ESP32-C5"
                lower.contains("esp32c3") -> "ESP32-C3"
                lower.contains("esp32s3") -> "ESP32-S3"
                lower.contains("esp32s2") -> "ESP32-S2"
                lower.contains("esp32") -> "ESP32"
                else -> null
            }
        }
        synchronized(diagnosticRawLogLock) {
            if (diagnosticRawLog.length < 2_400) {
                diagnosticRawLog.append(text)
            }
        }
    }

    private suspend fun awaitDeviceActivity(timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (lastInboundDataAtMs > 0L) return true
            delay(100)
        }
        return lastInboundDataAtMs > 0L
    }

    private fun log(message: String) {
        _logs.tryEmit(message)
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 8_000L
        private const val READ_TIMEOUT_MS = 250
        private const val WRITE_TIMEOUT_MS = 1_000
        private const val READ_BUFFER_SIZE = 4096

        private const val HANDSHAKE_SETTLE_MS = 500L
        private const val PING_TIMEOUT_MS = 2_000L
        private const val MAX_PING_ATTEMPTS = 4
        private const val PING_RETRY_DELAY_MS = 500L
        private const val DEVICE_ACTIVITY_TIMEOUT_MS = 5_000L
        private const val POST_ACTIVITY_SETTLE_MS = 250L
        private const val AUTO_CONNECT_ATTEMPTS = 2
        private const val AUTO_RETRY_DELAY_MS = 650L
        private const val DIAGNOSTIC_SETTLE_MS = 700L
        private const val SCAN_RESULT_CHUNK_LIMIT = 4
        private const val SCAN_RESULT_WPS_CHUNK_LIMIT = 1
        private const val SCAN_RESULT_CHUNK_TIMEOUT_MS = 5_000L
        private const val SCAN_RESULT_CHUNK_ATTEMPTS = 3
    }
}
