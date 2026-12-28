package com.swp81x.nrsuite

import android.net.Uri
import com.swp81x.nrsuite.core.audit.WifiAutoAuditPasswordCandidate
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSession
import com.swp81x.nrsuite.core.audit.WifiAutoAuditSessionStatus
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStage
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageRecord
import com.swp81x.nrsuite.core.audit.WifiAutoAuditStageStatus
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.sniff.SniffRequest
import com.swp81x.nrsuite.core.wifi.NetworkTarget
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import com.swp81x.nrsuite.core.wordlist.isWordlistFileName
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.EvilTwinResult
import com.swp81x.nrsuite.core.wpa.WpaHandshake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WifiAutoAuditUiState(
    val scanning: Boolean = false,
    val target: NetworkTarget? = null,
    val running: Boolean = false,
    val paused: Boolean = false,
    val stopping: Boolean = false,
    val currentStage: WifiAutoAuditStage? = null,
    val stageStatus: WifiAutoAuditStageStatus? = null,
    val stages: List<WifiAutoAuditStageRecord> = emptyList(),
    val status: String = "Scan for a target and enable an attack plan.",
    val error: String? = null,
    val elapsedMs: Long = 0L,
    val stageElapsedMs: Long = 0L,
    val captureTimeoutSeconds: Int = 120,
    val captureName: String? = null,
    val captureUri: String? = null,
    val wpsPixiePreferenceEnabled: Boolean = true,
    val wpsPixieEnabled: Boolean = false,
    val pmkidEnabled: Boolean = true,
    val pmkid: com.swp81x.nrsuite.core.wpa.CapturedPmkid? = null,
    val wpsTimeoutSeconds: Int = 90,
    val crackerEnabled: Boolean = true,
    val wordlist: ManagedWordlist? = null,
    val customWordlistUri: String? = null,
    val customWordlistName: String? = null,
    val evilTwinEnabled: Boolean = false,
    val evilTwinTimeoutSeconds: Int = 300,
    val customTemplateSelected: Boolean = false,
    val evilTwinCredentialCount: Int = 0,
    val deauthAssistEnabled: Boolean = true,
    val deauthCount: Int = 8,
    val deauthRetryIntervalMs: Int = 5_000,
    val crackerProgressKnown: Boolean = false,
    val crackerProgressFraction: Float = 0f,
    val crackerTested: Long = 0L,
    val crackerCandidateCount: Long? = null,
    val crackerSpeed: Double = 0.0,
    val crackerEtaSeconds: Long? = null,
    val crackerCurrentTargetIndex: Int = 0,
    val crackerSelectedTargetCount: Int = 0,
    val crackerCurrentTargetSsid: String = "",
    val latestSessionId: String? = null,
    val sessions: List<WifiAutoAuditSession> = emptyList(),
) {
    val effectiveWordlistUri: String?
        get() = customWordlistUri ?: wordlist?.uri

    val effectiveWordlistName: String
        get() = customWordlistName ?: wordlist?.name.orEmpty()
}

internal fun MainViewModel.loadWifiAutoAuditSessionsImpl() {
    scope.launch(Dispatchers.IO) {
        val sessions = wifiAutoAuditSessionStore.load()
        _wifiAutoAuditState.update { it.copy(sessions = sessions) }
    }
}

internal fun MainViewModel.scanWifiAutoAuditNetworksImpl() {
    if (_wifiAutoAuditState.value.running) return
    val connection = _connectionState.value as? ConnectionState.Connected
    if (connection == null) {
        _wifiAutoAuditState.update { it.copy(error = "Connect to a device first.") }
        return
    }
    if (connection.networkRunning) {
        _wifiAutoAuditState.update {
            it.copy(error = "Stop Web Mode before scanning for WiFi targets.")
        }
        return
    }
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
            wpsPixieEnabled = if (target?.wps == true) {
                it.wpsPixiePreferenceEnabled
            } else {
                false
            },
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
            customWordlistUri = null,
            customWordlistName = null,
            error = null,
            status = if (wordlist == null) {
                it.status
            } else {
                "Wordlist selected: ${wordlist.name}"
            },
        )
    }
    if (wordlist != null) {
        saveSharedManagedWordlistImpl(Uri.parse(wordlist.uri), wordlist.name)
    }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditCustomWordlistImpl(uri: Uri, name: String?) {
    if (_wifiAutoAuditState.value.running) return
    val cleanName = selectDocumentDisplayName(
        suppliedName = name,
        queriedName = queryDocumentDisplayNameImpl(uri),
        uriLastPathSegment = uri.lastPathSegment,
        fallback = "wordlist.txt",
    )
    if (!isWordlistFileName(cleanName)) {
        _wifiAutoAuditState.update {
            it.copy(
                error = "Unsupported wordlist file. Choose TXT, LST, DICT, WORDLIST, WL, GZ, or ZIP.",
            )
        }
        return
    }
    _wifiAutoAuditState.update {
        it.copy(
            wordlist = null,
            customWordlistUri = uri.toString(),
            customWordlistName = cleanName,
            error = null,
            status = "Custom wordlist selected: $cleanName",
        )
    }
}

internal fun MainViewModel.clearWifiAutoAuditCustomWordlistImpl() {
    if (_wifiAutoAuditState.value.running) return
    val fallback = wifiToolPreferences.loadAutoAuditConfig().managedWordlist
        ?: wifiToolPreferences.loadLastManagedWordlist()
    _wifiAutoAuditState.update {
        it.copy(
            wordlist = fallback?.let { asset ->
                ManagedWordlist(asset.name, asset.uri, 0L, 0L)
            },
            customWordlistUri = null,
            customWordlistName = null,
            status = "Custom wordlist cleared.",
        )
    }
}

internal fun MainViewModel.setWifiAutoAuditCaptureTimeoutSecondsImpl(seconds: Int) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(captureTimeoutSeconds = seconds.coerceIn(30, 600))
    }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditWpsPixieEnabledImpl(enabled: Boolean) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(
            wpsPixiePreferenceEnabled = enabled,
            wpsPixieEnabled = enabled && it.target?.wps == true,
            error = null,
        )
    }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditPmkidEnabledImpl(enabled: Boolean) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(pmkidEnabled = enabled, error = null) }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditWpsTimeoutSecondsImpl(seconds: Int) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(wpsTimeoutSeconds = seconds.coerceIn(30, 600))
    }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditEvilTwinEnabledImpl(enabled: Boolean) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(evilTwinEnabled = enabled, error = null) }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditEvilTwinTimeoutSecondsImpl(seconds: Int) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update {
        it.copy(evilTwinTimeoutSeconds = seconds.coerceIn(60, 3_600))
    }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditCrackerEnabledImpl(enabled: Boolean) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(crackerEnabled = enabled, error = null) }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditDeauthAssistEnabledImpl(enabled: Boolean) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(deauthAssistEnabled = enabled) }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.setWifiAutoAuditDeauthCountImpl(count: Int) {
    if (_wifiAutoAuditState.value.running) return
    _wifiAutoAuditState.update { it.copy(deauthCount = count.coerceIn(1, 20)) }
    saveWifiAutoAuditConfigImpl()
}

