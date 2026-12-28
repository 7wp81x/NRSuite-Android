package com.swp81x.nrsuite

import android.provider.DocumentsContract
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.pcap.PcapWriter
import com.swp81x.nrsuite.core.wifi.isValidWifiChannel
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannel
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.Wpa22000Exporter
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class AutoPmkidTargetStatus {
    QUEUED,
    RUNNING,
    LEAKED,
    NOT_LEAKED,
    FAILED,
    CANCELLED,
}

data class AutoPmkidTargetResult(
    val ssid: String,
    val bssid: String,
    val channel: Int,
    val rssi: Int,
    val security: String,
    val status: AutoPmkidTargetStatus = AutoPmkidTargetStatus.QUEUED,
    val pmkidHex: String? = null,
)

data class AutoPmkidUiState(
    val enabled: Boolean = false,
    val running: Boolean = false,
    val stopping: Boolean = false,
    val scanning: Boolean = false,
    val status: String = "Auto PMKID checks nearby non-open networks and combines leaked findings.",
    val targets: List<AutoPmkidTargetResult> = emptyList(),
    val currentIndex: Int = 0,
    val leakedCount: Int = 0,
    val combinedPcapPath: String? = null,
    val combinedPcapUri: String? = null,
    val combined22000Path: String? = null,
    val error: String? = null,
)

private data class AutoPmkidCombinedArtifacts(
    val pcapPath: String? = null,
    val pcapUri: String? = null,
    val exportPath: String? = null,
)

private val AUTO_PMKID_MAC_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
private const val AUTO_PMKID_TARGET_TIMEOUT_SECONDS = 10
private const val AUTO_PMKID_CAPTURE_WAIT_MS = 16_000L

internal fun MainViewModel.autoPmkidCombinedClearImpl() {
    pmkidAutoCollectedFrames.clear()
    pmkidAutoCollectedPmkids.clear()
    _autoPmkidState.update {
        it.copy(
            running = false,
            stopping = false,
            scanning = false,
            targets = emptyList(),
            currentIndex = 0,
            leakedCount = 0,
            combinedPcapPath = null,
            combinedPcapUri = null,
            combined22000Path = null,
            error = null,
        )
    }
}

internal fun MainViewModel.setAutoPmkidEnabledImpl(enabled: Boolean) {
    val state = _autoPmkidState.value
    if (state.running || state.stopping) return
    _autoPmkidState.update {
        if (enabled) {
            it.copy(enabled = true, error = null)
        } else {
            it.copy(
                enabled = false,
                status = "Auto PMKID checks nearby non-open networks and combines leaked findings.",
                targets = emptyList(),
                currentIndex = 0,
                leakedCount = 0,
                combinedPcapPath = null,
                combinedPcapUri = null,
                combined22000Path = null,
                error = null,
            )
        }
    }
}

internal fun MainViewModel.stopAutoPmkidImpl() {
    val state = _autoPmkidState.value
    if (!state.running || state.stopping) return
    autoPmkidStopRequested = true
    _autoPmkidState.update {
        it.copy(
            stopping = true,
            status = if (it.scanning) {
                "Stopping after the current scan…"
            } else {
                "Stopping Auto PMKID…"
            },
        )
    }
    if (_sniffing.value ||
        _pmkidCaptureState.value.running ||
        _pmkidCaptureState.value.stopping
    ) {
        stopPmkidCaptureImpl()
    }
}

