package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.audit.WifiAutoAuditSession
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSessionStatus
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStage
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageRecord
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageStatus
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.sniff.SniffRequest
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WifiAutoAuditUiState(
    val scanning: Boolean = false,
    val target: NetworkTarget? = null,
    val wordlist: ManagedWordlist? = null,
    val running: Boolean = false,
    val paused: Boolean = false,
    val currentStage: WifiAutoAuditStage? = null,
    val stageStatus: WifiAutoAuditStageStatus? = null,
    val status: String = "Scan for a target and choose a wordlist.",
    val error: String? = null,
    val elapsedMs: Long = 0L,
    val captureTimeoutSeconds: Int = 120,
    val sessions: List<WifiAutoAuditSession> = emptyList(),
)

internal fun MainViewModel.loadWifiAutoAuditSessionsImpl() {
    scope.launch(Dispatchers.IO) {
        val sessions = wifiAutoAuditSessionStore.load()
        _wifiAutoAuditState.update { it.copy(sessions = sessions) }
    }
}

internal fun MainViewModel.scanWifiAutoAuditNetworksImpl() {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(scanning = true, error = null) }
    scanWifiForTargets()
    scope.launch {
        var waited = 0L
        while (_scanning.value && waited < 60_000L) {
            delay(250)
            waited += 250
        }
        _wifiAutoAuditState.update { it.copy(scanning = false) }
    }
}

internal fun MainViewModel.selectWifiAutoAuditTargetImpl(target: NetworkTarget?) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(
            target = target,
            error = null,
            status = target?.let { item -> "Target selected: ${item.ssid.ifBlank { item.bssid }}" }
                ?: "Select a target.",
        )
    }
}

internal fun MainViewModel.selectWifiAutoAuditWordlistImpl(wordlist: ManagedWordlist?) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(
            wordlist = wordlist,
            error = null,
            status = if (wordlist == null) {
                it.status
            } else {
                "Wordlist selected: ${wordlist.name}"
            },
        )
    }
}

internal fun MainViewModel.setWifiAutoAuditCaptureTimeoutSecondsImpl(seconds: Int) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(captureTimeoutSeconds = seconds.coerceIn(30, 600))
    }
}