internal fun MainViewModel.startWifiAutoAuditImpl() {
    if (deferStartUntilContinuousScanStopped("WiFi Auto Audit") {
            startWifiAutoAuditImpl()
        }
    ) return
    val state = _wifiAutoAuditState.value
    if (state.running) return
    val connection = _connectionState.value as? ConnectionState.Connected
    if (connection == null) {
        _wifiAutoAuditState.update { it.copy(error = "Connect to a device first.") }
        return
    }
    if (connection.networkRunning) {
        _wifiAutoAuditState.update {
            it.copy(error = "Stop Web Mode before starting WiFi Auto Audit.")
        }
        return
    }
    val target = state.target ?: run {
        _wifiAutoAuditState.update { it.copy(error = "Select a target first.") }
        return
    }
    if (!state.wpsPixieEnabled && !state.pmkidEnabled &&
        !state.evilTwinEnabled && !state.crackerEnabled
    ) {
        _wifiAutoAuditState.update {
            it.copy(error = "Enable at least one attack plan: WPS Pixie, PMKID, Evil Twin, or WPA/WPA2 cracker.")
        }
        return
    }
    val wordlistUri = state.effectiveWordlistUri
    val wordlistName = state.effectiveWordlistName
    if (state.crackerEnabled && wordlistUri.isNullOrBlank()) {
        _wifiAutoAuditState.update { it.copy(error = "Choose a cracking wordlist first.") }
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
    if (_scanning.value || _sniffing.value || _crackerRunning.value || _portalRunning.value) {
        _wifiAutoAuditState.update {
            it.copy(error = "Stop the active scan, capture, portal, or cracker first.")
        }
        return
    }
    val wpsEnabled = state.wpsPixieEnabled && target.wps
    if (state.wpsPixieEnabled && !target.wps) {
        _wifiAutoAuditState.update {
            it.copy(error = "WPS Pixie is enabled, but the selected target does not advertise WPS.")
        }
        return
    }
    if (state.evilTwinEnabled && _evilTwinHtmlUri.value == null) {
        _wifiAutoAuditState.update {
            it.copy(
                error = "Select an Evil Twin portal template or HTML file before starting.",
            )
        }
        return
    }

    wifiAutoAuditStopRequested = false
    wifiAutoAuditSkipRequested = false
    val sessionId = System.currentTimeMillis().toString()
    val startedAt = System.currentTimeMillis()
    val initialStages = buildList {
        if (wpsEnabled) {
            add(WifiAutoAuditStageRecord(WifiAutoAuditStage.WPS_PIXIE))
        }
        if (state.pmkidEnabled) {
            add(WifiAutoAuditStageRecord(WifiAutoAuditStage.PMKID_CAPTURE))
        }
        if (state.crackerEnabled) {
            add(WifiAutoAuditStageRecord(WifiAutoAuditStage.HANDSHAKE_CAPTURE))
            add(WifiAutoAuditStageRecord(WifiAutoAuditStage.WPA_CRACKER))
        }
        if (state.evilTwinEnabled) {
            add(WifiAutoAuditStageRecord(WifiAutoAuditStage.EVIL_TWIN))
        }
    }
    val sessionRecord = WifiAutoAuditSession(
        id = sessionId,
        ssid = target.ssid,
        bssid = target.bssid,
        channel = target.channel,
        startedAt = startedAt,
        wordlistName = wordlistName,
        wordlistUri = wordlistUri,
        stages = initialStages,
        targetRssi = target.rssi,
        targetSecurity = target.security,
        targetWps = target.wps,
        targetVendor = target.vendor,
        portalTemplateName = _evilTwinHtmlName.value.takeIf { state.evilTwinEnabled },
    )
    persistWifiAutoAuditSession(sessionRecord)
    _wifiAutoAuditState.update {
        it.copy(
            running = true,
            paused = false,
            stopping = false,
            currentStage = null,
            stageStatus = null,
            stages = initialStages,
            status = "Preparing WiFi Auto Audit…",
            error = null,
            elapsedMs = 0L,
            stageElapsedMs = 0L,
            captureName = null,
            captureUri = null,
            pmkid = null,
            evilTwinCredentialCount = 0,
            crackerProgressKnown = false,
            crackerProgressFraction = 0f,
            crackerTested = 0L,
            crackerCandidateCount = null,
            crackerSpeed = 0.0,
            crackerEtaSeconds = null,
            crackerCurrentTargetIndex = 0,
            crackerSelectedTargetCount = 0,
            crackerCurrentTargetSsid = "",
            latestSessionId = sessionId,
        )
    }
    updateForegroundService()

    wifiAutoAuditJob = scope.launch {
        var finalStatus = WifiAutoAuditSessionStatus.FAILED
        var finalMessage: String? = null
        var captureName: String? = null
        var captureUri: String? = null
        var capturedWpaHandshake: WpaHandshake? = null
        var resultPassword: String? = null
        var resultPin: String? = null
        var resultSource: String? = null
        var evilTwinCredentials = 0
        var evilTwinCandidateResults = emptyList<WifiAutoAuditPasswordCandidate>()
        var stages = initialStages
        var skippedStageMessage: String? = null
        var skippedByUserToEnd = false
        var lastForegroundUpdateAt = 0L

        fun publishForeground(force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (force || now - lastForegroundUpdateAt >= 1_000L) {
                lastForegroundUpdateAt = now
                updateForegroundService()
            }
        }

        fun replaceStage(
            stage: WifiAutoAuditStage,
            status: WifiAutoAuditStageStatus,
            message: String? = null,
            startedAt: Long? = null,
            endedAt: Long? = null,
        ) {
            val existing = stages.firstOrNull { it.stage == stage }
            val record = WifiAutoAuditStageRecord(
                stage = stage,
                status = status,
                startedAt = startedAt ?: existing?.startedAt,
                endedAt = endedAt,
                message = message,
            )
            stages = if (existing == null) {
                stages + record
            } else {
                stages.map { if (it.stage == stage) record else it }
            }
        }

        fun startStage(stage: WifiAutoAuditStage, message: String) {
            val now = System.currentTimeMillis()
            replaceStage(stage, WifiAutoAuditStageStatus.RUNNING, startedAt = now)
            _wifiAutoAuditState.update {
                it.copy(
                    currentStage = stage,
                    stageStatus = WifiAutoAuditStageStatus.RUNNING,
                    stages = stages,
                    status = message,
                    paused = false,
                    stageElapsedMs = 0L,
                )
            }
            publishForeground(force = true)
        }

        fun finishStage(
            stage: WifiAutoAuditStage,
            status: WifiAutoAuditStageStatus,
            message: String?,
        ) {
            replaceStage(
                stage = stage,
                status = status,
                message = message,
                endedAt = System.currentTimeMillis(),
            )
            _wifiAutoAuditState.update {
                it.copy(
                    currentStage = null,
                    stageStatus = status,
                    stages = stages,
                    paused = false,
                )
            }
            publishForeground(force = true)
        }

        fun updateStageProgress(message: String) {
            _wifiAutoAuditState.update { it.copy(status = message) }
        }

        try {
            if (wpsEnabled && !wifiAutoAuditStopRequested) {
                startStage(WifiAutoAuditStage.WPS_PIXIE, "Trying WPS Pixie for ${target.ssid.ifBlank { target.bssid }}…")
                val wpsStartedAt = System.currentTimeMillis()
                selectWpsTargetImpl(target)
                startWpsPixieLiveAttemptImpl()
                var sawRunning = false
                var wpsSuccess = false
                while (!wifiAutoAuditStopRequested && !wifiAutoAuditSkipRequested) {
                    val current = _wpsPixieLive.value
                    val now = System.currentTimeMillis()
                    val message = current.message.ifBlank {
                        current.stage.ifBlank { "WPS Pixie running…" }
                    }
                    _wifiAutoAuditState.update {
                        it.copy(
                            elapsedMs = now - startedAt,
                            stageElapsedMs = now - wpsStartedAt,
                            status = message,
                        )
                    }
                    publishForeground()
                    if (current.running) sawRunning = true
                    if (current.psk != null) {
                        resultPassword = current.psk
                        resultPin = current.recoveredPin
                        resultSource = "WPS Pixie"
                        wpsSuccess = true
                        break
                    }
                    if (sawRunning && !current.running) {
                        finalMessage = current.error ?: current.message.ifBlank {
                            "WPS Pixie did not recover a PSK."
                        }
                        break
                    }
                    if (!sawRunning && now - wpsStartedAt > 3_000L && !current.running) {
                        finalMessage = current.error ?: "WPS Pixie did not start."
                        break
                    }
                    if (now - wpsStartedAt >= state.wpsTimeoutSeconds * 1000L) {
                        finalMessage = "WPS Pixie timed out."
                        stopWpsPixieLiveAttemptImpl()
                        break
                    }
                    delay(250)
                }
                if (wifiAutoAuditStopRequested) {
                    stopWpsPixieLiveAttemptImpl()
                    finishStage(
                        WifiAutoAuditStage.WPS_PIXIE,
                        WifiAutoAuditStageStatus.CANCELLED,
                        "Audit stopped by user.",
                    )
                    finalStatus = WifiAutoAuditSessionStatus.STOPPED
                    finalMessage = "Audit stopped by user."
                    return@launch
                }
                if (wpsSuccess) {
                    finishStage(
                        WifiAutoAuditStage.WPS_PIXIE,
                        WifiAutoAuditStageStatus.SUCCEEDED,
                        "WPS PSK recovered.",
                    )
                    finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                    finalMessage = "WPS PSK recovered for ${target.ssid.ifBlank { target.bssid }}."
                    return@launch
                }
                if (wifiAutoAuditSkipRequested) {
                    stopWpsPixieLiveAttemptImpl()
                    finishStage(
                        WifiAutoAuditStage.WPS_PIXIE,
                        WifiAutoAuditStageStatus.SKIPPED,
                        "WPS Pixie skipped.",
                    )
                    wifiAutoAuditSkipRequested = false
                    skippedStageMessage = "WPS Pixie skipped."
                } else {
                    finishStage(
                        WifiAutoAuditStage.WPS_PIXIE,
                        if (finalMessage?.contains("timed out", ignoreCase = true) == true) {
                            WifiAutoAuditStageStatus.TIMED_OUT
                        } else {
                            WifiAutoAuditStageStatus.FAILED
                        },
                        finalMessage,
                    )
                    skippedStageMessage = finalMessage
                }
            }

            if (wifiAutoAuditStopRequested) {
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Audit stopped by user."
                return@launch
            }

            var pmkidForCracker: CapturedPmkid? = null
            if (state.pmkidEnabled) {
                startStage(
                    WifiAutoAuditStage.PMKID_CAPTURE,
                    "Capturing PMKID for ${target.ssid.ifBlank { target.bssid }}…",
                )
                val pmkidStartedAt = System.currentTimeMillis()
                startPmkidCaptureImpl(
                    PmkidCaptureRequest(
                        targetBssid = target.bssid,
                        targetSsid = target.ssid,
                        channel = target.channel,
                        timeoutSeconds = 60,
                    ),
                )
                var capturedPmkid: CapturedPmkid? = null
                var pmkidFailure: String? = null
                var pmkidTimedOut = false
                while (!wifiAutoAuditStopRequested && !wifiAutoAuditSkipRequested) {
                    val now = System.currentTimeMillis()
                    val pmkidState = _pmkidCaptureState.value
                    _wifiAutoAuditState.update {
                        it.copy(
                            elapsedMs = now - startedAt,
                            stageElapsedMs = now - pmkidStartedAt,
                            status = pmkidState.status,
                            pmkid = pmkidState.pmkid,
                        )
                    }
                    publishForeground()
                    if (!pmkidState.running && !pmkidState.stopping) {
                        capturedPmkid = pmkidState.pmkid
                        pmkidTimedOut = pmkidState.status.contains("Timed out", ignoreCase = true)
                        if (capturedPmkid == null) {
                            pmkidFailure = pmkidState.error ?: if (pmkidState.m1Seen) {
                                "PMKID not leaked; continuing to handshake capture."
                            } else {
                                "No M1 response was received."
                            }
                        }
                        break
                    }
                    delay(250)
                }
                if (wifiAutoAuditStopRequested) {
                    if (_usbCaptureMode.value == UsbCaptureMode.PMKID) stopPmkidCaptureImpl()
                    finishStage(
                        WifiAutoAuditStage.PMKID_CAPTURE,
                        WifiAutoAuditStageStatus.CANCELLED,
                        "Audit stopped by user.",
                    )
                    finalStatus = WifiAutoAuditSessionStatus.STOPPED
                    finalMessage = "Audit stopped by user."
                    return@launch
                }
                if (wifiAutoAuditSkipRequested) {
                    if (_usbCaptureMode.value == UsbCaptureMode.PMKID) stopPmkidCaptureImpl()
                    finishStage(
                        WifiAutoAuditStage.PMKID_CAPTURE,
                        WifiAutoAuditStageStatus.SKIPPED,
                        "PMKID capture skipped.",
                    )
                    wifiAutoAuditSkipRequested = false
                    skippedStageMessage = "PMKID capture skipped."
                } else if (capturedPmkid == null) {
                    finishStage(
                        WifiAutoAuditStage.PMKID_CAPTURE,
                        if (pmkidTimedOut ||
                            pmkidFailure?.contains("timed out", ignoreCase = true) == true
                        ) {
                            WifiAutoAuditStageStatus.TIMED_OUT
                        } else {
                            WifiAutoAuditStageStatus.FAILED
                        },
                        pmkidFailure,
                    )
                    skippedStageMessage = pmkidFailure
                } else if (!capturedPmkid.isValid) {
                    val message = "PMKID not leaked (all-zero value); continuing to handshake capture."
                    _wifiAutoAuditState.update { it.copy(pmkid = capturedPmkid) }
                    finishStage(
                        WifiAutoAuditStage.PMKID_CAPTURE,
                        WifiAutoAuditStageStatus.FAILED,
                        message,
                    )
                    skippedStageMessage = message
                } else {
                    _wifiAutoAuditState.update { it.copy(pmkid = capturedPmkid) }
                    finishStage(
                        WifiAutoAuditStage.PMKID_CAPTURE,
                        WifiAutoAuditStageStatus.SUCCEEDED,
                        "PMKID leaked — AP is vulnerable.",
                    )
                    if (state.crackerEnabled) {
                        finishStage(
                            WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                            WifiAutoAuditStageStatus.SKIPPED,
                            "Skipped: PMKID leaked (valid).",
                        )
                    }
                    pmkidForCracker = capturedPmkid
                }
            }

            if (wifiAutoAuditStopRequested) {
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Audit stopped by user."
                return@launch
            }

            if (state.crackerEnabled) {
                var crackerPrepared = false
                if (pmkidForCracker != null) {
                    startStage(WifiAutoAuditStage.WPA_CRACKER, "Preparing PMKID verification…")
                    setCrackerPmkidTargetImpl(pmkidForCracker)
                    setCrackerWordlistImpl(
                        Uri.parse(wordlistUri.orEmpty()),
                        wordlistName,
                    )
                    crackerPrepared = true
                } else {
                    startStage(
                        WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                        "Capturing handshake for ${target.ssid.ifBlank { target.bssid }}…",
                    )
                    val captureStarted = System.currentTimeMillis()
                    var handshakeComplete = false
                    val request = SniffRequest(
                        fixedMode = true,
                        channel = target.channel,
                        intervalMs = 500,
                        deauthBeforeCapture = state.deauthAssistEnabled,
                        targetBssid = target.bssid,
                        targetSsid = target.ssid,
                        eapolOnly = true,
                        targetNetworkOnly = true,
                        deauthCount = if (state.deauthAssistEnabled) state.deauthCount else 0,
                        deauthRetryDuringCapture = state.deauthAssistEnabled,
                        deauthRetryIntervalMs = state.deauthRetryIntervalMs,
                    )
                    startSniffImpl(request, overwriteExisting = true)
                    var handshakeFailure: String? = null
                    while (!wifiAutoAuditStopRequested && !wifiAutoAuditSkipRequested) {
                        val now = System.currentTimeMillis()
                        _wifiAutoAuditState.update {
                            it.copy(
                                elapsedMs = now - startedAt,
                                stageElapsedMs = now - captureStarted,
                                status = if (state.deauthAssistEnabled) {
                                    "Capturing handshake with deauth assist…"
                                } else {
                                    "Capturing handshake passively…"
                                },
                            )
                        }
                        publishForeground()
                        if (_sniffHandshake.value.isComplete) {
                            handshakeComplete = true
                            if (_sniffing.value) stopSniffImpl()
                            break
                        }
                        if (!_sniffing.value && now - captureStarted > 3_000L) {
                            handshakeFailure = "Handshake capture did not start."
                            break
                        }
                        if (now - captureStarted >= state.captureTimeoutSeconds * 1000L) {
                            handshakeFailure = "Handshake capture timed out."
                            if (_sniffing.value) stopSniffImpl()
                            break
                        }
                        delay(250)
                    }
                    if (wifiAutoAuditStopRequested) {
                        if (_sniffing.value) stopSniffImpl()
                        finishStage(
                            WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                            WifiAutoAuditStageStatus.CANCELLED,
                            "Audit stopped by user.",
                        )
                        finalStatus = WifiAutoAuditSessionStatus.STOPPED
                        finalMessage = "Audit stopped by user."
                        return@launch
                    }
                    if (wifiAutoAuditSkipRequested) {
                        if (_sniffing.value) stopSniffImpl()
                        finishStage(
                            WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                            WifiAutoAuditStageStatus.SKIPPED,
                            "Handshake capture skipped.",
                        )
                        wifiAutoAuditSkipRequested = false
                        skippedStageMessage = "Handshake capture skipped."
                        skippedByUserToEnd = true
                    } else if (!handshakeComplete) {
                        if (_sniffing.value) stopSniffImpl()
                        finishStage(
                            WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                            if (handshakeFailure?.contains("timed out", ignoreCase = true) == true) {
                                WifiAutoAuditStageStatus.TIMED_OUT
                            } else {
                                WifiAutoAuditStageStatus.FAILED
                            },
                            handshakeFailure,
                        )
                        skippedStageMessage = handshakeFailure
                    } else {
                        // Let the capture writer flush and close before analysis.
                        var waitedForClose = 0L
                        while (pcapWriter != null && waitedForClose < 5_000L) {
                            delay(100)
                            waitedForClose += 100
                        }
                        capturedWpaHandshake = _sniffWpaHandshake.value
                        val captureDocumentUri = _captureDocumentUri.value
                        if (captureDocumentUri == null) {
                            finishStage(
                                WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                                WifiAutoAuditStageStatus.FAILED,
                                "Capture file was not created.",
                            )
                            skippedStageMessage = "Capture file was not created."
                        } else {
                            captureName = _capturePath.value
                            captureUri = captureDocumentUri.toString()
                            finishStage(
                                WifiAutoAuditStage.HANDSHAKE_CAPTURE,
                                WifiAutoAuditStageStatus.SUCCEEDED,
                                "Handshake captured.",
                            )
                            _wifiAutoAuditState.update {
                                it.copy(captureName = captureName, captureUri = captureUri)
                            }
                            startStage(WifiAutoAuditStage.WPA_CRACKER, "Preparing WPA Cracker…")
                            setCrackerCustomPcapImpl(captureDocumentUri, captureName)
                            setCrackerWordlistImpl(
                                Uri.parse(wordlistUri.orEmpty()),
                                wordlistName,
                            )
                            crackerPrepared = true
                        }
                    }
                }

                if (crackerPrepared) {
                    var waitedForAnalysis = 0L
                    while (_crackerTargetsLoading.value && waitedForAnalysis < 15_000L) {
                        delay(100)
                        waitedForAnalysis += 100
                    }
                    if (_crackerTargets.value.isEmpty()) {
                        finishStage(
                            WifiAutoAuditStage.WPA_CRACKER,
                            WifiAutoAuditStageStatus.FAILED,
                            "No crackable handshake or PMKID was found.",
                        )
                        skippedStageMessage = "No crackable handshake or PMKID was found."
                    } else {
                        startCrackerImpl()
                        while (_crackerRunning.value || _crackerPaused.value) {
                            val now = System.currentTimeMillis()
                            _wifiAutoAuditState.update {
                                it.copy(
                                    paused = _crackerPaused.value,
                                    elapsedMs = now - startedAt,
                                    stageElapsedMs = now - (stages.firstOrNull {
                                        it.stage == WifiAutoAuditStage.WPA_CRACKER
                                    }?.startedAt ?: now),
                                    status = _crackerStatus.value ?: it.status,
                                    crackerProgressKnown = _crackerProgressKnown.value,
                                    crackerProgressFraction = _crackerProgressFraction.value,
                                    crackerTested = _crackerTested.value,
                                    crackerCandidateCount = _crackerWordlistCandidateCount.value,
                                    crackerSpeed = _crackerSpeed.value,
                                    crackerEtaSeconds = _crackerEtaSeconds.value,
                                    crackerCurrentTargetIndex = _crackerCurrentTargetIndex.value,
                                    crackerSelectedTargetCount = _crackerSelectedTargetCount.value,
                                    crackerCurrentTargetSsid = _crackerCurrentTargetSsid.value,
                                )
                            }
                            publishForeground()
                            if (wifiAutoAuditStopRequested || wifiAutoAuditSkipRequested) {
                                stopCrackerImpl()
                                break
                            }
                            delay(250)
                        }
                        resultPassword = _crackerResult.value
                        if (wifiAutoAuditStopRequested) {
                            finishStage(
                                WifiAutoAuditStage.WPA_CRACKER,
                                WifiAutoAuditStageStatus.CANCELLED,
                                "Audit stopped by user. Cracker checkpoint retained.",
                            )
                            finalStatus = WifiAutoAuditSessionStatus.STOPPED
                            finalMessage = "Audit stopped by user. Cracker checkpoint retained."
                            return@launch
                        } else if (wifiAutoAuditSkipRequested) {
                            finishStage(
                                WifiAutoAuditStage.WPA_CRACKER,
                                WifiAutoAuditStageStatus.SKIPPED,
                                "Cracking skipped. Cracker checkpoint retained.",
                            )
                            wifiAutoAuditSkipRequested = false
                            skippedStageMessage = "Cracking skipped. Cracker checkpoint retained."
                            skippedByUserToEnd = true
                        } else if (resultPassword != null) {
                            resultSource = if (pmkidForCracker != null) {
                                "PMKID cracker"
                            } else {
                                "WPA/WPA2 cracker"
                            }
                            finishStage(
                                WifiAutoAuditStage.WPA_CRACKER,
                                WifiAutoAuditStageStatus.SUCCEEDED,
                                "Password recovered.",
                            )
                            finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                            finalMessage = "Password found for ${target.ssid.ifBlank { target.bssid }}."
                            return@launch
                        } else {
                            finishStage(
                                WifiAutoAuditStage.WPA_CRACKER,
                                WifiAutoAuditStageStatus.FAILED,
                                "Completed with no match.",
                            )
                            skippedStageMessage = "Completed with no match."
                        }
                    }
                }
            }

            if (wifiAutoAuditStopRequested) {
                finalStatus = WifiAutoAuditSessionStatus.STOPPED
                finalMessage = "Audit stopped by user."
                return@launch
            }

            if (state.evilTwinEnabled) {
                startStage(
                    WifiAutoAuditStage.EVIL_TWIN,
                    "Starting Evil Twin fallback for ${target.ssid.ifBlank { target.bssid }}…",
                )
                val evilStartedAt = System.currentTimeMillis()
                val passwordsBeforeAudit = _evilTwinPasswords.value
                val resultsBeforeAudit = _evilTwinResults.value
                val passwordBaseline = passwordsBeforeAudit.size
                val firmwareNoticeBeforeAudit = _portalFirmwareNoticeEnabled.value
                _portalFirmwareNoticeEnabled.value = false
                wifiAutoAuditValidationHandshake = capturedWpaHandshake
                if (capturedWpaHandshake == null) {
                    appendLog(
                        "WiFi Auto Audit: no completed handshake capture is available; " +
                            "Evil Twin will fall back to its own portal capture for validation.",
                        level = LogLevel.INFO,
                    )
                } else {
                    appendLog(
                        "WiFi Auto Audit: reusing the handshake capture for Evil Twin validation.",
                        level = LogLevel.INFO,
                    )
                }
                wifiAutoAuditEvilTwinCaptureActive = true
                try {
                    if (_evilTwinHtmlUri.value == null) {
                        finishStage(
                            WifiAutoAuditStage.EVIL_TWIN,
                            WifiAutoAuditStageStatus.FAILED,
                            "No Evil Twin portal template was selected.",
                        )
                        finalStatus = WifiAutoAuditSessionStatus.FAILED
                        finalMessage = "Evil Twin fallback could not start: no portal template selected."
                        return@launch
                    }
                    startEvilTwinImpl(target.ssid, target.channel, target.bssid)
                    var sawPortalRunning = false
                    var evilSucceeded = false
                    var evilTimedOut = false
                    var validatedCredentials = 0
                    var candidateResults = emptyList<WifiAutoAuditPasswordCandidate>()
                    var lastVerifiedPasswordCount = passwordBaseline
                    var lastVerifiedHandshakeComplete = false
                    while (!wifiAutoAuditStopRequested && !wifiAutoAuditSkipRequested) {
                        val now = System.currentTimeMillis()
                        val capturedCandidates = (_evilTwinPasswords.value.size - passwordBaseline)
                            .coerceAtLeast(0)
                        evilTwinCredentials = maxOf(evilTwinCredentials, capturedCandidates)
                        if (capturedCandidates > 0) {
                            val handshakeComplete = _portalWpaHandshake.value.isComplete
                            val passwordCount = _evilTwinPasswords.value.size
                            if (passwordCount != lastVerifiedPasswordCount ||
                                handshakeComplete != lastVerifiedHandshakeComplete
                            ) {
                                verifyEvilTwinPasswordsImpl(forceReevaluate = true)
                                lastVerifiedPasswordCount = passwordCount
                                lastVerifiedHandshakeComplete = handshakeComplete
                            }
                            val newCaptured = _evilTwinPasswords.value.drop(passwordBaseline)
                            val newPasswordValues = newCaptured.map { it.value }.toSet()
                            candidateResults = newCaptured.map { captured ->
                                val result = _evilTwinResults.value
                                    .firstOrNull { it.password == captured.value }
                                WifiAutoAuditPasswordCandidate(
                                    password = captured.value,
                                    validated = result?.status == EvilTwinResult.Status.CORRECT,
                                    status = result?.status?.name?.lowercase(),
                                    capturedAt = captured.capturedAt,
                                )
                            }
                            validatedCredentials = candidateResults.count { it.validated }
                            if (validatedCredentials > 0 && resultPassword == null) {
                                resultPassword = candidateResults.firstOrNull { it.validated }?.password
                                resultSource = "Evil Twin"
                            }
                        }
                        evilTwinCandidateResults = candidateResults
                        if (_portalRunning.value) sawPortalRunning = true
                        _wifiAutoAuditState.update {
                            it.copy(
                                elapsedMs = now - startedAt,
                                stageElapsedMs = now - evilStartedAt,
                                evilTwinCredentialCount = capturedCandidates,
                                status = when {
                                    validatedCredentials > 0 ->
                                        "Evil Twin validated $validatedCredentials credential(s)."
                                    sawPortalRunning && capturedCandidates > 0 ->
                                        "Evil Twin running · $capturedCandidates candidate(s); validating…"
                                    sawPortalRunning -> "Evil Twin running · waiting for portal credentials…"
                                    _portalStarting.value -> "Starting Evil Twin portal…"
                                    else -> "Evil Twin portal did not start."
                                },
                            )
                        }
                        publishForeground()
                        if (validatedCredentials > 0) {
                            evilSucceeded = true
                            break
                        }
                        if (sawPortalRunning && !_portalRunning.value && !_portalStarting.value) {
                            break
                        }
                        if (!sawPortalRunning && now - evilStartedAt > 12_000L && !_portalStarting.value) {
                            break
                        }
                        if (now - evilStartedAt >= state.evilTwinTimeoutSeconds * 1000L) {
                            evilTimedOut = true
                            break
                        }
                        delay(500)
                    }
                    if (wifiAutoAuditStopRequested) {
                        stopPortalImpl()
                        waitForPortalStop()
                        finishStage(
                            WifiAutoAuditStage.EVIL_TWIN,
                            WifiAutoAuditStageStatus.CANCELLED,
                            "Audit stopped by user.",
                        )
                        finalStatus = WifiAutoAuditSessionStatus.STOPPED
                        finalMessage = "Audit stopped by user. Evil Twin portal stopped."
                        return@launch
                    }
                    if (wifiAutoAuditSkipRequested) {
                        stopPortalImpl()
                        waitForPortalStop()
                        finishStage(
                            WifiAutoAuditStage.EVIL_TWIN,
                            WifiAutoAuditStageStatus.SKIPPED,
                            "Evil Twin fallback skipped.",
                        )
                        wifiAutoAuditSkipRequested = false
                        finalStatus = WifiAutoAuditSessionStatus.STOPPED
                        finalMessage = "Evil Twin fallback skipped."
                        return@launch
                    }
                    if (evilSucceeded) {
                        stopPortalImpl()
                        waitForPortalStop()
                        finishStage(
                            WifiAutoAuditStage.EVIL_TWIN,
                            WifiAutoAuditStageStatus.SUCCEEDED,
                            "Validated $validatedCredentials credential(s).",
                        )
                        finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                        finalMessage = "Evil Twin validated $validatedCredentials credential(s)."
                    } else if (evilTwinCredentials > 0) {
                        stopPortalImpl()
                        waitForPortalStop()
                        finishStage(
                            WifiAutoAuditStage.EVIL_TWIN,
                            WifiAutoAuditStageStatus.TIMED_OUT,
                            "Captured $evilTwinCredentials candidate(s), but none validated in time.",
                        )
                        finalStatus = WifiAutoAuditSessionStatus.FAILED
                        finalMessage = "Evil Twin captured $evilTwinCredentials candidate(s), " +
                            "but none validated within ${state.evilTwinTimeoutSeconds / 60} min."
                    } else {
                        stopPortalImpl()
                        waitForPortalStop()
                        finishStage(
                            WifiAutoAuditStage.EVIL_TWIN,
                            if (evilTimedOut) {
                                WifiAutoAuditStageStatus.TIMED_OUT
                            } else {
                                WifiAutoAuditStageStatus.FAILED
                            },
                            "Evil Twin produced no credentials.",
                        )
                        finalStatus = WifiAutoAuditSessionStatus.FAILED
                        finalMessage = "Evil Twin produced no credentials."
                    }
                } finally {
                    wifiAutoAuditEvilTwinCaptureActive = false
                    _evilTwinPasswords.value = passwordsBeforeAudit
                    _evilTwinResults.value = resultsBeforeAudit
                    wifiAutoAuditValidationHandshake = null
                    _portalFirmwareNoticeEnabled.value = firmwareNoticeBeforeAudit
                }
                return@launch
            }

            finalStatus = if (skippedByUserToEnd) {
                WifiAutoAuditSessionStatus.STOPPED
            } else {
                WifiAutoAuditSessionStatus.FAILED
            }
            finalMessage = skippedStageMessage ?: "Audit finished without a recoverable result."
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            finalStatus = WifiAutoAuditSessionStatus.FAILED
            finalMessage = error.message ?: error.javaClass.simpleName
            appendLog("WiFi Auto Audit failed: $finalMessage", LogLevel.ERROR)
        } finally {
            if (_sniffing.value) stopSniffImpl()
            if (_wpsPixieLive.value.running) stopWpsPixieLiveAttemptImpl()
            if (_portalRunning.value || _portalStarting.value) {
                stopPortalImpl()
                waitForPortalStop()
            }
            stages = stages.map { record ->
                if (record.status == WifiAutoAuditStageStatus.PENDING) {
                    record.copy(
                        status = if (finalStatus == WifiAutoAuditSessionStatus.STOPPED) {
                            WifiAutoAuditStageStatus.CANCELLED
                        } else {
                            WifiAutoAuditStageStatus.SKIPPED
                        },
                    )
                } else if (record.status == WifiAutoAuditStageStatus.RUNNING) {
                    record.copy(
                        status = if (finalStatus == WifiAutoAuditSessionStatus.STOPPED) {
                            WifiAutoAuditStageStatus.CANCELLED
                        } else {
                            WifiAutoAuditStageStatus.FAILED
                        },
                        endedAt = System.currentTimeMillis(),
                    )
                } else {
                    record
                }
            }
            val endedAt = System.currentTimeMillis()
            val completed = sessionRecord.copy(
                endedAt = endedAt,
                status = finalStatus,
                wordlistUri = wordlistUri,
                captureName = captureName,
                captureUri = captureUri,
                resultPassword = resultPassword,
                resultPin = resultPin,
                resultSource = resultSource,
                evilTwinCredentials = evilTwinCredentials,
                evilTwinCandidates = evilTwinCandidateResults,
                portalTemplateName = _evilTwinHtmlName.value.takeIf { state.evilTwinEnabled },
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
                    running = true,
                    paused = false,
                    stopping = true,
                    currentStage = null,
                    stageStatus = null,
                    stages = stages,
                    elapsedMs = endedAt - startedAt,
                    stageElapsedMs = 0L,
                    captureName = captureName,
                    captureUri = captureUri,
                    evilTwinCredentialCount = evilTwinCredentials,
                    status = "Cleaning up WiFi/Bluetooth modules…",
                    error = null,
                )
            }
            cleanupWifiAutoAuditModules()
            _wifiAutoAuditState.update {
                it.copy(
                    running = false,
                    paused = false,
                    stopping = false,
                    currentStage = null,
                    stageStatus = null,
                    stages = stages,
                    elapsedMs = endedAt - startedAt,
                    stageElapsedMs = 0L,
                    captureName = captureName,
                    captureUri = captureUri,
                    evilTwinCredentialCount = evilTwinCredentials,
                    latestSessionId = sessionId,
                    status = finalMessage ?: "Audit finished.",
                    error = if (finalStatus == WifiAutoAuditSessionStatus.FAILED) {
                        finalMessage
                    } else {
                        null
                    },
                )
            }
            updateForegroundService()
            if (!wifiAutoAuditScreenVisible) clearWifiAutoAuditTransientAssetsImpl()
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
            resumeContinuousScanAfterModuleImpl()
        }
    }
}

