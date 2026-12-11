package com.swp81x.nrsuite

import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.credentials.CredentialStatus
import com.swp81x.nrsuite.core.handshake.HandshakeCrackStatus
import com.swp81x.nrsuite.core.log.LogLevel
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PcapHandshakeTarget(
    val ssid: String,
    val bssid: String,
    val captureCount: Int = 1,
)

data class PcapManagerEntry(
    val id: String,
    val displayName: String,
    val storageKey: String,
    val uriString: String,
    val localPath: String?,
    val isExternal: Boolean,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val sha256: String?,
    val readable: Boolean,
    val handshakeCount: Int,
    val ssids: List<String>,
    val bssids: List<String>,
    val handshakeTargets: List<PcapHandshakeTarget> = emptyList(),
    val cracked: Boolean,
    val usedByCount: Int,
    val protectedByCount: Int,
    val duplicateOfId: String?,
    val credentialSessionId: String? = null,
)

data class PcapManagerDeleteFeedback(
    val token: Long,
    val message: String,
    val hasFailure: Boolean,
)

data class PcapManagerUiState(
    val loading: Boolean = false,
    val entries: List<PcapManagerEntry> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val message: String? = null,
    val error: String? = null,
    val deleteFeedback: PcapManagerDeleteFeedback? = null,
)

internal fun MainViewModel.refreshPcapManagerImpl() {
    if (_pcapManagerState.value.loading) return
    _pcapManagerState.update { it.copy(loading = true, error = null, message = null) }
    scope.launch(Dispatchers.IO) {
        try {
            val sources = discoverPcapSources()
            val credentialSessions = _credentialSessions.value
            val crackerSessions = _crackerSessions.value
            val remoteSessions = _remoteEvilTwinSessions.value
            val autoCaptures = autoHandshake.captures.value

            val protectedRefs = buildSet {
                credentialSessions.mapNotNull { it.pcapPath }.forEach { add(normalizePcapReference(it)) }
                crackerSessions.mapNotNull { it.sourceUri }.forEach { add(normalizePcapReference(it)) }
                remoteSessions.forEach { session ->
                    session.pcapPath?.let { add(normalizePcapReference(it)) }
                    session.attachedHandshake?.reference?.let { add(normalizePcapReference(it)) }
                }
            }
            val usedRefs = buildSet {
                addAll(protectedRefs)
                autoCaptures.forEach { add(normalizePcapReference(it.storageKey)) }
            }

            val rawEntries = sources.map { source ->
                val analysis = runCatching { source.analyze() }.getOrNull()
                val bssids = analysis?.completeCandidates
                    ?.mapNotNull { it.handshake.bssid?.toPcapMacString() }
                    ?.distinct()
                    .orEmpty()
                val ssids = analysis?.detectedSsids
                    ?.map { it.ssid }
                    ?.filter { it.isNotBlank() }
                    ?.distinct()
                    .orEmpty()
                val handshakeTargets = groupPcapHandshakeTargets(
                    analysis?.completeCandidates
                        ?.mapNotNull { candidate ->
                            val bssid = candidate.handshake.bssid
                                ?.toPcapMacString()
                                ?: return@mapNotNull null
                            val ssid = candidate.ssid
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }
                                ?: analysis.detectedSsids
                                    .firstOrNull { detected ->
                                        detected.bssid.equals(bssid, ignoreCase = true)
                                    }
                                    ?.ssid
                                    ?.trim()
                                    .orEmpty()
                            ssid to bssid
                        }
                        .orEmpty(),
                )
                val key = normalizePcapReference(source.storagePath)
                val isExternal = source.pcapUri != null
                val shareUri = if (isExternal) {
                    source.pcapUri
                } else {
                    runCatching {
                        FileProvider.getUriForFile(
                            app,
                            "${app.packageName}.fileprovider",
                            File(source.storagePath),
                        ).toString()
                    }.getOrNull()
                }.orEmpty()
                val usedBy = usedRefs.count { it == key }
                val protectedBy = protectedRefs.count { it == key }
                val matchedHandshakeCracked = autoCaptures.any { capture ->
                    capture.status == HandshakeCrackStatus.CRACKED &&
                        normalizePcapReference(capture.storageKey) == key
                }
                val matchedCredentialSession = credentialSessions.firstOrNull { session ->
                    session.credentials.any { it.status == CredentialStatus.CORRECT } &&
                        referencesTarget(session.bssid, bssids)
                }
                PcapManagerEntry(
                    id = source.storagePath,
                    displayName = source.displayName,
                    storageKey = source.storagePath,
                    uriString = shareUri,
                    localPath = if (isExternal) null else source.storagePath,
                    isExternal = isExternal,
                    sizeBytes = source.sizeBytes,
                    modifiedAt = source.lastModified,
                    sha256 = sha256OfPcapSource(source),
                    readable = analysis != null,
                    handshakeCount = analysis?.completeCandidates?.size ?: 0,
                    ssids = ssids,
                    bssids = bssids,
                    handshakeTargets = handshakeTargets,
                    cracked = matchedHandshakeCracked || matchedCredentialSession != null,
                    usedByCount = usedBy,
                    protectedByCount = protectedBy,
                    duplicateOfId = null,
                    credentialSessionId = matchedCredentialSession?.id,
                )
            }

            val duplicateOfByHash = linkedMapOf<String, String>()
            val withDuplicates = rawEntries
                .sortedWith(compareByDescending<PcapManagerEntry> { it.modifiedAt }
                    .thenBy { it.displayName.lowercase() })
                .map { entry ->
                    val hash = entry.sha256
                    if (hash.isNullOrBlank()) {
                        entry
                    } else {
                        val first = duplicateOfByHash[hash]
                        if (first == null) {
                            duplicateOfByHash[hash] = entry.id
                            entry
                        } else {
                            entry.copy(duplicateOfId = first)
                        }
                    }
                }
                .sortedWith(compareByDescending<PcapManagerEntry> { it.modifiedAt }
                    .thenBy { it.displayName.lowercase() })

            _pcapManagerState.update {
                it.copy(
                    loading = false,
                    entries = withDuplicates,
                    selectedIds = it.selectedIds.intersect(withDuplicates.map { entry -> entry.id }.toSet()),
                    message = if (withDuplicates.isEmpty()) {
                        "No PCAP files found in app storage or the selected NRSuite root."
                    } else {
                        "${withDuplicates.size} PCAP file(s) found."
                    },
                    error = null,
                )
            }
        } catch (error: Throwable) {
            _pcapManagerState.update {
                it.copy(
                    loading = false,
                    error = "PCAP scan failed: ${error.message ?: error.javaClass.simpleName}",
                )
            }
        }
    }
}

