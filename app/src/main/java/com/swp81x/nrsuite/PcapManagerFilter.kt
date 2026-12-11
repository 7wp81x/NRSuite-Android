package com.swp81x.nrsuite

import java.util.Locale

internal enum class PcapManagerSourceFilter(val label: String) {
    ALL("All sources"),
    APP_LOCAL("App-local"),
    EXTERNAL("External"),
}

internal enum class PcapManagerStatusFilter(val label: String) {
    ALL("All statuses"),
    CRACKED("Cracked"),
    USED("Used"),
    PROTECTED("Protected"),
    DUPLICATE("Duplicates"),
    UNREADABLE("Unreadable"),
}

internal fun filterPcapManagerEntries(
    entries: List<PcapManagerEntry>,
    query: String,
    sourceFilter: PcapManagerSourceFilter,
    statusFilter: PcapManagerStatusFilter,
): List<PcapManagerEntry> {
    val tokens = query
        .trim()
        .lowercase(Locale.US)
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return entries.filter { entry ->
        entry.matchesPcapManagerSourceFilter(sourceFilter) &&
            entry.matchesPcapManagerStatusFilter(statusFilter) &&
            tokens.all { token -> entry.matchesPcapManagerSearchToken(token) }
    }
}

private fun PcapManagerEntry.matchesPcapManagerSourceFilter(
    filter: PcapManagerSourceFilter,
): Boolean = when (filter) {
    PcapManagerSourceFilter.ALL -> true
    PcapManagerSourceFilter.APP_LOCAL -> !isExternal
    PcapManagerSourceFilter.EXTERNAL -> isExternal
}

private fun PcapManagerEntry.matchesPcapManagerStatusFilter(
    filter: PcapManagerStatusFilter,
): Boolean = when (filter) {
    PcapManagerStatusFilter.ALL -> true
    PcapManagerStatusFilter.CRACKED -> cracked
    PcapManagerStatusFilter.USED -> usedByCount > 0
    PcapManagerStatusFilter.PROTECTED -> protectedByCount > 0
    PcapManagerStatusFilter.DUPLICATE -> duplicateOfId != null
    PcapManagerStatusFilter.UNREADABLE -> !readable
}

private fun PcapManagerEntry.matchesPcapManagerSearchToken(token: String): Boolean {
    val fields = buildList {
        add(displayName)
        addAll(ssids)
        bssids.forEach { bssid ->
            add(bssid)
            add(bssid.replace(":", "").replace("-", ""))
        }
        sha256?.let { add(it) }
        add(if (isExternal) "external saf selected-root" else "app-local local app")
        if (cracked) add("cracked")
        if (usedByCount > 0) add("used")
        if (protectedByCount > 0) add("protected")
        if (duplicateOfId != null) add("duplicate")
        add(if (readable) "readable handshake handshakes" else "unreadable")
        add("${handshakeCount} handshakes")
    }
    return fields.any { field -> field.lowercase(Locale.US).contains(token) }
}

internal fun formatPcapManagerDeleteMessage(
    deleted: Int,
    blocked: Int,
    failed: Int,
): String {
    val parts = mutableListOf<String>()
    if (deleted > 0) {
        parts += if (deleted == 1) "1 PCAP deleted" else "$deleted PCAPs deleted"
    }
    if (blocked > 0) {
        parts += if (blocked == 1) {
            "1 protected file kept"
        } else {
            "$blocked protected files kept"
        }
    }
    if (failed > 0) {
        parts += if (failed == 1) "1 deletion failed" else "$failed deletions failed"
    }
    return if (parts.isEmpty()) "No PCAP files deleted" else parts.joinToString(" · ")
}

internal fun groupPcapHandshakeTargets(
    rawTargets: List<Pair<String?, String?>>,
): List<PcapHandshakeTarget> {
    val grouped = linkedMapOf<Pair<String, String>, Int>()
    rawTargets.forEach { (rawSsid, rawBssid) ->
        val bssid = rawBssid?.trim()?.uppercase(Locale.US).orEmpty()
        if (bssid.isBlank()) return@forEach
        val ssid = rawSsid?.trim().orEmpty()
        val key = ssid to bssid
        grouped[key] = (grouped[key] ?: 0) + 1
    }
    return grouped
        .map { (target, count) ->
            PcapHandshakeTarget(
                ssid = target.first,
                bssid = target.second,
                captureCount = count,
            )
        }
        .sortedWith(
            compareBy<PcapHandshakeTarget> { it.ssid.ifBlank { "\uFFFF" }.lowercase(Locale.US) }
                .thenBy { it.bssid },
        )
}
