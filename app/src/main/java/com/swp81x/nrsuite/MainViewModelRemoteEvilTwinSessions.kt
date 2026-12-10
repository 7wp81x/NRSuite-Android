package com.swp81x.nrsuite

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.credentials.CapturedCredential
import com.swp81x.nrsuite.core.credentials.CredentialSession
import com.swp81x.nrsuite.core.credentials.CredentialSource
import com.swp81x.nrsuite.core.credentials.CredentialStatus
import com.swp81x.nrsuite.core.credentials.RemoteEvilTwinSession
import com.swp81x.nrsuite.core.credentials.RemoteEvilTwinSessionState
import com.swp81x.nrsuite.core.credentials.RemoteHandshakeAttachment
import com.swp81x.nrsuite.core.credentials.RemoteHandshakeAttachmentSource
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.pcap.PcapReader
import com.swp81x.nrsuite.core.wpa.WpaHandshake
import com.swp81x.nrsuite.core.wpa.WpaHandshakeVerifier
import com.swp81x.nrsuite.core.wpa.analyzeWpaPcap
import com.swp81x.nrsuite.core.wpa.parseWpa22000
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RemoteEvilTwinSessionUiState(
    val verifyingSessionId: String? = null,
    val message: String? = null,
    val error: String? = null,
)

internal fun MainViewModel.loadRemoteEvilTwinSessionsImpl() {
    scope.launch(Dispatchers.IO) {
        var changed = false
        val loaded = remoteEvilTwinSessionStore.loadSessions().map { session ->
            if (session.state == RemoteEvilTwinSessionState.ACTIVE &&
                activeRemoteEvilTwinSession?.id != session.id
            ) {
                changed = true
                session.copy(
                    state = RemoteEvilTwinSessionState.PENDING_HANDSHAKE,
                    endedAt = session.endedAt ?: timestampNow(),
                )
            } else {
                session
            }
        }
        if (changed) {
            remoteEvilTwinSessionStore.saveSessions(loaded)
        }
        _remoteEvilTwinSessions.value = loaded
    }
}

internal fun MainViewModel.startRemoteEvilTwinSessionTracking(
    sessionId: String,
    remoteDeviceId: String,
    ssid: String,
    bssid: String,
    channel: Int?,
    pcapPath: String?,
) {
    val session = RemoteEvilTwinSession(
        id = sessionId,
        remoteDeviceId = remoteDeviceId,
        ssid = ssid,
        bssid = bssid,
        channel = channel,
        startedAt = timestampNow(),
        endedAt = null,
        candidates = emptyList(),
        state = RemoteEvilTwinSessionState.ACTIVE,
        pcapPath = pcapPath,
    )
    activeRemoteEvilTwinSession = session
    upsertRemoteEvilTwinSessionLocked(session)
}

internal fun MainViewModel.recordRemoteEvilTwinCredentialCandidate(credential: CapturedCredential) {
    if (!remotePortalSessionActive ||
        _remotePortalActiveFeature.value != RemotePortalFeature.EVIL_TWIN
    ) {
        return
    }
    val session = activeRemoteEvilTwinSession ?: return
    val updated = session.copy(
        candidates = session.candidates + credential.copy(status = CredentialStatus.PENDING),
        state = if (session.attachedHandshake == null) {
            RemoteEvilTwinSessionState.PENDING_HANDSHAKE
        } else {
            session.state
        },
    )
    activeRemoteEvilTwinSession = updated
    upsertRemoteEvilTwinSessionLocked(updated)
}

internal fun MainViewModel.updateActiveRemoteEvilTwinCandidateStatuses(
    statusByPassword: Map<String, CredentialStatus>,
    handshakeComplete: Boolean,
) {
    val session = activeRemoteEvilTwinSession ?: return
    val updatedCandidates = session.candidates.map { credential ->
        statusByPassword[credential.value]?.let { credential.copy(status = it) }
            ?: credential
    }
    val anyCorrect = updatedCandidates.any { it.status == CredentialStatus.CORRECT }
    val updated = session.copy(
        candidates = updatedCandidates,
        state = when {
            anyCorrect -> RemoteEvilTwinSessionState.VERIFIED
            handshakeComplete -> RemoteEvilTwinSessionState.NO_MATCH
            else -> RemoteEvilTwinSessionState.PENDING_HANDSHAKE
        },
    )
    activeRemoteEvilTwinSession = updated
    upsertRemoteEvilTwinSessionLocked(updated)
}

internal fun MainViewModel.recordActiveRemoteEvilTwinHandshakeAttachment(
    attachment: RemoteHandshakeAttachment,
) {
    val session = activeRemoteEvilTwinSession ?: return
    activeRemoteEvilTwinSession = session.copy(attachedHandshake = attachment)
}

