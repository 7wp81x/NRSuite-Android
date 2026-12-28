package com.swp81x.nrsuite

import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.capture.targetPmkid22000FileName
import com.swp81x.nrsuite.core.capture.targetPmkidCaptureFileName
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.pcap.PcapWriter
import com.swp81x.nrsuite.core.wifi.bandForWifiChannel
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannel
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.PmkidCaptureCollector
import com.swp81x.nrsuite.core.wpa.PmkidParser
import com.swp81x.nrsuite.core.wpa.Wpa22000Exporter
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class PmkidCaptureRequest(
    val targetBssid: String,
    val targetSsid: String,
    val channel: Int,
    val timeoutSeconds: Int = 120,
)

data class PmkidCaptureUiState(
    val running: Boolean = false,
    val stopping: Boolean = false,
    val targetBssid: String = "",
    val targetSsid: String = "",
    val channel: Int = 1,
    val status: String = "Select a target AP to check for PMKID leakage.",
    val error: String? = null,
    val m1Seen: Boolean = false,
    val pmkid: CapturedPmkid? = null,
    val beaconIncluded: Boolean = false,
    val capturePath: String? = null,
    val captureUri: String? = null,
    val exportPath: String? = null,
    val wpa22000Line: String? = null,
    val packetCount: Long = 0L,
    val captureBytes: Long = 0L,
)

