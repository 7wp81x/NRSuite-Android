package com.swp81x.nrsuite

import android.net.Uri
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSession
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSessionStatus
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStage
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageRecord
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageStatus
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.sniff.SniffRequest
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    val stageElapsedMs: Long = 0L,
    val captureTimeoutSeconds: Int = 120,
    val captureName: String? = null,
    val captureUri: String? = null,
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
        wordlistUri = wordlist.uri,
        stages = listOf(captureStage, crackerStage),
        targetRssi = target.rssi,
        targetSecurity = target.security,
        targetWps = target.wps,
        targetVendor = target.vendor,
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
            stageElapsedMs = 0L,
            captureName = null,
            captureUri = null,
        )
    }

    wifiAutoAuditJob = scope.launch {
        var finalStatus = WifiAutoAuditSessionStatus.FAILED
        var finalMessage: String? = null
        var captureName: String? = null
        var captureUri: String? = null
        var resultPassword: String? = null
        var captureStartedAt: Long? = startedAt
        var captureEndedAt: Long? = null
        var crackerStartedAt: Long? = null
        var crackerEndedAt: Long? = null
        var captureStageStatus = WifiAutoAuditStageStatus.RUNNING
        var crackerStageStatus = WifiAutoAuditStageStatus.PENDING

        fun currentStages(message: String?): List<WifiAutoAuditStageRecord> = listOf(
            WifiAutoAuditStageRecord(
                stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                status = captureStageStatus,
                startedAt = captureStartedAt,
                endedAt = captureEndedAt,
                message = message.takeIf { captureStageStatus != WifiAutoAuditStageStatus.SUCCEEDED },
            ),
            WifiAutoAuditStageRecord(
                stage = WifiAutoAuditStage.WPA_CRACKER,
                status = crackerStageStatus,
                startedAt = crackerStartedAt,
                endedAt = crackerEndedAt,
                message = message.takeIf { crackerStageStatus != WifiAutoAuditStageStatus.PENDING },
            ),
        )
        var stages = currentStages(null)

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
            val captureStarted = System.currentTimeMillis()
            captureStartedAt = captureStarted
            var handshakeComplete = false
            while (!wifiAutoAuditStopRequested && !wifiAutoAuditSkipRequested) {
                val now = System.currentTimeMillis()
                _wifiAutoAuditState.update {
                    it.copy(
                        elapsedMs = now - startedAt,
                        stageElapsedMs = now - captureStarted,
                    )
                }
                if (_sniffHandshake.value.isComplete) {
                    handshakeComplete = true
                    if (_sniffing.value) stopSniffImpl()
                    break
                }
                if (!_sniffing.value && now - captureStarted > 3_000L) {
                    finalMessage = "Handshake capture did not start."
                    break
                }
                if (now - captureStarted >= state.captureTimeoutSeconds * 1000L) {
                    finalMessage = "Handshake capture timed out."
                    if (_sniffing.value) stopSniffImpl()
                    break
                }
                delay(250)
            }
            if (wifiAutoAuditSkipRequested && !handshakeComplete) {
                captureEndedAt = System.currentTimeMillis()
                captureStageStatus = WifiAutoAuditStageStatus.SKIPPED
                crackerStageStatus = WifiAutoAuditStageStatus.SKIPPED
                finalMessage = "Handshake capture skipped."
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                stages = currentStages(finalMessage)
                return@launch
            }
            if (wifiAutoAuditStopRequested) {
                if (_sniffing.value) stopSniffImpl()
                captureEndedAt = System.currentTimeMillis()
                captureStageStatus = WifiAutoAuditStageStatus.CANCELLED
                crackerStageStatus = WifiAutoAuditStageStatus.CANCELLED
                finalMessage = "Audit stopped by user."
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                stages = currentStages(finalMessage)
                return@launch
            }
            if (!handshakeComplete) {
                if (_sniffing.value) stopSniffImpl()
                captureEndedAt = System.currentTimeMillis()
                captureStageStatus = if (finalMessage?.contains("timed out") == true) {
                    WifiAutoAuditStageStatus.TIMED_OUT
                } else {
                    WifiAutoAuditStageStatus.FAILED
                }
                crackerStageStatus = WifiAutoAuditStageStatus.SKIPPED
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                stages = currentStages(finalMessage)
                return@launch
            }

            captureEndedAt = System.currentTimeMillis()
            // Let the capture writer flush and close before analysis.
            var waitedForClose = 0L
            while (pcapWriter != null && waitedForClose < 5_000L) {
                delay(100)
                waitedForClose += 100
            }
            val captureDocumentUri = _captureDocumentUri.value
            if (captureDocumentUri == null) {
                captureStageStatus = WifiAutoAuditStageStatus.FAILED
                crackerStageStatus = WifiAutoAuditStageStatus.SKIPPED
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                finalMessage = "Capture file was not created."
                stages = currentStages(finalMessage)
                return@launch
            }
            captureName = _capturePath.value
            captureUri = captureDocumentUri.toString()
            captureStageStatus = WifiAutoAuditStageStatus.SUCCEEDED
            crackerStartedAt = System.currentTimeMillis()
            crackerStageStatus = WifiAutoAuditStageStatus.RUNNING
            _wifiAutoAuditState.update {
                it.copy(
                    currentStage = WifiAutoAuditStage.WPA_CRACKER,
                    stageStatus = WifiAutoAuditStageStatus.RUNNING,
                    status = "Handshake captured. Preparing WPA Cracker…",
                    captureName = captureName,
                    captureUri = captureUri,
                    stageElapsedMs = 0L,
                )
            }
            stages = currentStages(null)

            setCrackerCustomPcapImpl(captureDocumentUri, captureName)
            setCrackerWordlistImpl(
                Uri.parse(wordlist.uri),
                wordlist.name,
            )
            var waitedForAnalysis = 0L
            while (_crackerTargetsLoading.value && waitedForAnalysis < 15_000L) {
                delay(100)
                waitedForAnalysis += 100
            }
            if (_crackerTargets.value.isEmpty()) {
                crackerEndedAt = System.currentTimeMillis()
                crackerStageStatus = WifiAutoAuditStageStatus.FAILED
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                finalMessage = "No crackable handshake was found in the capture."
                stages = currentStages(finalMessage)
                return@launch
            }
            startCrackerImpl()
            while (_crackerRunning.value || _crackerPaused.value) {
                val now = System.currentTimeMillis()
                _wifiAutoAuditState.update {
                    it.copy(
                        paused = _crackerPaused.value,
                        elapsedMs = now - startedAt,
                        stageElapsedMs = now - (crackerStartedAt ?: now),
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
            crackerEndedAt = System.currentTimeMillis()
            if (wifiAutoAuditStopRequested) {
                crackerStageStatus = WifiAutoAuditStageStatus.CANCELLED
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Audit stopped by user. Cracker checkpoint retained."
            } else if (wifiAutoAuditSkipRequested) {
                crackerStageStatus = WifiAutoAuditStageStatus.SKIPPED
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Cracking skipped. Cracker checkpoint retained."
            } else if (resultPassword != null) {
                crackerStageStatus = WifiAutoAuditStageStatus.SUCCEEDED
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Password found for ${target.ssid.ifBlank { target.bssid }}."
            } else {
                crackerStageStatus = WifiAutoAuditStageStatus.FAILED
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Wordlist exhausted without a match."
            }
            stages = currentStages(finalMessage)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val now = System.currentTimeMillis()
            if (crackerStageStatus == WifiAutoAuditStageStatus.RUNNING) {
                crackerEndedAt = now
                crackerStageStatus = WifiAutoAuditStageStatus.FAILED
            } else if (captureStageStatus == WifiAutoAuditStageStatus.RUNNING) {
                captureEndedAt = now
                captureStageStatus = WifiAutoAuditStageStatus.FAILED
            }
            finalStatus = WifiAutoAuditSessionStatus.FAILED
            finalMessage = error.message ?: error.javaClass.simpleName
            stages = currentStages(finalMessage)
            appendLog("WiFi Auto Audit failed: $finalMessage", LogLevel.ERROR)
        } finally {
            if (_sniffing.value) stopSniffImpl()
            val endedAt = System.currentTimeMillis()
            val completed = sessionRecord.copy(
                endedAt = endedAt,
                status = finalStatus,
                wordlistUri = wordlist.uri,
                captureName = captureName,
                captureUri = captureUri,
                resultPassword = resultPassword,
                message = finalMessage,
                stages = stages,
                targetRssi = target.rssi,
                targetSecurity = target.security,
                targetWps = target.wps,
                targetVendor = target.vendor,
            )
            persistWifiAutoAuditSession(completed)
            _wifiAutoAuditState.update {
                it.copy(
                    running = false,
                    paused = false,
                    currentStage = null,
                    stageStatus = null,
                    elapsedMs = endedAt - startedAt,
                    stageElapsedMs = 0L,
                    captureName = captureName,
                    captureUri = captureUri,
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

internal fun MainViewModel.resumeWifiAutoAuditSessionImpl(sessionId: String) {
    val current = _wifiAutoAuditState.value
    if (current.running) return
    val saved = current.sessions.firstOrNull { it.id == sessionId } ?: run {
        _wifiAutoAuditState.update { it.copy(error = "Saved audit session was not found.") }
        return
    }
    val wordlist = _wordlistLibraryState.value.wordlists.firstOrNull { candidate ->
        val uriMatches = saved.wordlistUri?.isNotBlank() == true &&
            saved.wordlistUri == candidate.uri
        uriMatches || (saved.wordlistName.isNotBlank() && candidate.name == saved.wordlistName)
    } ?: run {
        _wifiAutoAuditState.update {
            it.copy(
                error = "The saved wordlist '${saved.wordlistName}' is no longer available. " +
                    "Refresh the wordlist library or select another wordlist.",
            )
        }
        return
    }
    val target = NetworkTarget(
        ssid = saved.ssid,
        bssid = saved.bssid,
        channel = saved.channel,
        rssi = saved.targetRssi,
        security = saved.targetSecurity,
        wps = saved.targetWps,
        vendor = saved.targetVendor,
    )
    _wifiAutoAuditState.update {
        it.copy(
            target = target,
            wordlist = wordlist,
            error = null,
            status = "Resuming saved audit for ${saved.ssid.ifBlank { saved.bssid }}…",
        )
    }
    val captureSucceeded = saved.stages.firstOrNull {
        it.stage == WifiAutoAuditStage.HANDSHAKE_CAPTURE
    }?.status == WifiAutoAuditStageStatus.SUCCEEDED
    val captureUri = saved.captureUri
    if (captureSucceeded && !captureUri.isNullOrBlank()) {
        resumeWifiAutoAuditCrackerFromSavedCapture(saved, target, wordlist, captureUri)
    } else {
        startWifiAutoAuditImpl()
    }
}

private fun MainViewModel.resumeWifiAutoAuditCrackerFromSavedCapture(
    saved: WifiAutoAuditSession,
    target: NetworkTarget,
    wordlist: ManagedWordlist,
    captureUri: String,
) {
    if (session == null) {
        _wifiAutoAuditState.update { it.copy(error = "Connect to a device first.") }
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
    val resumedAt = System.currentTimeMillis()
    val captureRecord = saved.stages.firstOrNull {
        it.stage == WifiAutoAuditStage.HANDSHAKE_CAPTURE
    } ?: WifiAutoAuditStageRecord(
        stage = WifiAutoAuditStage.HANDSHAKE_CAPTURE,
        status = WifiAutoAuditStageStatus.SUCCEEDED,
        startedAt = saved.startedAt,
        endedAt = saved.endedAt,
    )
    val crackerRecord = WifiAutoAuditStageRecord(
        stage = WifiAutoAuditStage.WPA_CRACKER,
        status = WifiAutoAuditStageStatus.RUNNING,
        startedAt = resumedAt,
    )
    val resumedSession = saved.copy(
        status = WifiAutoAuditSessionStatus.RUNNING,
        endedAt = null,
        message = null,
        resultPassword = null,
        wordlistUri = wordlist.uri,
        captureUri = captureUri,
        stages = listOf(captureRecord, crackerRecord),
        targetRssi = target.rssi,
        targetSecurity = target.security,
        targetWps = target.wps,
        targetVendor = target.vendor,
    )
    persistWifiAutoAuditSession(resumedSession)
    _wifiAutoAuditState.update {
        it.copy(
            running = true,
            paused = false,
            currentStage = WifiAutoAuditStage.WPA_CRACKER,
            stageStatus = WifiAutoAuditStageStatus.RUNNING,
            status = "Resuming WPA Cracker from saved capture…",
            error = null,
            elapsedMs = 0L,
            stageElapsedMs = 0L,
            captureName = saved.captureName,
            captureUri = captureUri,
        )
    }

    wifiAutoAuditJob = scope.launch {
        var finalStatus = WifiAutoAuditSessionStatus.FAILED
        var finalMessage: String? = null
        var resultPassword: String? = null
        var crackerStatus = WifiAutoAuditStageStatus.RUNNING
        var crackerEndedAt: Long? = null
        try {
            setCrackerCustomPcapImpl(
                Uri.parse(captureUri),
                saved.captureName ?: "audit capture",
            )
            setCrackerWordlistImpl(Uri.parse(wordlist.uri), wordlist.name)
            var waitedForAnalysis = 0L
            while (_crackerTargetsLoading.value && waitedForAnalysis < 15_000L) {
                delay(100)
                waitedForAnalysis += 100
            }
            if (_crackerTargets.value.isEmpty()) {
                crackerEndedAt = System.currentTimeMillis()
                crackerStatus = WifiAutoAuditStageStatus.FAILED
                finalStatus = WifiAutoAuditSessionStatus.FAILED
                finalMessage = "No crackable handshake was found in the saved capture."
                return@launch
            }
            startCrackerImpl()
            while (_crackerRunning.value || _crackerPaused.value) {
                val now = System.currentTimeMillis()
                _wifiAutoAuditState.update {
                    it.copy(
                        paused = _crackerPaused.value,
                        elapsedMs = now - resumedAt,
                        stageElapsedMs = now - resumedAt,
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
            crackerEndedAt = System.currentTimeMillis()
            if (wifiAutoAuditStopRequested) {
                crackerStatus = WifiAutoAuditStageStatus.CANCELLED
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Resumed audit stopped by user. Cracker checkpoint retained."
            } else if (wifiAutoAuditSkipRequested) {
                crackerStatus = WifiAutoAuditStageStatus.SKIPPED
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Resumed cracking skipped. Cracker checkpoint retained."
            } else if (resultPassword != null) {
                crackerStatus = WifiAutoAuditStageStatus.SUCCEEDED
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Password found for ${target.ssid.ifBlank { target.bssid }}."
            } else {
                crackerStatus = WifiAutoAuditStageStatus.FAILED
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Wordlist exhausted without a match."
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            crackerEndedAt = System.currentTimeMillis()
            crackerStatus = WifiAutoAuditStageStatus.FAILED
            finalStatus = WifiAutoAuditSessionStatus.FAILED
            finalMessage = error.message ?: error.javaClass.simpleName
            appendLog("WiFi Auto Audit resume failed: $finalMessage", LogLevel.ERROR)
        } finally {
            val endedAt = System.currentTimeMillis()
            val completed = resumedSession.copy(
                endedAt = endedAt,
                status = finalStatus,
                resultPassword = resultPassword,
                message = finalMessage,
                stages = listOf(
                    captureRecord,
                    crackerRecord.copy(
                        status = crackerStatus,
                        endedAt = crackerEndedAt ?: endedAt,
                        message = finalMessage,
                    ),
                ),
            )
            persistWifiAutoAuditSession(completed)
            _wifiAutoAuditState.update {
                it.copy(
                    running = false,
                    paused = false,
                    currentStage = null,
                    stageStatus = null,
                    elapsedMs = endedAt - resumedAt,
                    stageElapsedMs = 0L,
                    captureName = saved.captureName,
                    captureUri = captureUri,
                    status = finalMessage ?: "Resumed audit finished.",
                    error = if (finalStatus == WifiAutoAuditSessionStatus.FAILED) {
                        finalMessage
                    } else {
                        null
                    },
                )
            }
            appendLog(
                "WiFi Auto Audit resume finished: ${finalStatus.name} — " +
                    (finalMessage ?: "no message"),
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