internal fun MainViewModel.stopWifiAutoAuditImpl() {
    val current = _wifiAutoAuditState.value
    if (!current.running || current.stopping) return
    wifiAutoAuditStopRequested = true
    _wifiAutoAuditState.update {
        it.copy(stopping = true, status = "Stopping audit and cleaning up modules…")
    }
    if (_crackerRunning.value) stopCrackerImpl()
    if (_sniffing.value) stopSniffImpl()
    if (_wpsPixieLive.value.running) stopWpsPixieLiveAttemptImpl()
    if (_portalRunning.value || _portalStarting.value) stopPortalImpl()
}

internal fun MainViewModel.skipWifiAutoAuditStageImpl() {
    val current = _wifiAutoAuditState.value
    if (!current.running || current.stopping) return
    wifiAutoAuditSkipRequested = true
    if (_crackerRunning.value) {
        stopCrackerImpl()
    } else if (_sniffing.value) {
        stopSniffImpl()
    } else if (_wpsPixieLive.value.running) {
        stopWpsPixieLiveAttemptImpl()
    } else if (_portalRunning.value || _portalStarting.value) {
        stopPortalImpl()
    }
    _wifiAutoAuditState.update { it.copy(status = "Skipping current stage…") }
}

internal fun MainViewModel.pauseWifiAutoAuditImpl() {
    if (_wifiAutoAuditState.value.running &&
        !_wifiAutoAuditState.value.stopping &&
        _crackerRunning.value
    ) {
        pauseCrackerImpl()
        _wifiAutoAuditState.update { it.copy(paused = true, status = "Cracker paused.") }
    }
}