internal fun MainViewModel.startPmkidCaptureImpl(request: PmkidCaptureRequest) {
    if (deferStartUntilContinuousScanStopped("PMKID Capture") {
            startPmkidCaptureImpl(request)
        }
    ) return
    val activeSession = session
    if (activeSession == null) {
        _pmkidCaptureState.update { it.copy(error = "Connect to a device first.") }
        return
    }
    if (_sniffing.value) return
    if (!ensureRadioIdle("PMKID Capture")) return

    val safeChannel = normalizeWifiChannel(request.channel)
    if (!ensureWifiChannelAllowed(safeChannel, "PMKID Capture")) return
    val cleanBssid = request.targetBssid.trim().uppercase()
    if (!MainViewModel.MAC_PATTERN.matches(cleanBssid)) {
        _pmkidCaptureState.update { it.copy(error = "Select a target AP first.") }
        return
    }
    val exportUri = _wifiCaptureDirectory.value ?: _exportDirectory.value
    if (exportUri == null) {
        _requiresRootDirectory.value = true
        _pmkidCaptureState.update {
            it.copy(error = "Choose the NRSuite root directory in Settings first.")
        }
        return
    }

    sniffDeauthJob?.cancel()
    sniffDeauthJob = null
    pmkidCaptureTimeoutJob?.cancel()
    pmkidCaptureTimeoutJob = null
    pmkidAssocTriggerJob?.cancel()
    pmkidAssocTriggerJob = null
    pmkidPendingResult = null
    pmkidPendingFrames = emptyList()
    _sniffPacketCount.value = 0L
    _sniffCaptureBytes.value = 0L
    _capturePath.value = null
    _sniffing.value = true
    _usbCaptureMode.value = UsbCaptureMode.PMKID
    _pmkidCaptureState.value = PmkidCaptureUiState(
        running = true,
        targetBssid = cleanBssid,
        targetSsid = request.targetSsid.trim(),
        channel = safeChannel,
        status = "Checking target AP for PMKID leakage…",
    )
    updateForegroundService()
    appendLog("PMKID capture started on channel $safeChannel for $cleanBssid.")

    val collector = PmkidCaptureCollector()
    var stopRequestedByCapture = false
    var beaconGraceJobStarted = false
    var noPmkidGraceJobStarted = false
    var m1Observed = false
    pcapJob = scope.launch(Dispatchers.IO) {
        activeSession.pcap.collect { frame ->
            _sniffPacketCount.update { it + 1 }
            val isM1Frame = PmkidParser.isM1(frame)
            val captured = collector.onFrame(frame, fallbackSsid = request.targetSsid)
            if (isM1Frame && !m1Observed) {
                m1Observed = true
                _pmkidCaptureState.update { it.copy(m1Seen = true) }
                appendLog("M1 EAPOL frame received for $cleanBssid.")
            }
            if (captured != null) {
                pmkidPendingResult = captured
                val line = if (captured.isAllZero) {
                    null
                } else {
                    Wpa22000Exporter.buildPmkidLine(captured)
                }
                _pmkidCaptureState.update {
                    it.copy(
                        pmkid = captured,
                        wpa22000Line = line,
                        packetCount = _sniffPacketCount.value,
                        status = if (captured.isAllZero) {
                            "Not vulnerable — PMKID not leaked."
                        } else {
                            "Vulnerable — PMKID leaked."
                        },
                    )
                }
                appendLog(
                    if (captured.isAllZero) {
                        "PMKID not leaked for ${captured.bssid}: AP returned an all-zero PMKID."
                    } else {
                        "PMKID leaked for ${captured.bssid} (${captured.station})."
                    },
                    level = if (captured.isAllZero) LogLevel.INFO else LogLevel.SUCCESS,
                )
            }
            if (pmkidPendingResult != null) {
                val frames = collector.minimalFrames()
                pmkidPendingFrames = frames
                _pmkidCaptureState.update { it.copy(beaconIncluded = frames.size >= 2) }
                if (frames.size >= 2 && !stopRequestedByCapture) {
                    stopRequestedByCapture = true
                    stopPmkidCaptureImpl()
                } else if (!beaconGraceJobStarted) {
                    // Give the sniffer a short window to deliver the target
                    // beacon so the minimal PCAP is self-contained (beacon + M1).
                    beaconGraceJobStarted = true
                    scope.launch {
                        delay(1_500)
                        if (_sniffing.value &&
                            _usbCaptureMode.value == UsbCaptureMode.PMKID &&
                            pmkidPendingResult != null
                        ) {
                            stopRequestedByCapture = true
                            stopPmkidCaptureImpl()
                        }
                    }
                }
            } else if (isM1Frame && !noPmkidGraceJobStarted) {
                // An M1 without a PMKID KDE is the definitive non-leaking
                // result. Allow a brief window for a follow-up M1 before
                // finishing the assessment.
                noPmkidGraceJobStarted = true
                scope.launch {
                    delay(1_000)
                    if (_sniffing.value &&
                        _usbCaptureMode.value == UsbCaptureMode.PMKID &&
                        pmkidPendingResult == null
                    ) {
                        stopRequestedByCapture = true
                        stopPmkidCaptureImpl()
                    }
                }
            }
        }
    }

    scope.launch {
        val band = bandForWifiChannel(safeChannel).wireName
        val args = JSONObject().apply {
            put("mode", "fixed")
            put("band", band)
            put("channel", safeChannel)
            put("interval_ms", 300)
            put("eapol_only", true)
            put("bssid", cleanBssid)
        }
        val response = activeSession.sendCommand("START_SNIFF", args, timeoutMs = 12_000)
        if (response?.optBoolean("ok") == true) {
            // Trigger M1 with a randomized association request instead of
            // deauth: auth request -> assoc request -> AP sends M1 to that MAC.
            pmkidAssocTriggerJob?.cancel()
            pmkidAssocTriggerJob = scope.launch {
                delay(150)
                var attempt = 0
                while (isActive &&
                    _sniffing.value &&
                    _usbCaptureMode.value == UsbCaptureMode.PMKID &&
                    pmkidPendingResult == null
                ) {
                    attempt++
                    val triggerResponse = runCatching {
                        activeSession.sendCommand(
                            "PMKID_TRIGGER",
                            JSONObject().apply {
                                put("bssid", cleanBssid)
                                put("ssid", request.targetSsid.trim())
                                put("channel", safeChannel)
                                put("band", band)
                            },
                            timeoutMs = 4_000,
                        )
                    }.getOrNull()
                    if (triggerResponse?.optBoolean("ok") != true &&
                        (attempt == 1 || attempt % 5 == 0)
                    ) {
                        appendLog(
                            "PMKID association request #$attempt failed: " +
                                (triggerResponse?.optString("msg") ?: "timeout"),
                            level = LogLevel.ERROR,
                        )
                    }
                    delay(PMKID_ASSOC_TRIGGER_INTERVAL_MS)
                }
            }
        } else {
            val message = "PMKID capture failed to start: ${response?.optString("msg") ?: "timeout"}"
            _pmkidCaptureState.update { it.copy(error = message, status = message) }
            appendLog(message, level = LogLevel.ERROR)
            stopPmkidCaptureImpl()
        }
    }

    pmkidCaptureTimeoutJob = scope.launch {
        delay(request.timeoutSeconds.coerceIn(5, 600) * 1_000L)
        if (_sniffing.value && _usbCaptureMode.value == UsbCaptureMode.PMKID) {
            appendLog("PMKID check timed out without an M1 response.")
            stopPmkidCaptureImpl(timedOut = true)
        }
    }
}