internal fun MainViewModel.startWifiAutoAuditImpl() {
    val state = _wifiAutoAuditState.value
    if (state.running) return
    val target = state.target ?: run {
        _wifiAutoAuditState.update { it.copy(error = "Select a target first.") }
        return
    }
    val wordlist = state.wordlist ?: run {
        _wifiAutoAuditState.update { it.copy(error = "Choose a wordlist first.") }
        return
    }
    if (session == null) {
        _wifiAutoAuditState.update { it.copy(error = "Connect to a device first.") }
        return
    }
    if (_exportDirectory.value == null) {
        _wifiAutoAuditState.update {
            it.copy(error = "Choose the NRSuite root directory in Settings first.")
        }
        return
    }
    if (_scanning.value || _sniffing.value || _crackerRunning.value) {
        _wifiAutoAuditState.update {
            it.copy(error = "Stop the active scan, capture, or cracker first.")
        }
        return
    }

    wifiAutoAuditStopRequested = false
    wifiAutoAuditSkipRequested = false
    val sessionId = System.currentTimeMillis().toString()
    val startedAt = System.currentTimeMillis()
    val captureStage = WifiAutoAuditStageRecord(
        stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
        status = WifiAutoAuditStageStatus.RUNNING,
        startedAt = startedAt,
    )
    val crackerStage = WifiAutoAuditStageRecord(
        stage = WifiAutoAuditStage.WPA_CRACKER,
        status = WifiAutoAuditStageStatus.PENDING,
    )
    val sessionRecord = WifiAutoAuditSession(
        id = sessionId,
        ssid = target.ssid,
        bssid = target.bssid,
        channel = target.channel,
        startedAt = startedAt,
        wordlistName = wordlist.name,
        stages = listOf(captureStage, crackerStage),
    )
    persistWifiAutoAuditSession(sessionRecord)
    _wifiAutoAuditState.update {
        it.copy(
            running = true,
            paused = false,
            currentStage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
            stageStatus = WifiAutoAuditStageStatus.RUNNING,
            status = "Capturing handshake for ${target.ssid.ifBlank { target.bssid }}…",
            error = null,
            elapsedMs = 0L,
        )
    }

    wifiAutoAuditJob = scope.launch {
        var finalStatus = WifiAutoAuditSessionStatus.FAILED
        var finalMessage: String? = null
        var captureName: String? = null
        var resultPassword: String? = null
        var currentStages = listOf(captureStage, crackerStage)
        try {
            val request = SniffRequest(
                fixedMode = true,
                channel = target.channel,
                intervalMs = 500,
                deauthBeforeCapture = true,
                targetBssid = target.bssid,
                targetSsid = target.ssid,
                eapolOnly = true,
                targetNetworkOnly = true,
                deauthCount = 8,
                deauthRetryDuringCapture = true,
                deauthRetryIntervalMs = 5_000,
            )
            startSniffImpl(request, overwriteExisting = true)
            val captureStartedAt = System.currentTimeMillis()
            var handshakeComplete = false
            while (!wifiAutoAuditStopRequested && !wifiAutoAuditSkipRequested) {
                val elapsed = System.currentTimeMillis() - captureStartedAt
                _wifiAutoAuditState.update { it.copy(elapsedMs = elapsed) }
                if (_sniffHandshake.value.isComplete) {
                    handshakeComplete = true
                    if (_sniffing.value) stopSniffImpl()
                    break
                }
                if (!_sniffing.value && elapsed > 3_000L) {
                    finalMessage = "Handshake capture did not start."
                    break
                }
                if (elapsed >= state.captureTimeoutSeconds * 1000L) {
                    finalMessage = "Handshake capture timed out."
                    if (_sniffing.value) stopSniffImpl()
                    break
                }
                delay(250)
            }
            if (wifiAutoAuditSkipRequested && !handshakeComplete) {
                finalMessage = "Handshake capture skipped."
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.SKIPPED,
                    cracker = WifiAutoAuditStageStatus.SKIPPED,
                    message = finalMessage,
                )
                return@launch
            }
            if (wifiAutoAuditStopRequested) {
                if (_sniffing.value) stopSniffImpl()
                finalMessage = "Audit stopped by user."
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.CANCELLED,
                    cracker = WifiAutoAuditStageStatus.CANCELLED,
                    message = finalMessage,
                )
                return@launch
            }
            if (!handshakeComplete) {
                if (_sniffing.value) stopSniffImpl()
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.FAILED,
                    cracker = WifiAutoAuditStageStatus.SKIPPED,
                    message = finalMessage,
                )
                return@launch
            }

            // Let the capture writer flush and close before analysis.
            var waitedForClose = 0L
            while (pcapWriter != null && waitedForClose < 5_000L) {
                delay(100)
                waitedForClose += 100
            }
            val captureUri = _captureDocumentUri.value
            if (captureUri == null) {
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                finalMessage = "Capture file was not created."
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.FAILED,
                    cracker = WifiAutoAuditStageStatus.SKIPPED,
                    message = finalMessage,
                )
                return@launch
            }
            captureName = _capturePath.value
            _wifiAutoAuditState.update {
                it.copy(
                    currentStage = WifiAutoAuditStage.WPA_CRACKER,
                    stageStatus = WifiAutoAuditStageStatus.RUNNING,
                    status = "Handshake captured. Preparing WPA Cracker…",
                )
            }
            currentStages = stageRecords(
                capture = WifiAutoAuditStageStatus.SUCCEEDED,
                cracker = WifiAutoAuditStageStatus.RUNNING,
                message = null,
            )

            setCrackerCustomPcapImpl(captureUri, captureName)
            setCrackerWordlistImpl(
                android.net.Uri.parse(wordlist.uri),
                wordlist.name,
            )
            var waitedForAnalysis = 0L
            while (_crackerTargetsLoading.value && waitedForAnalysis < 15_000L) {
                delay(100)
                waitedForAnalysis += 100
            }
            if (_crackerTargets.value.isEmpty()) {
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                finalMessage = "No crackable handshake was found in the capture."
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.SUCCEEDED,
                    cracker = WifiAutoAuditStageStatus.FAILED,
                    message = finalMessage,
                )
                return@launch
            }
            startCrackerImpl()
            while (_crackerRunning.value || _crackerPaused.value) {
                _wifiAutoAuditState.update {
                    it.copy(
                        paused = _crackerPaused.value,
                        elapsedMs = System.currentTimeMillis() - startedAt,
                        status = _crackerStatus.value ?: it.status,
                    )
                }
                if (wifiAutoAuditStopRequested || wifiAutoAuditSkipRequested) {
                    stopCrackerImpl()
                    break
                }
                delay(250)
            }
            resultPassword = _crackerResult.value
            if (wifiAutoAuditStopRequested) {
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Audit stopped by user. Cracker checkpoint retained."
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.SUCCEEDED,
                    cracker = WifiAutoAuditStageStatus.CANCELLED,
                    message = finalMessage,
                )
            } else if (wifiAutoAuditSkipRequested) {
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Cracking skipped. Cracker checkpoint retained."
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.SUCCEEDED,
                    cracker = WifiAutoAuditStageStatus.SKIPPED,
                    message = finalMessage,
                )
            } else if (resultPassword != null) {
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Password found for ${target.ssid.ifBlank { target.bssid }}."
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.SUCCEEDED,
                    cracker = WifiAutoAuditStageStatus.SUCCEEDED,
                    message = finalMessage,
                )
            } else {
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Wordlist exhausted without a match."
                currentStages = stageRecords(
                    capture = WifiAutoAuditStageStatus.SUCCEEDED,
                    cracker = WifiAutoAuditStageStatus.FAILED,
                    message = finalMessage,
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            finalStatus = WifiAutoAuditSessionStatus.FAILED
            finalMessage = error.message ?: error.javaClass.simpleName
            appendLog("WiFi Auto Audit failed: $finalMessage", LogLevel.ERROR)
        } finally {
            if (_sniffing.value) stopSniffImpl()
            val endedAt = System.currentTimeMillis()
            val completed = sessionRecord.copy(
                endedAt = endedAt,
                status = finalStatus,
                captureName = captureName,
                resultPassword = resultPassword,
                message = finalMessage,
                stages = currentStages,
            )
            persistWifiAutoAuditSession(completed)
            _wifiAutoAuditState.update {
                it.copy(
                    running = false,
                    paused = false,
                    currentStage = null,
                    stageStatus = null,
                    elapsedMs = endedAt - startedAt,
                    status = finalMessage ?: "Audit finished.",
                    error = if (finalStatus == WifiAutoAuditSessionStatus.FAILED) {
                        finalMessage
                    } else {
                        null
                    },
                )
            }
            appendLog(
                "WiFi Auto Audit finished: ${finalStatus.name} — ${finalMessage ?: "no message"}",
                if (finalStatus == WifiAutoAuditSessionStatus.COMPLETED) {
                    LogLevel.SUCCESS
                } else {
                    LogLevel.INFO
                },
            )
            wifiAutoAuditJob = null
            wifiAutoAuditStopRequested = false
            wifiAutoAuditSkipRequested = false
        }
    }
}