internal fun MainViewModel.resumeWifiAutoAuditImpl() {
    if (_wifiAutoAuditState.value.running && _crackerPaused.value) {
        resumeCrackerImpl()
        _wifiAutoAuditState.update { it.copy(paused = false) }
    }
}

internal fun MainViewModel.deleteWifiAutoAuditSessionImpl(sessionId: String) {
    val current = _wifiAutoAuditState.value
    if (current.running) return
    val updated = current.sessions.filterNot { it.id == sessionId }
    _wifiAutoAuditState.update {
        it.copy(
            sessions = updated,
            latestSessionId = it.latestSessionId.takeUnless { id -> id == sessionId },
        )
    }
    scope.launch(Dispatchers.IO) { wifiAutoAuditSessionStore.save(updated) }
}

internal fun MainViewModel.resumeWifiAutoAuditSessionImpl(sessionId: String) {
    val current = _wifiAutoAuditState.value
    if (current.running) return
    val saved = current.sessions.firstOrNull { it.id == sessionId } ?: run {
        _wifiAutoAuditState.update { it.copy(error = "Saved audit session was not found.") }
        return
    }
    val managedWordlist = _wordlistLibraryState.value.wordlists.firstOrNull { candidate ->
        val uriMatches = saved.wordlistUri?.isNotBlank() == true &&
            saved.wordlistUri == candidate.uri
        uriMatches || (saved.wordlistName.isNotBlank() && candidate.name == saved.wordlistName)
    }
    val resumeWordlistUri = managedWordlist?.uri ?: saved.wordlistUri
    val resumeWordlistName = managedWordlist?.name ?: saved.wordlistName
    val savedNeedsCracker = saved.stages.any {
        it.stage == WifiAutoAuditStage.PMKID_CAPTURE ||
            it.stage == WifiAutoAuditStage.HANDSHAKE_CAPTURE ||
            it.stage == WifiAutoAuditStage.WPA_CRACKER
    }
    if (savedNeedsCracker && resumeWordlistUri.isNullOrBlank()) {
        _wifiAutoAuditState.update {
            it.copy(error = "The saved wordlist is no longer available. Select another wordlist.")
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
            wordlist = managedWordlist,
            customWordlistUri = if (managedWordlist == null) saved.wordlistUri else null,
            customWordlistName = if (managedWordlist == null) saved.wordlistName else null,
            wpsPixieEnabled = saved.stages.any { it.stage == WifiAutoAuditStage.WPS_PIXIE },
            crackerEnabled = saved.stages.any {
                it.stage == WifiAutoAuditStage.HANDSHAKE_CAPTURE ||
                    it.stage == WifiAutoAuditStage.WPA_CRACKER
            },
            pmkidEnabled = saved.stages.any { it.stage == WifiAutoAuditStage.PMKID_CAPTURE },
            evilTwinEnabled = saved.stages.any { it.stage == WifiAutoAuditStage.EVIL_TWIN },
            error = null,
            latestSessionId = saved.id,
            status = "Resuming saved audit for ${saved.ssid.ifBlank { saved.bssid }}…",
        )
    }
    val captureSucceeded = saved.stages.firstOrNull {
        it.stage == WifiAutoAuditStage.HANDSHAKE_CAPTURE
    }?.status == WifiAutoAuditStageStatus.SUCCEEDED
    val captureUri = saved.captureUri
    if (captureSucceeded && !captureUri.isNullOrBlank() && !resumeWordlistUri.isNullOrBlank()) {
        resumeWifiAutoAuditCrackerFromSavedCapture(
            saved = saved,
            target = target,
            wordlistUri = resumeWordlistUri,
            wordlistName = resumeWordlistName,
            captureUri = captureUri,
        )
    } else {
        startWifiAutoAuditImpl()
    }
}