internal fun MainViewModel.stopPmkidCaptureImpl(timedOut: Boolean = false) {
    val state = _pmkidCaptureState.value
    if (state.stopping || (!state.running && !_sniffing.value)) return
    val wasPmkid = _usbCaptureMode.value == UsbCaptureMode.PMKID
    _pmkidCaptureState.update { it.copy(stopping = true, running = false) }
    _sniffing.value = false
    // Keep the USB capture ownership mode after stopping so the PMKID result
    // card remains visible, matching Handshake Capture behavior. Starting a
    // different capture module or stopAll() replaces/clears the mode.
    updateForegroundService()

    pcapJob?.cancel()
    pcapJob = null
    sniffDeauthJob?.cancel()
    sniffDeauthJob = null
    pmkidCaptureTimeoutJob?.cancel()
    pmkidCaptureTimeoutJob = null
    pmkidAssocTriggerJob?.cancel()
    pmkidAssocTriggerJob = null

    val activeSession = session
    val pendingResult = pmkidPendingResult
    val pendingFrames = pmkidPendingFrames
    val exportRoot = _wifiCaptureDirectory.value ?: _exportDirectory.value
    pmkidPendingResult = null
    pmkidPendingFrames = emptyList()

    scope.launch {
        activeSession?.sendCommand("STOP_SNIFF", timeoutMs = 6_000)
        if (wasPmkid) {
            withContext(Dispatchers.IO) {
                finalizePmkidCaptureArtifacts(
                    pmkid = pendingResult,
                    frames = pendingFrames,
                    exportRoot = exportRoot,
                    timedOut = timedOut,
                )
            }
        }
        _pmkidCaptureState.update { it.copy(stopping = false) }
        resumeContinuousScanAfterModuleImpl()
    }
}