internal fun MainViewModel.finishRemoteEvilTwinSessionImpl() {
    val session = activeRemoteEvilTwinSession ?: run {
        synchronized(credentialLock) { activeCredentialSession = null }
        return
    }
    if (session.candidates.isEmpty()) {
        activeRemoteEvilTwinSession = null
        _remoteEvilTwinSessions.update { sessions -> sessions.filterNot { it.id == session.id } }
        synchronized(credentialLock) { activeCredentialSession = null }
        scope.launch(Dispatchers.IO) {
            runCatching { remoteEvilTwinSessionStore.delete(session.id) }
        }
        return
    }
    val anyCorrect = session.candidates.any { it.status == CredentialStatus.CORRECT }
    val finished = session.copy(
        endedAt = session.endedAt ?: timestampNow(),
        state = when {
            anyCorrect -> RemoteEvilTwinSessionState.VERIFIED
            session.attachedHandshake != null -> RemoteEvilTwinSessionState.NO_MATCH
            else -> RemoteEvilTwinSessionState.PENDING_HANDSHAKE
        },
        pcapPath = session.pcapPath ?: _evilTwinCapturePath.value,
    )
    activeRemoteEvilTwinSession = null
    // Pending remote candidates are kept only in the remote-session store.
    // Validated results were already promoted to CredentialStore by auto-stop
    // or by the attach-handshake verification path.
    synchronized(credentialLock) { activeCredentialSession = null }
    upsertRemoteEvilTwinSessionLocked(finished)
}

internal fun MainViewModel.deleteRemoteEvilTwinSessionImpl(id: String) {
    _remoteEvilTwinSessions.update { sessions -> sessions.filterNot { it.id == id } }
    scope.launch(Dispatchers.IO) {
        runCatching { remoteEvilTwinSessionStore.delete(id) }
    }
}

internal fun MainViewModel.remoteEvilTwinSessionCaptureUri(entry: CapturedHandshakeEntry): Uri? =
    entry.pcapUri?.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: runCatching {
        val file = File(entry.pcapPath)
        if (!file.exists()) return@runCatching null
        androidx.core.content.FileProvider.getUriForFile(
            app,
            "${app.packageName}.fileprovider",
            file,
        )
    }.getOrNull()

internal fun MainViewModel.verifyRemoteEvilTwinSessionWithScannedCaptureImpl(
    sessionId: String,
    entry: CapturedHandshakeEntry,
) {
    val uri = remoteEvilTwinSessionCaptureUri(entry) ?: run {
        _remoteEvilTwinSessionUiState.update {
            it.copy(error = "The selected handshake file no longer exists.")
        }
        return
    }
    verifyRemoteEvilTwinSessionWithPcapImpl(
        sessionId = sessionId,
        uri = uri,
        displayName = entry.displayName,
        source = RemoteHandshakeAttachmentSource.SCANNED_CAPTURE,
        reference = entry.storageKey,
    )
}

internal fun MainViewModel.verifyRemoteEvilTwinSessionWithPcapImpl(
    sessionId: String,
    uri: Uri,
    displayName: String,
    source: RemoteHandshakeAttachmentSource = RemoteHandshakeAttachmentSource.CUSTOM_PCAP,
    reference: String = uri.toString(),
) {
    val session = _remoteEvilTwinSessions.value.firstOrNull { it.id == sessionId } ?: return
    _remoteEvilTwinSessionUiState.value = RemoteEvilTwinSessionUiState(
        verifyingSessionId = sessionId,
        message = "Parsing $displayName…",
    )
    scope.launch(Dispatchers.IO) {
        try {
            val analysis = app.contentResolver.openInputStream(uri)?.use { input ->
                analyzeWpaPcap(PcapReader(input))
            } ?: error("Could not open the selected PCAP.")
            val candidate = selectMatchingHandshake(
                candidates = analysis.completeCandidates.mapNotNull { item ->
                    item.handshake.takeIf { it.isComplete }?.let { handshake ->
                        handshake to item.ssid
                    }
                },
                session = session,
            ) ?: error("No complete M1/M2 handshake matching this session was found.")
            val ssid = session.ssid.ifBlank { candidate.second.orEmpty() }
            verifyRemoteSessionWithHandshake(
                session = session,
                handshake = candidate.first,
                ssid = ssid,
                attachment = RemoteHandshakeAttachment(
                    reference = reference,
                    displayName = displayName,
                    source = source,
                    bssid = candidate.first.bssid?.toMacString().orEmpty(),
                    ssid = ssid,
                    attachedAt = timestampNow(),
                ),
            )
        } catch (error: Throwable) {
            failRemoteSessionVerification(error)
        }
    }
}

