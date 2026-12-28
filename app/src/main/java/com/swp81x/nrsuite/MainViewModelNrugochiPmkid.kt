package com.swp81x.nrsuite

import android.provider.DocumentsContract
import com.swp81x.nrsuite.core.capture.targetHandshake22000FileName
import com.swp81x.nrsuite.core.capture.targetPmkid22000FileName
import com.swp81x.nrsuite.core.handshake.AutoHandshakeAttempt
import com.swp81x.nrsuite.core.handshake.AutoHandshakeCaptureKind
import com.swp81x.nrsuite.core.handshake.AutoHandshakePhase
import com.swp81x.nrsuite.core.handshake.AutoHandshakePmkidStatus
import com.swp81x.nrsuite.core.handshake.AutoHandshakeSession
import com.swp81x.nrsuite.core.handshake.AutoHandshakeTarget
import com.swp81x.nrsuite.core.handshake.AutoHandshakeTargetStatus
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.handshake.CapturedMaterialKind
import com.swp81x.nrsuite.core.handshake.NrugochiPmkidTracker
import com.swp81x.nrsuite.core.handshake.clampNrugochiPmkidWaitMs
import com.swp81x.nrsuite.core.handshake.NRUGOCHI_PMKID_RETRY_AFTER_MS
import com.swp81x.nrsuite.core.handshake.shouldExitNrugochiPmkidWindow
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.pcap.PcapWriter
import com.swp81x.nrsuite.core.session.NrSession
import com.swp81x.nrsuite.core.wifi.bandForWifiChannel
import com.swp81x.nrsuite.core.wpa.Wpa22000Exporter
import java.io.IOException
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class NrugochiPmkidStageOutcome(
    val session: AutoHandshakeSession,
    val capturedBssids: Set<String>,
    val capturedCount: Int,
    val fallbackTargets: List<AutoHandshakeTarget>,
)

/**
 * Runs the shared per-channel PMKID stage for NRuGochi.
 *
 * One sniffer session is started on the channel, association triggers are sent
 * to a bounded set of strongest targets, and all replies share a single
 * configurable window (8s by default). Definitive M1 results exit early.
 * Targets without a valid PMKID are returned for the handshake fallback stage.
 */