private fun MainViewModel.resumeWifiAutoAuditCrackerFromSavedCapture(
    saved: WifiAutoAuditSession,
    target: NetworkTarget,
    wordlistUri: String,
    wordlistName: String,
    captureUri: String,
) {
    if (session == null) {
        _wifiAutoAuditState.update { it.copy(error = "Connect to a device first.") }
        return
    }
    if (_scanning.value || _sniffing.value || _crackerRunning.value || _portalRunning.value) {
        _wifiAutoAuditState.update {
            it.copy(error = "Stop the active scan, capture, portal, or cracker first.")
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
        resultPin = saved.resultPin,
        wordlistUri = wordlistUri,
        stages = listOf(captureRecord, crackerRecord),
        captureUri = captureUri,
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
            stopping = false,
            currentStage = WifiAutoAuditStage.WPA_CRACKER,
            stageStatus = WifiAutoAuditStageStatus.RUNNING,
            stages = listOf(captureRecord, crackerRecord),
            status = "Resuming WPA Cracker from saved capture…",
            error = null,
            elapsedMs = 0L,
            stageElapsedMs = 0L,
            captureName = saved.captureName,
            captureUri = captureUri,
            wordlist = _wordlistLibraryState.value.wordlists.firstOrNull {
                it.uri == wordlistUri
            },
            customWordlistUri = wordlistUri.takeIf {
                _wordlistLibraryState.value.wordlists.none { wordlist -> wordlist.uri == it }
            },
            customWordlistName = wordlistName.takeIf {
                _wordlistLibraryState.value.wordlists.none { wordlist -> wordlist.uri == wordlistUri }
            },
            crackerEnabled = true,
            latestSessionId = saved.id,
        )
    }
    updateForegroundService()

    wifiAutoAuditJob = scope.launch {
        var finalStatus = WifiAutoAuditSessionStatus.FAILED
        var finalMessage: String? = null
        var resultPassword: String? = null
        var resultPin: String? = null
        var resultSource: String? = null
        var crackerStatus = WifiAutoAuditStageStatus.RUNNING
        var crackerEndedAt: Long? = null
        var lastForegroundUpdateAt = 0L
        fun publishForeground() {
            val now = System.currentTimeMillis()
            if (now - lastForegroundUpdateAt >= 1_000L) {
                lastForegroundUpdateAt = now
                updateForegroundService()
            }
        }
        try {
            setCrackerCustomPcapImpl(Uri.parse(captureUri), saved.captureName ?: "audit capture")
            setCrackerWordlistImpl(Uri.parse(wordlistUri), wordlistName)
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
                        crackerProgressKnown = _crackerProgressKnown.value,
                        crackerProgressFraction = _crackerProgressFraction.value,
                        crackerTested = _crackerTested.value,
                        crackerCandidateCount = _crackerWordlistCandidateCount.value,
                        crackerSpeed = _crackerSpeed.value,
                        crackerEtaSeconds = _crackerEtaSeconds.value,
                        crackerCurrentTargetIndex = _crackerCurrentTargetIndex.value,
                        crackerSelectedTargetCount = _crackerSelectedTargetCount.value,
                        crackerCurrentTargetSsid = _crackerCurrentTargetSsid.value,
                    )
                }
                publishForeground()
                if (wifiAutoAuditStopRequested || wifiAutoAuditSkipRequested) {
                    stopCrackerImpl()
                    break
                }
                delay(250)
            }
            resultPassword = _crackerResult.value
            resultPin = saved.resultPin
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
                resultSource = "WPA/WPA2 cracker"
                crackerStatus = WifiAutoAuditStageStatus.SUCCEEDED
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Password found for ${target.ssid.ifBlank { target.bssid }}."
            } else {
                crackerStatus = WifiAutoAuditStageStatus.FAILED
                finalStatus = WifiAutoAuditSessionStatus.COMPLETED
                finalMessage = "Completed with no match."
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
                resultPin = resultPin,
                resultSource = resultSource,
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
                    running = true,
                    paused = false,
                    stopping = true,
                    currentStage = null,
                    stageStatus = null,
                    stages = completed.stages,
                    elapsedMs = endedAt - resumedAt,
                    stageElapsedMs = 0L,
                    captureName = saved.captureName,
                    captureUri = captureUri,
                    status = "Cleaning up WiFi/Bluetooth modules…",
                    error = null,
                )
            }
            cleanupWifiAutoAuditModules()
            _wifiAutoAuditState.update {
                it.copy(
                    running = false,
                    paused = false,
                    stopping = false,
                    currentStage = null,
                    stageStatus = null,
                    stages = completed.stages,
                    elapsedMs = endedAt - resumedAt,
                    stageElapsedMs = 0L,
                    captureName = saved.captureName,
                    captureUri = captureUri,
                    latestSessionId = saved.id,
                    status = finalMessage ?: "Resumed audit finished.",
                    error = if (finalStatus == WifiAutoAuditSessionStatus.FAILED) {
                        finalMessage
                    } else {
                        null
                    },
                )
            }
            updateForegroundService()
            if (!wifiAutoAuditScreenVisible) clearWifiAutoAuditTransientAssetsImpl()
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
    _wifiAutoAuditState.update { it.copy(sessions = emptyList(), latestSessionId = null) }
    scope.launch(Dispatchers.IO) { wifiAutoAuditSessionStore.save(emptyList()) }
}