internal fun MainViewModel.startAutoPmkidImpl() {
    if (deferStartUntilContinuousScanStopped("Auto PMKID") {
            startAutoPmkidImpl()
        }
    ) return
    val current = _autoPmkidState.value
    if (current.running || current.stopping) return
    if (session == null) {
        _autoPmkidState.update { it.copy(error = "Connect to a device first.") }
        return
    }
    if (_wifiCaptureDirectory.value == null && _exportDirectory.value == null) {
        _autoPmkidState.update {
            it.copy(error = "Choose the NRSuite root directory in Settings first.")
        }
        return
    }
    if (_scanning.value || _sniffing.value || _crackerRunning.value || _portalRunning.value) {
        _autoPmkidState.update {
            it.copy(error = "Stop the active scan, capture, portal, or cracker first.")
        }
        return
    }

    autoPmkidStopRequested = false
    pmkidCombineArtifacts = false
    pmkidAutoCollectedFrames.clear()
    pmkidAutoCollectedPmkids.clear()
    autoPmkidJob?.cancel()
    _autoPmkidState.value = AutoPmkidUiState(
        enabled = true,
        running = true,
        scanning = true,
        status = "Scanning for non-open networks…",
    )

    autoPmkidJob = scope.launch {
        try {
            clearPmkidScanResultsImpl()
            scanWifiForTargetsImpl()
            var scanWaitMs = 0L
            while (_scanning.value && scanWaitMs < 90_000L) {
                delay(200)
                scanWaitMs += 200
            }
            if (autoPmkidStopRequested) {
                _autoPmkidState.update {
                    it.copy(
                        running = false,
                        stopping = false,
                        scanning = false,
                        status = "Auto PMKID stopped.",
                    )
                }
                return@launch
            }

            val targets = _networks.value
                .mapNotNull { it.toAutoPmkidTarget() }
                .distinctBy { it.bssid }
                .sortedByDescending { it.rssi }
            if (targets.isEmpty()) {
                _autoPmkidState.update {
                    it.copy(
                        running = false,
                        scanning = false,
                        status = "No non-open networks found.",
                    )
                }
                return@launch
            }

            _autoPmkidState.update {
                it.copy(
                    scanning = false,
                    targets = targets,
                    currentIndex = 0,
                    status = "Checking ${targets.size} non-open network(s)…",
                )
            }

            var leakedCount = 0
            for ((index, target) in targets.withIndex()) {
                if (autoPmkidStopRequested) break
                _autoPmkidState.update { state ->
                    state.copy(
                        currentIndex = index,
                        targets = state.targets.map {
                            if (it.bssid == target.bssid) {
                                it.copy(status = AutoPmkidTargetStatus.RUNNING)
                            } else {
                                it
                            }
                        },
                        status = "Checking ${index + 1}/${targets.size} · " +
                            target.ssid.ifBlank { target.bssid },
                    )
                }

                pmkidCombineArtifacts = true
                startPmkidCaptureImpl(
                    PmkidCaptureRequest(
                        targetBssid = target.bssid,
                        targetSsid = target.ssid,
                        channel = target.channel,
                        timeoutSeconds = AUTO_PMKID_TARGET_TIMEOUT_SECONDS,
                    ),
                )
                val started = _pmkidCaptureState.value.running ||
                    _pmkidCaptureState.value.stopping
                if (!started) {
                    pmkidCombineArtifacts = false
                    _autoPmkidState.update { state ->
                        state.copy(
                            targets = state.targets.map {
                                if (it.bssid == target.bssid) {
                                    it.copy(status = AutoPmkidTargetStatus.FAILED)
                                } else {
                                    it
                                }
                            },
                        )
                    }
                    continue
                }

                var waitedMs = 0L
                while (!autoPmkidStopRequested &&
                    (_pmkidCaptureState.value.running || _pmkidCaptureState.value.stopping) &&
                    waitedMs < AUTO_PMKID_CAPTURE_WAIT_MS
                ) {
                    delay(150)
                    waitedMs += 150
                }
                if (_pmkidCaptureState.value.running || _pmkidCaptureState.value.stopping) {
                    stopPmkidCaptureImpl()
                    var stopWaitMs = 0L
                    while ((_pmkidCaptureState.value.running ||
                            _pmkidCaptureState.value.stopping) &&
                        stopWaitMs < 4_000L
                    ) {
                        delay(100)
                        stopWaitMs += 100
                    }
                }
                pmkidCombineArtifacts = false

                val result = _pmkidCaptureState.value
                val validPmkid = result.pmkid?.takeIf { it.isValid }
                val targetStatus = when {
                    validPmkid != null -> {
                        leakedCount++
                        AutoPmkidTargetStatus.LEAKED
                    }
                    autoPmkidStopRequested -> AutoPmkidTargetStatus.CANCELLED
                    result.m1Seen -> AutoPmkidTargetStatus.NOT_LEAKED
                    else -> AutoPmkidTargetStatus.FAILED
                }
                _autoPmkidState.update { state ->
                    state.copy(
                        leakedCount = leakedCount,
                        targets = state.targets.map {
                            if (it.bssid == target.bssid) {
                                it.copy(
                                    status = targetStatus,
                                    pmkidHex = validPmkid?.pmkidHex,
                                )
                            } else {
                                it
                            }
                        },
                    )
                }
                delay(250)
            }

            if (autoPmkidStopRequested) {
                _autoPmkidState.update { state ->
                    state.copy(
                        targets = state.targets.map {
                            if (it.status == AutoPmkidTargetStatus.QUEUED ||
                                it.status == AutoPmkidTargetStatus.RUNNING
                            ) {
                                it.copy(status = AutoPmkidTargetStatus.CANCELLED)
                            } else {
                                it
                            }
                        },
                    )
                }
            }

            val artifacts = if (leakedCount > 0) {
                writeCombinedAutoPmkidArtifacts()
            } else {
                AutoPmkidCombinedArtifacts()
            }
            val finalStatus = when {
                autoPmkidStopRequested -> "Auto PMKID stopped."
                leakedCount > 0 ->
                    "Auto PMKID complete — $leakedCount vulnerable AP(s) leaked PMKID."
                else ->
                    "Auto PMKID complete — no PMKIDs leaked."
            }
            _autoPmkidState.update {
                it.copy(
                    running = false,
                    stopping = false,
                    scanning = false,
                    status = finalStatus,
                    leakedCount = leakedCount,
                    combinedPcapPath = artifacts.pcapPath,
                    combinedPcapUri = artifacts.pcapUri,
                    combined22000Path = artifacts.exportPath,
                )
            }
            appendLog(
                "Auto PMKID: $finalStatus",
                level = if (leakedCount > 0) LogLevel.SUCCESS else LogLevel.INFO,
            )
            addHistory(
                "pmkid",
                finalStatus,
                if (leakedCount > 0) HistoryLevel.SUCCESS else HistoryLevel.INFO,
            )
        } catch (cancelled: CancellationException) {
            if (_sniffing.value) stopPmkidCaptureImpl()
            throw cancelled
        } catch (error: Throwable) {
            if (_sniffing.value) stopPmkidCaptureImpl()
            _autoPmkidState.update {
                it.copy(
                    running = false,
                    stopping = false,
                    scanning = false,
                    status = "Auto PMKID failed.",
                    error = error.message ?: error.javaClass.simpleName,
                )
            }
        } finally {
            pmkidCombineArtifacts = false
            autoPmkidJob = null
            if (!_autoPmkidState.value.running) {
                resumeContinuousScanAfterModuleImpl()
            }
        }
    }
}