internal fun MainViewModel.togglePcapManagerSelectionImpl(id: String, selected: Boolean) {
    val entry = _pcapManagerState.value.entries.firstOrNull { it.id == id } ?: return
    if (entry.protectedByCount > 0) return
    _pcapManagerState.update { state ->
        state.copy(
            selectedIds = if (selected) {
                state.selectedIds + id
            } else {
                state.selectedIds - id
            },
        )
    }
}

internal fun MainViewModel.clearPcapManagerSelectionImpl() {
    _pcapManagerState.update { it.copy(selectedIds = emptySet()) }
}

internal fun MainViewModel.deletePcapManagerEntriesImpl(ids: Set<String>) {
    if (ids.isEmpty()) return
    scope.launch(Dispatchers.IO) {
        val entries = _pcapManagerState.value.entries.filter { it.id in ids }
        var deleted = 0
        var blocked = 0
        val failures = mutableListOf<String>()
        entries.forEach { entry ->
            if (entry.protectedByCount > 0) {
                blocked++
                return@forEach
            }
            val success = if (entry.isExternal) {
                runCatching {
                    DocumentFile.fromSingleUri(app, Uri.parse(entry.uriString))?.delete() == true
                }.getOrDefault(false)
            } else {
                runCatching { File(entry.storageKey).delete() }.getOrDefault(false)
            }
            if (success) deleted++ else failures += entry.displayName
        }
        val summary = formatPcapManagerDeleteMessage(
            deleted = deleted,
            blocked = blocked,
            failed = failures.size,
        )
        val logMessage = buildString {
            append(summary)
            if (failures.isNotEmpty()) append(". Failed: ${failures.joinToString(", ")}")
        }
        appendLog(logMessage, if (failures.isEmpty()) LogLevel.SUCCESS else LogLevel.ERROR)
        _pcapManagerState.update {
            it.copy(
                selectedIds = emptySet(),
                message = logMessage,
                deleteFeedback = PcapManagerDeleteFeedback(
                    token = System.nanoTime(),
                    message = summary,
                    hasFailure = failures.isNotEmpty(),
                ),
            )
        }
        refreshPcapManagerImpl()
    }
}

internal fun MainViewModel.clearPcapManagerDeleteFeedbackImpl() {
    _pcapManagerState.update { it.copy(deleteFeedback = null) }
}

internal fun MainViewModel.openPcapManagerEntryInCrackerImpl(id: String): Boolean {
    val entry = _pcapManagerState.value.entries.firstOrNull { it.id == id } ?: return false
    if (entry.uriString.isBlank()) return false
    setCrackerCustomPcap(Uri.parse(entry.uriString), entry.displayName)
    return true
}

private fun MainViewModel.sha256OfPcapSource(source: com.swp81x.nrsuite.PcapScanSource): String? =
    runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = source.openInputStream() ?: throw IOException("Could not open PCAP")
        input.use { stream ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

private fun normalizePcapReference(value: String): String {
    if (value.startsWith("file:", ignoreCase = true)) {
        return runCatching { Uri.parse(value).path }.getOrNull()?.let(::normalizePcapReference) ?: value
    }
    return value.trim()
}

private fun referencesTarget(bssid: String, bssids: List<String>): Boolean {
    val normalized = bssid.uppercase().replace(":", "").replace("-", "").trim()
    return normalized.isNotBlank() && bssids.any {
        it.uppercase().replace(":", "").replace("-", "").trim() == normalized
    }
}

private fun ByteArray.toPcapMacString(): String =
    joinToString(":") { value -> "%02X".format(value.toInt() and 0xFF) }