internal fun MainViewModel.stopWifiAutoAuditImpl() {
    if (!_wifiAutoAuditState.value.running) return
    wifiAutoAuditStopRequested = true
    if (_crackerRunning.value) stopCrackerImpl()
    if (_sniffing.value) stopSniffImpl()
    _wifiAutoAuditState.update { it.copy(status = "Stopping audit…") }
}

internal fun MainViewModel.skipWifiAutoAuditStageImpl() {
    if (!_wifiAutoAuditState.value.running) return
    wifiAutoAuditSkipRequested = true
    if (_crackerRunning.value) {
        stopCrackerImpl()
    } else if (_sniffing.value) {
        stopSniffImpl()
    }
    _wifiAutoAuditState.update { it.copy(status = "Skipping current stage…") }
}

internal fun MainViewModel.pauseWifiAutoAuditImpl() {
    if (_wifiAutoAuditState.value.running && _crackerRunning.value) {
        pauseCrackerImpl()
        _wifiAutoAuditState.update { it.copy(paused = true) }
    }
}

internal fun MainViewModel.resumeWifiAutoAuditImpl() {
    if (_wifiAutoAuditState.value.running && _crackerPaused.value) {
        resumeCrackerImpl()
        _wifiAutoAuditState.update { it.copy(paused = false) }
    }
}

internal fun MainViewModel.clearWifiAutoAuditSessionsImpl() {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(sessions = emptyList()) }
    scope.launch(Dispatchers.IO) { wifiAutoAuditSessionStore.save(emptyList()) }
}

private fun MainViewModel.persistWifiAutoAuditSession(session: WifiAutoAuditSession) {
    val updated = (listOf(session) + _wifiAutoAuditState.value.sessions
        .filterNot { it.id == session.id })
        .sortedByDescending { it.startedAt }
    _wifiAutoAuditState.update { it.copy(sessions = updated) }
    scope.launch(Dispatchers.IO) { wifiAutoAuditSessionStore.save(updated) }
}

private fun stageRecords(
    capture: WifiAutoAuditStageStatus,
    cracker: WifiAutoAuditStageStatus,
    message: String?,
): List<WifiAutoAuditStageRecord> = listOf(
    WifiAutoAuditStageRecord(
        stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
        status = capture,
        message = message,
    ),
    WifiAutoAuditStageRecord(
        stage = WifiAutoAuditStage.WPA_CRACKER,
        status = cracker,
        message = message,
    ),
)