private fun JSONObject.toAutoPmkidTarget(): AutoPmkidTargetResult? {
    val bssid = optString("bssid").trim().uppercase()
    if (!AUTO_PMKID_MAC_REGEX.matches(bssid)) return null
    val ssid = optString("ssid").trim()
    if (ssid.isBlank()) return null
    val security = optString("security", "").trim()
    if (isOpenAutoPmkidSecurity(security)) return null
    val rawChannel = optInt("channel", 0)
    if (!isValidWifiChannel(rawChannel)) return null
    val channel = normalizeWifiChannel(rawChannel)
    return AutoPmkidTargetResult(
        ssid = ssid,
        bssid = bssid,
        channel = channel,
        rssi = optInt("rssi", -100),
        security = security,
    )
}

private fun isOpenAutoPmkidSecurity(security: String): Boolean {
    val normalized = security.uppercase()
    return "OPEN" in normalized || "NONE" in normalized
}

private suspend fun MainViewModel.writeCombinedAutoPmkidArtifacts(): AutoPmkidCombinedArtifacts =
    withContext(Dispatchers.IO) {
        val rootUri = _wifiCaptureDirectory.value ?: _exportDirectory.value
            ?: return@withContext AutoPmkidCombinedArtifacts()
        val pcapRoot = ensureChildDirectory(rootUri, "Pcap")
            ?: return@withContext AutoPmkidCombinedArtifacts()
        val displayName = displayNameForTreeUri(rootUri)
        val timestamp = System.currentTimeMillis()
        val baseName = "Auto_PMKID_$timestamp"
        var pcapPath: String? = null
        var pcapUri: String? = null
        var exportPath: String? = null

        if (pmkidAutoCollectedFrames.isNotEmpty()) {
            val handshakeDir = pcapRoot.findFile("Handshakes")
                ?: pcapRoot.createDirectory("Handshakes")
            if (handshakeDir != null) {
                val documentUri = createPcapDocumentInDirectory(
                    handshakeDir.uri,
                    "$baseName.pcap",
                )
                val output = app.contentResolver.openOutputStream(documentUri, "wt")
                    ?: throw IOException("Could not open combined Auto PMKID PCAP")
                val writer = PcapWriter(output, closeOutput = true)
                try {
                    pmkidAutoCollectedFrames.forEach { writer.writePacket(it) }
                } finally {
                    writer.close()
                }
                pcapPath = "$displayName/Pcap/Handshakes/$baseName.pcap"
                pcapUri = documentUri.toString()
            }
        }

        val lines = pmkidAutoCollectedPmkids
            .mapNotNull { Wpa22000Exporter.buildPmkidLine(it) }
            .distinct()
        if (lines.isNotEmpty()) {
            val exportDir = pcapRoot.findFile("22000")
                ?: pcapRoot.createDirectory("22000")
            if (exportDir != null) {
                val documentUri = DocumentsContract.createDocument(
                    app.contentResolver,
                    exportDir.uri,
                    "application/octet-stream",
                    "$baseName.22000",
                ) ?: throw IOException("Could not create combined Auto PMKID .22000")
                app.contentResolver.openOutputStream(documentUri, "wt")
                    ?.bufferedWriter()
                    ?.use { writer ->
                        writer.write(lines.joinToString("\n"))
                        writer.newLine()
                    }
                    ?: throw IOException("Could not write combined Auto PMKID .22000")
                exportPath = "$displayName/Pcap/22000/$baseName.22000"
            }
        }

        AutoPmkidCombinedArtifacts(
            pcapPath = pcapPath,
            pcapUri = pcapUri,
            exportPath = exportPath,
        )
    }