internal suspend fun MainViewModel.runNrugochiPmkidStage(
    activeSession: NrSession,
    session: AutoHandshakeSession,
    channel: Int,
    candidates: List<AutoHandshakeTarget>,
    waitMs: Long,
): NrugochiPmkidStageOutcome {
    if (candidates.isEmpty()) {
        return NrugochiPmkidStageOutcome(session, emptySet(), 0, emptyList())
    }
    val safeWaitMs = clampNrugochiPmkidWaitMs(waitMs)

    autoHandshake.currentChannel = channel
    autoHandshake.currentPacketCount = AtomicLong(0L)
    autoHandshake.currentEapolCount = AtomicLong(0L)
    autoHandshake.currentDeauthBursts = 0
    autoHandshake.currentM1 = false
    autoHandshake.currentM2 = false
    autoHandshake.currentValid = false
    autoHandshake.currentClient = null
    autoHandshake.currentBssid = null
    autoHandshake.currentAttemptStartedAtMs = System.currentTimeMillis()
    publishAutoHandshake(
        phase = AutoHandshakePhase.PMKID_ASSIST,
        session = session,
        target = candidates.first(),
        currentChannel = channel,
        cycleHandshakeCount = autoHandshake.cycleHandshakeCount,
        cycleTargetCount = candidates.size,
    )
    addAutoHandshakeFeed(
        "Channel $channel: PMKID check for ${candidates.size} AP(s) " +
            "(up to ${safeWaitMs / 1000.0}s).",
    )

    val tracker = NrugochiPmkidTracker(
        candidates.map { it.target.bssid to it.target.ssid },
    )
    val announcedM1 = ConcurrentHashMap.newKeySet<String>()
    val pcapJob = scope.launch(Dispatchers.IO) {
        activeSession.pcap.collect { frame ->
            if (autoHandshake.stopRequested) return@collect
            autoHandshake.currentPacketCount.incrementAndGet()
            tracker.onFrame(frame).forEach { update ->
                if (!update.m1Observed) return@forEach
                autoHandshake.currentM1 = true
                autoHandshake.currentBssid = update.bssid
                if (!announcedM1.add(update.bssid)) return@forEach
                val pmkid = update.pmkid
                when {
                    pmkid == null -> addAutoHandshakeFeed(
                        "${update.bssid}: M1 without PMKID; handshake fallback.",
                        LogLevel.INFO,
                    )
                    pmkid.isAllZero -> addAutoHandshakeFeed(
                        "${update.bssid}: all-zero PMKID; handshake fallback.",
                        LogLevel.INFO,
                    )
                    else -> {
                        autoHandshake.currentValid = true
                        addAutoHandshakeFeed(
                            "${update.bssid}: valid PMKID leaked.",
                            LogLevel.SUCCESS,
                        )
                    }
                }
            }
        }
    }
    autoHandshake.pcapJob = pcapJob
    autoHandshake.activePcapJob = pcapJob

    val startArgs = JSONObject().apply {
        put("mode", "fixed")
        put("band", bandForWifiChannel(channel).wireName)
        put("channel", channel)
        put("eapol_only", true)
        put("all_beacons", true)
    }
    val started = runCatching {
        activeSession.sendCommand("START_SNIFF", startArgs, timeoutMs = 12_000)
    }.getOrNull()
    if (started?.optBoolean("ok") != true) {
        pcapJob.cancelAndJoin()
        autoHandshake.pcapJob = null
        autoHandshake.activePcapJob = null
        val message = "PMKID stage could not start sniffer: " +
            (started?.optString("msg") ?: "timeout")
        addAutoHandshakeFeed("$message; using handshake fallback.", LogLevel.ERROR)
        return finishPmkidFallback(session, candidates, emptySet(), channel, "PMKID capture unavailable")
    }

    delay(120L)
    var anyTriggerSent = false
    for (target in candidates) {
        if (autoHandshake.stopRequested) break
        if (sendNrugochiPmkidTrigger(activeSession, target, channel)) {
            anyTriggerSent = true
        }
    }
    if (!anyTriggerSent) {
        pcapJob.cancelAndJoin()
        autoHandshake.pcapJob = null
        autoHandshake.activePcapJob = null
        runCatching { activeSession.sendCommand("STOP_SNIFF", timeoutMs = 6_000) }
        addAutoHandshakeFeed(
            "Channel $channel: PMKID trigger failed for all targets; handshake fallback.",
            LogLevel.ERROR,
        )
        return finishPmkidFallback(session, candidates, emptySet(), channel, "PMKID trigger failed")
    }

    val windowStart = System.currentTimeMillis()
    val deadline = windowStart + safeWaitMs
    var retrySent = false
    var definitiveSinceMs = 0L
    while (!autoHandshake.stopRequested && System.currentTimeMillis() < deadline) {
        val now = System.currentTimeMillis()
        if (tracker.allDefinitive()) {
            if (definitiveSinceMs == 0L) definitiveSinceMs = now
            if (shouldExitNrugochiPmkidWindow(true, definitiveSinceMs, now)) break
        } else {
            definitiveSinceMs = 0L
        }
        if (!retrySent && now - windowStart >= NRUGOCHI_PMKID_RETRY_AFTER_MS) {
            retrySent = true
            candidates
                .filter {
                    tracker.status(it.bssidKey) == AutoHandshakePmkidStatus.NOT_ATTEMPTED
                }
                .forEach { target ->
                    if (!autoHandshake.stopRequested) {
                        sendNrugochiPmkidTrigger(activeSession, target, channel)
                    }
                }
        }
        delay(100L)
    }

    if (!autoHandshake.stopRequested) {
        // Allow already-queued beacons/M1 frames to drain before stopping.
        delay(150L)
    }
    pcapJob.cancelAndJoin()
    autoHandshake.pcapJob = null
    autoHandshake.activePcapJob = null
    runCatching { activeSession.sendCommand("STOP_SNIFF", timeoutMs = 6_000) }

    val endedAt = System.currentTimeMillis()
    var updatedSession = session
    val capturedKeys = mutableSetOf<String>()
    val fallbackTargets = mutableListOf<AutoHandshakeTarget>()

    for (candidate in candidates) {
        val key = candidate.bssidKey
        val detected = tracker.pmkid(key)?.takeIf { it.isValid && !it.isAllZero }
        val pmkid = detected?.withSsid(candidate.target.ssid)
        if (pmkid != null) {
            val file = saveNrugochiPmkidCapture(
                bssid = candidate.target.bssid,
                frames = tracker.minimalFrames(key),
            )
            val line = Wpa22000Exporter.buildPmkidLine(pmkid)
            if (line != null) {
                exportNrugochi22000IfConfigured(
                    fileName = targetPmkid22000FileName(candidate.target.ssid, candidate.target.bssid),
                    line = line,
                )
            }
            val entry = CapturedHandshakeEntry(
                bssid = candidate.target.bssid,
                ssid = candidate.target.ssid,
                channel = channel,
                pcapPath = file?.absolutePath.orEmpty(),
                capturedAt = timestampNow(),
                captureKind = CapturedMaterialKind.PMKID,
                station = pmkid.station,
                pmkidHex = pmkid.pmkidHex,
                wpa22000Line = line,
                pcapDisplayName = file?.name.orEmpty(),
            )
            if (file != null) {
                exportPcapToRootIfConfigured(file, force = true, subdirectory = "NRuGochi")
                upsertCapturedHandshakeImpl(entry)
            }
            recordAutoHandshakeCapture(candidate.target.bssid)
            enqueuePwnModeVerification(
                handshake = null,
                pmkid = pmkid,
                ssid = candidate.target.ssid,
                entry = entry,
            )
            val attempt = AutoHandshakeAttempt(
                id = "${candidate.target.bssid}-pmkid-$endedAt",
                startedAtMs = windowStart,
                endedAtMs = endedAt,
                channel = channel,
                bssid = candidate.target.bssid,
                pcapPath = file?.absolutePath,
                packetCount = tracker.minimalFrames(key).size.toLong(),
                m1 = true,
                m2 = false,
                valid = true,
                captureKind = AutoHandshakeCaptureKind.PMKID,
                pmkidStatus = AutoHandshakePmkidStatus.VULNERABLE,
                pmkidHex = pmkid.pmkidHex,
            )
            val updatedTarget = candidate.copy(
                status = AutoHandshakeTargetStatus.CAPTURED,
                captureKind = AutoHandshakeCaptureKind.PMKID,
                pmkidStatus = AutoHandshakePmkidStatus.VULNERABLE,
                pmkidHex = pmkid.pmkidHex,
                attempts = candidate.attempts + attempt,
            )
            updatedSession = replaceAutoHandshakeTarget(updatedSession, updatedTarget)
            capturedKeys += key
            addAutoHandshakeFeed(
                "Saved PMKID for ${candidate.target.ssid.ifBlank { candidate.target.bssid }} " +
                    "(${pmkid.pmkidHex.take(8)}…).",
                LogLevel.SUCCESS,
            )
        } else {
            val pmkidStatus = when (tracker.status(key)) {
                AutoHandshakePmkidStatus.NOT_VULNERABLE ->
                    AutoHandshakePmkidStatus.NOT_VULNERABLE
                else -> AutoHandshakePmkidStatus.NO_RESPONSE
            }
            val reason = when (pmkidStatus) {
                AutoHandshakePmkidStatus.NOT_VULNERABLE -> "PMKID not leaked"
                else -> "No M1 response during PMKID window"
            }
            val attempt = AutoHandshakeAttempt(
                id = "${candidate.target.bssid}-pmkid-$endedAt",
                startedAtMs = windowStart,
                endedAtMs = endedAt,
                channel = channel,
                bssid = candidate.target.bssid,
                packetCount = autoHandshake.currentPacketCount.get(),
                valid = false,
                error = reason,
                captureKind = AutoHandshakeCaptureKind.PMKID,
                pmkidStatus = pmkidStatus,
            )
            val updatedTarget = candidate.copy(
                pmkidStatus = pmkidStatus,
                attempts = candidate.attempts + attempt,
            )
            updatedSession = replaceAutoHandshakeTarget(updatedSession, updatedTarget)
            fallbackTargets += updatedTarget
        }
    }

    saveAutoHandshakeSession(updatedSession)
    publishAutoHandshake(
        phase = if (capturedKeys.isNotEmpty()) {
            AutoHandshakePhase.PMKID_FOUND
        } else {
            AutoHandshakePhase.INTERACT
        },
        session = updatedSession,
        target = fallbackTargets.firstOrNull() ?: candidates.firstOrNull(),
        currentChannel = channel,
        cycleHandshakeCount = autoHandshake.cycleHandshakeCount + capturedKeys.size,
        cycleTargetCount = candidates.size,
    )
    addAutoHandshakeFeed(
        if (capturedKeys.isEmpty()) {
            "Channel $channel PMKID: no leaks; ${fallbackTargets.size} target(s) falling back to handshake."
        } else {
            "Channel $channel PMKID: ${capturedKeys.size} captured, " +
                "${fallbackTargets.size} falling back to handshake."
        },
        if (capturedKeys.isNotEmpty()) LogLevel.SUCCESS else LogLevel.INFO,
    )
    return NrugochiPmkidStageOutcome(
        session = updatedSession,
        capturedBssids = capturedKeys,
        capturedCount = capturedKeys.size,
        fallbackTargets = fallbackTargets,
    )
}