internal fun MainViewModel.verifyRemoteEvilTwinSessionWith22000Impl(
    sessionId: String,
    uri: Uri,
    displayName: String,
) {
    val session = _remoteEvilTwinSessions.value.firstOrNull { it.id == sessionId } ?: return
    _remoteEvilTwinSessionUiState.value = RemoteEvilTwinSessionUiState(
        verifyingSessionId = sessionId,
        message = "Parsing $displayName…",
    )
    scope.launch(Dispatchers.IO) {
        try {
            val lines = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readLines().asSequence()
            } ?: error("Could not open the selected .22000 file.")
            val import = parseWpa22000(lines)
            val candidate = selectMatchingHandshake(
                candidates = import.crackable.mapNotNull { record ->
                    record.handshake?.takeIf { it.isComplete }?.let { handshake ->
                        handshake to record.ssid
                    }
                },
                session = session,
            ) ?: error("No complete WPA*02 handshake matching this session was found.")
            val ssid = session.ssid.ifBlank { candidate.second.orEmpty() }
            verifyRemoteSessionWithHandshake(
                session = session,
                handshake = candidate.first,
                ssid = ssid,
                attachment = RemoteHandshakeAttachment(
                    reference = uri.toString(),
                    displayName = displayName,
                    source = RemoteHandshakeAttachmentSource.IMPORTED_22000,
                    bssid = candidate.first.bssid?.toMacString().orEmpty(),
                    ssid = ssid,
                    attachedAt = timestampNow(),
                ),
            )
        } catch (error: Throwable) {
            failRemoteSessionVerification(error)
        }
    }
}

private fun MainViewModel.verifyRemoteSessionWithHandshake(
    session: RemoteEvilTwinSession,
    handshake: WpaHandshake,
    ssid: String,
    attachment: RemoteHandshakeAttachment,
) {
    if (ssid.isBlank()) {
        failRemoteSessionVerification(IllegalArgumentException("The session has no SSID for verification."))
        return
    }
    val updatedCandidates = session.candidates.map { credential ->
        val status = when {
            !WpaHandshakeVerifier.isValidPassphrase(credential.value) ->
                CredentialStatus.INVALID_LENGTH
            WpaHandshakeVerifier.verify(handshake, ssid, credential.value) ->
                CredentialStatus.CORRECT
            else -> CredentialStatus.UNVERIFIED
        }
        credential.copy(status = status, source = CredentialSource.EVIL_TWIN)
    }
    val anyCorrect = updatedCandidates.any { it.status == CredentialStatus.CORRECT }
    val updated = session.copy(
        candidates = updatedCandidates,
        state = if (anyCorrect) {
            RemoteEvilTwinSessionState.VERIFIED
        } else {
            RemoteEvilTwinSessionState.NO_MATCH
        },
        attachedHandshake = attachment,
        lastVerifiedAt = timestampNow(),
        verificationAttemptCount = session.verificationAttemptCount + 1,
    )
    if (activeRemoteEvilTwinSession?.id == updated.id) {
        activeRemoteEvilTwinSession = updated
    }
    upsertRemoteEvilTwinSessionLocked(updated)
    if (anyCorrect) {
        promoteRemoteSessionToCredentialManager(updated)
    }
    _remoteEvilTwinSessionUiState.value = RemoteEvilTwinSessionUiState(
        message = if (anyCorrect) {
            "Verified ${updatedCandidates.size} candidate(s); a matching password was found."
        } else {
            "Checked ${updatedCandidates.size} candidate(s); none matched this handshake."
        },
    )
}

private fun MainViewModel.promoteRemoteSessionToCredentialManager(
    session: RemoteEvilTwinSession,
) {
    val correct = session.candidates.firstOrNull { it.status == CredentialStatus.CORRECT } ?: return
    val credentialSession = CredentialSession(
        id = session.id,
        source = CredentialSource.EVIL_TWIN,
        ssid = session.ssid.ifBlank { "(hidden)" },
        bssid = session.bssid,
        channel = session.channel,
        startedAt = session.startedAt,
        endedAt = session.endedAt ?: timestampNow(),
        pcapPath = session.pcapPath,
        credentials = listOf(correct),
    )
    synchronized(credentialLock) {
        upsertCredentialSessionLocked(credentialSession)
    }
}

private fun MainViewModel.failRemoteSessionVerification(error: Throwable) {
    _remoteEvilTwinSessionUiState.value = RemoteEvilTwinSessionUiState(
        error = error.message ?: error.javaClass.simpleName,
    )
}

private fun MainViewModel.upsertRemoteEvilTwinSessionLocked(session: RemoteEvilTwinSession) {
    _remoteEvilTwinSessions.update { sessions ->
        (sessions.filterNot { it.id == session.id } + session)
            .sortedByDescending { it.startedAt }
    }
    scope.launch(Dispatchers.IO) {
        runCatching { remoteEvilTwinSessionStore.upsert(session) }
    }
}

private fun selectMatchingHandshake(
    candidates: List<Pair<WpaHandshake, String?>>,
    session: RemoteEvilTwinSession,
): Pair<WpaHandshake, String?>? {
    if (candidates.isEmpty()) return null
    val targetBssid = session.bssid.replace(":", "").replace("-", "").uppercase()
    if (targetBssid.isBlank()) return candidates.firstOrNull()
    return candidates.firstOrNull { candidate ->
        candidate.first.bssid?.toMacString()
            ?.replace(":", "")
            ?.uppercase() == targetBssid
    }
}

private fun ByteArray.toMacString(): String =
    joinToString(":") { value -> "%02X".format(value.toInt() and 0xFF) }
