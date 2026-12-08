package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.handshake.HandshakeCrackStatus
import com.swp81x.nrsuite.core.handshake.PwnModeStore
import com.swp81x.nrsuite.core.pcap.PcapReader
import com.swp81x.nrsuite.core.wpa.WpaPcapAnalysis
import com.swp81x.nrsuite.core.wpa.analyzeWpaPcap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun MainViewModel.scanCrackerHandshakesImpl() {
    if (_crackerRunning.value || _crackerHandshakeScanRunning.value) return
    _crackerHandshakeScanRunning.value = true
    _crackerHandshakeScanMessage.value = null

    scope.launch(Dispatchers.IO) {
        try {
            val store = PwnModeStore(File(app.filesDir, "AutoHandshake"))
            val scannedAt = timestampNow()
            val existing = store.loadCaptures()
            val existingByKey = existing.associateBy { captureKey(it.bssid) }
            val discovered = linkedMapOf<String, CapturedHandshakeEntry>()
            val files = discoverLocalPcapFiles()
            var analyzed = 0
            var failed = 0
            var missingSsid = 0

            files.forEach { file ->
                val analysis = runCatching {
                    analyzeWpaPcap(PcapReader(file))
                }.getOrNull()
                if (analysis == null) {
                    failed++
                    return@forEach
                }
                analyzed++
                val fileEntries = analysis.toCaptureEntries(file, existingByKey, scannedAt)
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

            _crackerHandshakeScanMessage.value = when {
                files.isEmpty() -> "No PCAP files found in the app capture folders."
                analyzed == 0 -> "No readable PCAP files found ($failed failed)."
                discovered.isEmpty() && missingSsid > 0 ->
                    "Scanned $analyzed PCAP(s); handshakes were found but had no SSID."
                discovered.isEmpty() -> "Scanned $analyzed PCAP(s); no complete handshakes found."
                else -> "Scanned $analyzed PCAP(s) · ${discovered.size} handshake(s) · " +
                    "$added new" + if (failed > 0) " · $failed failed" else ""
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

private fun WpaPcapAnalysis.toCaptureEntries(
    file: File,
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
            pcapPath = file.absolutePath,
            capturedAt = capturedAt,
            status = HandshakeCrackStatus.UNCLEARED,
        )
    }
    return CaptureScanResult(entries = entries, missingSsid = missingSsid)
}

private fun MainViewModel.discoverLocalPcapFiles(): List<File> {
    val roots = listOf(
        File(app.filesDir, "Pcap"),
        File(app.filesDir, "AutoHandshake/captures"),
    )
    val seen = mutableSetOf<String>()
    return roots
        .asSequence()
        .filter { it.exists() }
        .flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension.equals("pcap", ignoreCase = true) }
        }
        .filter { file -> seen.add(file.absolutePath) }
        .sortedByDescending { it.lastModified() }
        .toList()
}

private fun captureKey(bssid: String): String =
    bssid.uppercase().replace(":", "").replace("-", "").trim()

private fun ByteArray.toMacString(): String =
    joinToString(":") { value -> "%02X".format(value.toInt() and 0xFF) }