private fun MainViewModel.finalizePmkidCaptureArtifacts(
    pmkid: CapturedPmkid?,
    frames: List<ByteArray>,
    exportRoot: Uri?,
    timedOut: Boolean,
) {
    if (pmkid == null) {
        val current = _pmkidCaptureState.value
        val existingError = current.error
        if (current.m1Seen && existingError.isNullOrBlank()) {
            val status = "Not vulnerable — PMKID not leaked."
            _pmkidCaptureState.update {
                it.copy(
                    running = false,
                    stopping = false,
                    status = status,
                    error = null,
                    wpa22000Line = null,
                )
            }
            appendLog("PMKID capture: $status")
            addHistory("pmkid", status, HistoryLevel.INFO)
            return
        }
        val status = when {
            !existingError.isNullOrBlank() -> existingError
            timedOut -> "No M1 response — PMKID status unknown."
            else -> "Capture stopped — no M1 response."
        }
        _pmkidCaptureState.update {
            it.copy(
                running = false,
                stopping = false,
                status = status,
                error = existingError
                    ?: if (timedOut) {
                        "No M1 EAPOL frame was received before the timeout."
                    } else {
                        null
                    },
            )
        }
        appendLog(
            "PMKID capture: $status",
            level = if (existingError.isNullOrBlank()) LogLevel.INFO else LogLevel.ERROR,
        )
        addHistory(
            "pmkid",
            status,
            if (existingError.isNullOrBlank()) HistoryLevel.INFO else HistoryLevel.ERROR,
        )
        return
    }

    if (pmkid.isAllZero) {
        val status = "Not vulnerable — PMKID not leaked."
        _pmkidCaptureState.update {
            it.copy(
                running = false,
                stopping = false,
                pmkid = pmkid,
                wpa22000Line = null,
                capturePath = null,
                captureUri = null,
                exportPath = null,
                status = status,
                error = null,
            )
        }
        appendLog("PMKID capture: $status")
        addHistory("pmkid", status, HistoryLevel.INFO)
        return
    }

    if (pmkidCombineArtifacts) {
        if (frames.isNotEmpty()) {
            pmkidAutoCollectedFrames.addAll(frames)
        }
        val alreadyCollected = pmkidAutoCollectedPmkids.any {
            it.pmkidHex.equals(pmkid.pmkidHex, ignoreCase = true) &&
                it.bssid.equals(pmkid.bssid, ignoreCase = true) &&
                it.station.equals(pmkid.station, ignoreCase = true)
        }
        if (!alreadyCollected) {
            pmkidAutoCollectedPmkids.add(pmkid)
        }
        _pmkidCaptureState.update {
            it.copy(
                running = false,
                stopping = false,
                pmkid = pmkid,
                wpa22000Line = null,
                capturePath = null,
                captureUri = null,
                exportPath = null,
                status = "Vulnerable — PMKID leaked.",
                error = null,
            )
        }
        return
    }

    if (exportRoot == null) {
        _pmkidCaptureState.update {
            it.copy(
                running = false,
                stopping = false,
                pmkid = pmkid,
                wpa22000Line = null,
                status = "Vulnerable — PMKID leaked.",
                error = "PMKID leaked, but no export directory is configured.",
            )
        }
        return
    }

    val displayName = displayNameForTreeUri(exportRoot)
    val pcapRoot = ensureChildDirectory(exportRoot, "Pcap")
    val handshakeDir = pcapRoot?.findFile("Handshakes") ?: pcapRoot?.createDirectory("Handshakes")
    val exportDir = pcapRoot?.findFile("22000") ?: pcapRoot?.createDirectory("22000")
    var pcapPath: String? = null
    var pcapUri: String? = null
    var pcapBytes = _pmkidCaptureState.value.captureBytes
    var exportPath: String? = null
    var firstError: String? = null

    if (handshakeDir != null && frames.isNotEmpty()) {
        runCatching {
            val fileName = targetPmkidCaptureFileName(pmkid.ssid, pmkid.bssid)
            handshakeDir.findFile(fileName)?.delete()
            val documentUri = createPcapDocumentInDirectory(handshakeDir.uri, fileName)
            val output = app.contentResolver.openOutputStream(documentUri, "wt")
                ?: throw IOException("Could not open PMKID capture file")
            val writer = PcapWriter(output, closeOutput = true)
            try {
                frames.forEach { writer.writePacket(it) }
                pcapBytes = writer.bytesWritten
            } finally {
                writer.close()
            }
            pcapPath = "$displayName/Pcap/Handshakes/$fileName"
            pcapUri = documentUri.toString()
        }.onFailure { error ->
            firstError = "PMKID PCAP write failed: ${error.message ?: error.javaClass.simpleName}"
        }
    } else {
        firstError = "No PMKID frames were buffered for PCAP export."
    }

    val exportablePmkid = !pmkid.isAllZero
    val line = if (exportablePmkid) Wpa22000Exporter.buildPmkidLine(pmkid) else null
    if (exportablePmkid) {
        if (exportDir != null && line != null) {
            runCatching {
                val fileName = targetPmkid22000FileName(pmkid.ssid, pmkid.bssid)
                exportDir.findFile(fileName)?.delete()
                val documentUri = DocumentsContract.createDocument(
                    app.contentResolver,
                    exportDir.uri,
                    "application/octet-stream",
                    fileName,
                ) ?: throw IOException("Storage provider did not create the .22000 file")
                app.contentResolver.openOutputStream(documentUri, "wt")?.bufferedWriter()?.use { writer ->
                    writer.write(line)
                    writer.newLine()
                } ?: throw IOException("Could not open the .22000 export file")
                exportPath = "$displayName/Pcap/22000/$fileName"
            }.onFailure { error ->
                firstError = firstError
                    ?: "PMKID .22000 write failed: ${error.message ?: error.javaClass.simpleName}"
            }
        } else if (line == null) {
            firstError = firstError ?: "SSID unavailable; WPA*01 .22000 export skipped."
        }
    }

    val status = when {
        pmkid.isAllZero -> "Not vulnerable — PMKID not leaked."
        pcapPath != null && exportPath != null -> "Vulnerable — PMKID leaked and exported."
        pcapPath != null -> "Vulnerable — PMKID leaked; PCAP saved."
        else -> "Vulnerable — PMKID leaked."
    }
    _pmkidCaptureState.update {
        it.copy(
            running = false,
            stopping = false,
            pmkid = pmkid,
            packetCount = _sniffPacketCount.value,
            captureBytes = pcapBytes,
            capturePath = pcapPath,
            captureUri = pcapUri,
            exportPath = exportPath,
            wpa22000Line = line,
            status = status,
            error = firstError,
        )
    }
    appendLog(
        "PMKID capture: $status",
        level = when {
            pmkid.isAllZero -> LogLevel.INFO
            firstError == null -> LogLevel.SUCCESS
            else -> LogLevel.ERROR
        },
    )
    addHistory(
        "pmkid",
        status,
        when {
            pmkid.isAllZero -> HistoryLevel.INFO
            firstError == null -> HistoryLevel.SUCCESS
            else -> HistoryLevel.ERROR
        },
    )
}

