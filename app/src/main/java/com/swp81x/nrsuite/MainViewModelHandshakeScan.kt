package com.swp81x.nrsuite

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.handshake.HandshakeCrackStatus
import com.swp81x.nrsuite.core.handshake.PwnModeStore
import com.swp81x.nrsuite.core.pcap.PcapReader
import com.swp81x.nrsuite.core.wpa.WpaPcapAnalysis
import com.swp81x.nrsuite.core.wpa.analyzeWpaPcap
import java.io.File
import java.io.InputStream
import java.util.ArrayDeque
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal const val CRACKER_HANDSHAKE_AUTO_SCAN_INTERVAL_MS = 60_000L

internal fun shouldAutoScanCrackerHandshakes(
    nowMs: Long,
    lastScanAtMs: Long,
    crackerRunning: Boolean,
    scanRunning: Boolean,
    intervalMs: Long = CRACKER_HANDSHAKE_AUTO_SCAN_INTERVAL_MS,
): Boolean {
    if (crackerRunning || scanRunning) return false
    if (lastScanAtMs <= 0L) return true
    return nowMs - lastScanAtMs >= intervalMs
}

internal fun MainViewModel.scanCrackerHandshakesIfStaleImpl() {
    if (!shouldAutoScanCrackerHandshakes(
            nowMs = System.currentTimeMillis(),
            lastScanAtMs = lastCrackerHandshakeScanAtMs,
            crackerRunning = _crackerRunning.value,
            scanRunning = _crackerHandshakeScanRunning.value,
        )
    ) {
        return
    }
    scanCrackerHandshakesImpl()
}

internal fun MainViewModel.scanCrackerHandshakesImpl() {
    if (_crackerRunning.value || _crackerHandshakeScanRunning.value) return
    lastCrackerHandshakeScanAtMs = System.currentTimeMillis()
    _crackerHandshakeScanRunning.value = true
    _crackerHandshakeScanMessage.value = null

    scope.launch(Dispatchers.IO) {
        try {
            val store = PwnModeStore(File(app.filesDir, "AutoHandshake"))
            val scannedAt = timestampNow()
            val existing = store.loadCaptures()
            val existingByKey = existing.associateBy { captureKey(it.bssid) }
            val discovered = linkedMapOf<String, CapturedHandshakeEntry>()
            val sources = discoverPcapSources()
            var analyzed = 0
            var failed = 0
            var missingSsid = 0

            sources.forEach { source ->
                val analysis = runCatching { source.analyze() }.getOrNull()
                if (analysis == null) {
                    failed++
                    return@forEach
                }
                analyzed++
                val fileEntries = analysis.toCaptureEntries(source, existingByKey, scannedAt)
                missingSsid += fileEntries.missingSsid
                fileEntries.entries.forEach { entry ->
                    discovered.putIfAbsent(captureKey(entry.bssid), entry)
                }
            }

            val merged = existing.associateBy { captureKey(it.bssid) }.toMutableMap()
            var added = 0
            discovered.forEach { (key, entry) ->
                val previous = merged[key]
                if (previous == null) added++
                merged[key] = entry.copy(
                    status = previous?.status ?: HandshakeCrackStatus.UNCLEARED,
                    password = previous?.password,
                    crackSource = previous?.crackSource,
                )
            }
            val mergedList = merged.values.sortedByDescending { it.capturedAt }
            store.saveCaptures(mergedList)
            autoHandshake.captures.value = mergedList

            val rootHint = if (_exportDirectory.value == null) {
                " Select the NRSuite root in Settings to include exported PCAP folders."
            } else {
                ""
            }
            _crackerHandshakeScanMessage.value = when {
                sources.isEmpty() -> "No PCAP files found in app storage or the selected root.$rootHint"
                analyzed == 0 -> "No readable PCAP files found ($failed failed).$rootHint"
                discovered.isEmpty() && missingSsid > 0 ->
                    "Scanned $analyzed PCAP(s); handshakes were found but had no SSID.$rootHint"
                discovered.isEmpty() -> "Scanned $analyzed PCAP(s); no complete handshakes found.$rootHint"
                else -> buildString {
                    append("Scanned $analyzed PCAP(s) · ${discovered.size} handshake(s) · ")
                    append("$added new")
                    if (failed > 0) append(" · $failed failed")
                    append(rootHint)
                }
            }
        } catch (error: Throwable) {
            _crackerHandshakeScanMessage.value =
                "Handshake scan failed: ${error.message ?: error.javaClass.simpleName}"
        } finally {
            _crackerHandshakeScanRunning.value = false
        }
    }
}

private data class CaptureScanResult(
    val entries: List<CapturedHandshakeEntry>,
    val missingSsid: Int,
)

internal data class PcapScanSource(
    val displayName: String,
    val storagePath: String,
    val pcapUri: String?,
    val lastModified: Long,
    val sizeBytes: Long,
    val openInputStream: () -> InputStream?,
    val analyze: () -> WpaPcapAnalysis,
)