private suspend fun MainViewModel.finishPmkidFallback(
    session: AutoHandshakeSession,
    candidates: List<AutoHandshakeTarget>,
    capturedBssids: Set<String>,
    channel: Int,
    reason: String,
): NrugochiPmkidStageOutcome {
    val endedAt = System.currentTimeMillis()
    var updatedSession = session
    val fallback = mutableListOf<AutoHandshakeTarget>()
    for (candidate in candidates) {
        val attempt = AutoHandshakeAttempt(
            id = "${candidate.target.bssid}-pmkid-$endedAt",
            startedAtMs = endedAt,
            endedAtMs = endedAt,
            channel = channel,
            bssid = candidate.target.bssid,
            valid = false,
            error = reason,
            captureKind = AutoHandshakeCaptureKind.PMKID,
            pmkidStatus = AutoHandshakePmkidStatus.NO_RESPONSE,
        )
        val updated = candidate.copy(
            pmkidStatus = AutoHandshakePmkidStatus.NO_RESPONSE,
            attempts = candidate.attempts + attempt,
        )
        updatedSession = replaceAutoHandshakeTarget(updatedSession, updated)
        fallback += updated
    }
    saveAutoHandshakeSession(updatedSession)
    return NrugochiPmkidStageOutcome(
        session = updatedSession,
        capturedBssids = capturedBssids,
        capturedCount = capturedBssids.size,
        fallbackTargets = fallback,
    )
}