/**
 * Writes an automatically converted WPA*01 `.22000` line to the selected
 * NRSuite root under `Pcap/22000/`. Used by remote PMKID download handling.
 */
internal fun MainViewModel.exportPmkid22000ToRootIfConfigured(
    pmkid: CapturedPmkid,
    line: String,
) {
    val rootUri = _exportDirectory.value ?: return
    if (line.isBlank()) return
    scope.launch(Dispatchers.IO) {
        runCatching {
            val pcapRoot = ensureChildDirectory(rootUri, "Pcap")
            val outDir = pcapRoot?.let { it.findFile("22000") ?: it.createDirectory("22000") }
                ?: error("Could not create Pcap/22000 directory")
            val fileName = targetPmkid22000FileName(pmkid.ssid, pmkid.bssid)
            outDir.findFile(fileName)?.delete()
            val documentUri = DocumentsContract.createDocument(
                app.contentResolver,
                outDir.uri,
                "application/octet-stream",
                fileName,
            ) ?: error("Storage provider did not create the .22000 file")
            app.contentResolver.openOutputStream(documentUri, "wt")?.bufferedWriter()?.use { writer ->
                writer.write(line)
                writer.newLine()
            } ?: error("Could not open the .22000 export file")
            appendLog(
                "PMKID .22000 exported to ${displayNameForTreeUri(rootUri)}/Pcap/22000/$fileName.",
                level = LogLevel.SUCCESS,
            )
        }.onFailure { error ->
            appendLog(
                "PMKID .22000 export failed: ${error.message ?: error.javaClass.simpleName}",
                level = LogLevel.ERROR,
            )
        }
    }
}

private const val PMKID_ASSOC_TRIGGER_INTERVAL_MS = 2_500L