private fun MainViewModel.persistWifiAutoAuditSession(session: WifiAutoAuditSession) {
    val updated = (listOf(session) + _wifiAutoAuditState.value.sessions
        .filterNot { it.id == session.id })
        .sortedByDescending { it.startedAt }
    _wifiAutoAuditState.update { it.copy(sessions = updated) }
    scope.launch(Dispatchers.IO) { wifiAutoAuditSessionStore.save(updated) }
}

private suspend fun MainViewModel.waitForPortalStop() {
    var waited = 0L
    while ((_portalStopping.value || _portalRunning.value) && waited < 8_000L) {
        delay(100)
        waited += 100
    }
}

private suspend fun MainViewModel.cleanupWifiAutoAuditModules() {
    wifiAutoAuditValidationHandshake = null
    if (_wpsPixieLive.value.running) stopWpsPixieLiveAttemptImpl()
    if (_sniffing.value) stopSniffImpl()
    if (_crackerRunning.value) stopCrackerImpl()
    if (_portalRunning.value || _portalStarting.value) {
        stopPortalImpl()
        waitForPortalStop()
    }
    stopActiveOperations()
    updateForegroundService()

    val activeSession = session
    if (activeSession == null) {
        appendLog("WiFi Auto Audit cleanup: no active device session.", level = LogLevel.INFO)
        return
    }
    val response = runCatching {
        activeSession.sendCommand("STOP_ALL", timeoutMs = 3_000)
    }.getOrElse { error ->
        appendLog(
            "WiFi Auto Audit cleanup STOP_ALL failed: " +
                (error.message ?: error.javaClass.simpleName),
            level = LogLevel.ERROR,
        )
        null
    }
    if (response?.optBoolean("ok") == true) {
        appendLog("WiFi Auto Audit cleanup: all WiFi/BLE modules stopped.")
    } else if (response != null) {
        appendLog(
            "WiFi Auto Audit cleanup warning: firmware rejected STOP_ALL: " +
                response.optString("msg").ifBlank { "unknown error" },
            level = LogLevel.INFO,
        )
    } else {
        appendLog(
            "WiFi Auto Audit cleanup warning: device did not acknowledge STOP_ALL.",
            level = LogLevel.INFO,
        )
    }
    runCatching { activeSession.refreshStatus(timeoutMs = 3_000) }
}