private suspend fun MainViewModel.sendNrugochiPmkidTrigger(
    activeSession: NrSession,
    target: AutoHandshakeTarget,
    channel: Int,
): Boolean {
    val args = JSONObject().apply {
        put("bssid", target.target.bssid)
        put("ssid", target.target.ssid)
        put("channel", channel)
        put("band", bandForWifiChannel(channel).wireName)
    }
    val response = runCatching {
        activeSession.sendCommand("PMKID_TRIGGER", args, timeoutMs = 4_000)
    }.getOrNull()
    return response?.optBoolean("ok") == true
}

private suspend fun MainViewModel.saveNrugochiPmkidCapture(
    bssid: String,
    frames: List<ByteArray>,
): File? = withContext(Dispatchers.IO) {
    if (frames.isEmpty()) return@withContext null
    val store = autoHandshakeStore()
    store.ensureDirs()
    val file = store.pmkidCaptureFile(bssid)
    val written = runCatching {
        file.delete()
        val writer = PcapWriter(file)
        try {
            frames.forEach { writer.writePacket(it) }
        } finally {
            writer.close()
        }
        file.exists() && file.length() > 0L
    }.getOrDefault(false)
    if (!written) {
        runCatching { file.delete() }
        null
    } else {
        file
    }
}

internal fun MainViewModel.exportNrugochi22000IfConfigured(
    fileName: String,
    line: String,
) {
    if (line.isBlank()) return
    val rootUri = _exportDirectory.value ?: return
    scope.launch(Dispatchers.IO) {
        runCatching {
            val pcapRoot = ensureChildDirectory(rootUri, "Pcap")
                ?: throw IOException("Could not create Pcap directory")
            val outDir = pcapRoot.findFile("22000") ?: pcapRoot.createDirectory("22000")
                ?: throw IOException("Could not create Pcap/22000 directory")
            outDir.findFile(fileName)?.delete()
            val documentUri = DocumentsContract.createDocument(
                app.contentResolver,
                outDir.uri,
                "application/octet-stream",
                fileName,
            ) ?: throw IOException("Storage provider did not create $fileName")
            app.contentResolver.openOutputStream(documentUri, "wt")
                ?.bufferedWriter()
                ?.use { writer ->
                    writer.write(line)
                    writer.newLine()
                } ?: throw IOException("Could not open $fileName")
            appendLog("NRuGochi .22000 exported to ${displayNameForTreeUri(rootUri)}/Pcap/22000/$fileName.")
        }.onFailure { error ->
            appendLog(
                "NRuGochi .22000 export failed: ${error.message ?: error.javaClass.simpleName}",
                level = LogLevel.ERROR,
            )
        }
    }
}

internal fun nrugochiHandshake22000FileName(ssid: String, bssid: String): String =
    targetHandshake22000FileName(ssid, bssid)