private fun WpaPcapAnalysis.toCaptureEntries(
    source: PcapScanSource,
    existingByKey: Map<String, CapturedHandshakeEntry>,
    capturedAt: String,
): CaptureScanResult {
    val entries = mutableListOf<CapturedHandshakeEntry>()
    var missingSsid = 0
    completeCandidates.forEach { candidate ->
        val handshake = candidate.handshake
        val bssid = handshake.bssid?.toMacString() ?: return@forEach
        val key = captureKey(bssid)
        val existing = existingByKey[key]
        val ssid = candidate.ssid?.trim()?.takeIf { it.isNotEmpty() }
            ?: existing?.ssid?.trim()?.takeIf { it.isNotEmpty() }
        if (ssid.isNullOrBlank()) {
            missingSsid++
            return@forEach
        }
        val channel = bssidChannels[bssid.uppercase()]
            ?: existing?.channel?.takeIf { it > 0 }
            ?: 0
        entries += CapturedHandshakeEntry(
            bssid = bssid,
            ssid = ssid,
            channel = channel,
            pcapPath = source.storagePath,
            pcapUri = source.pcapUri,
            pcapDisplayName = source.displayName,
            capturedAt = capturedAt,
            status = HandshakeCrackStatus.UNCLEARED,
        )
    }
    return CaptureScanResult(entries = entries, missingSsid = missingSsid)
}

internal fun MainViewModel.discoverPcapSources(): List<PcapScanSource> {
    val sources = mutableListOf<PcapScanSource>()
    val seen = mutableSetOf<String>()

    discoverLocalPcapFiles().forEach { file ->
        if (seen.add(file.absolutePath)) {
            sources += PcapScanSource(
                displayName = file.name,
                storagePath = file.absolutePath,
                pcapUri = null,
                lastModified = file.lastModified(),
                sizeBytes = file.length(),
                openInputStream = { runCatching { file.inputStream() }.getOrNull() },
                analyze = { analyzeWpaPcap(PcapReader(file)) },
            )
        }
    }

    runCatching { discoverSelectedRootPcapFiles() }.getOrDefault(emptyList()).forEach { document ->
        val key = document.uri.toString()
        if (!seen.add(key)) return@forEach
        sources += PcapScanSource(
            displayName = document.name
                ?: document.uri.lastPathSegment?.substringAfterLast('/')
                ?: "capture.pcap",
            storagePath = key,
            pcapUri = key,
            lastModified = document.lastModified(),
            sizeBytes = document.length(),
            openInputStream = {
                runCatching { app.contentResolver.openInputStream(document.uri) }.getOrNull()
            },
            analyze = {
                val input = app.contentResolver.openInputStream(document.uri)
                    ?: error("Could not open ${document.name ?: "selected capture"}")
                input.use { analyzeWpaPcap(PcapReader(it)) }
            },
        )
    }

    return sources.sortedByDescending { it.lastModified }
}

private fun MainViewModel.discoverLocalPcapFiles(): List<File> {
    val roots = listOf(
        File(app.filesDir, "Pcap"),
        File(app.filesDir, "AutoHandshake/captures"),
    )
    return roots
        .asSequence()
        .filter { it.exists() }
        .flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension.equals("pcap", ignoreCase = true) }
        }
        .distinctBy { it.absolutePath }
        .toList()
}

private fun MainViewModel.discoverSelectedRootPcapFiles(): List<DocumentFile> {
    val rootUri: Uri = _exportDirectory.value ?: return emptyList()
    val root = runCatching { DocumentFile.fromTreeUri(app, rootUri) }.getOrNull()
        ?: return emptyList()
    val result = mutableListOf<DocumentFile>()
    val rootIsCaptureDir = root.name?.lowercase() in PCAP_DIRECTORY_NAMES
    val queue = ArrayDeque<Triple<DocumentFile, Int, Boolean>>()
    queue.add(Triple(root, 0, rootIsCaptureDir))
    while (queue.isNotEmpty()) {
        val (directory, depth, insideCaptureTree) = queue.removeFirst()
        if (depth > MAX_SAF_DEPTH) continue
        directory.listFiles().forEach { child ->
            when {
                child.isFile && insideCaptureTree &&
                    child.name?.endsWith(".pcap", ignoreCase = true) == true -> {
                    result += child
                }

                child.isDirectory -> {
                    val childIsCaptureDir =
                        child.name?.lowercase() in PCAP_DIRECTORY_NAMES
                    if (insideCaptureTree || childIsCaptureDir) {
                        queue.add(Triple(child, depth + 1, true))
                    }
                }
            }
        }
    }
    return result
}

private fun captureKey(bssid: String): String =
    bssid.uppercase().replace(":", "").replace("-", "").trim()

private fun ByteArray.toMacString(): String =
    joinToString(":") { value -> "%02X".format(value.toInt() and 0xFF) }

private val PCAP_DIRECTORY_NAMES = setOf(
    "pcap",
    "captures",
    "handshake",
    "handshakes",
    "nrugochi",
)

private const val MAX_SAF_DEPTH = 10
