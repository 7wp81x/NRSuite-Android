package com.swp81x.nrsuite.core.hardware

data class NativeWifiRow(val bssid: String, val ssid: String, val frequency: Int,
    val rssi: Int, val ageSeconds: Double, val security: String) {
    val channel: Int get() = when {
        frequency == 2484 -> 14
        frequency in 2412..2472 -> (frequency - 2407) / 5
        frequency in 5000..5895 -> (frequency - 5000) / 5
        frequency in 5955..7115 -> (frequency - 5950) / 5
        else -> 0
    }
}

/** Handles multi-chain RSSI and blank SSIDs in Android cmd wifi's table. */
object NativeWifiRows {
    private val row = Regex("""^\s*([0-9a-fA-F:]{17})\s+(\d+)\s+(-?\d+)(?:\([^)]*\))?\s+([\d.]+)\s+(.*)$""")
    fun parse(table: String): List<NativeWifiRow> = table.lineSequence().mapNotNull { line ->
        val match = row.matchEntire(line) ?: return@mapNotNull null
        val rest = match.groupValues[5]
        val delimiter = Regex("""\s{2,}(?=\[)""").find(rest)
            ?: Regex("""\s+(?=\[(?:WPA|RSN|ESS|IBSS|WPS|OWE|SAE|MFPC|MFPR|HS20))""").find(rest)
        val flags = if (rest.startsWith('[')) 0 else delimiter?.range?.last?.plus(1) ?: -1
        NativeWifiRow(match.groupValues[1], if (flags >= 0) rest.substring(0, flags).trim() else rest.trim(),
            match.groupValues[2].toIntOrNull() ?: return@mapNotNull null,
            match.groupValues[3].toIntOrNull() ?: return@mapNotNull null,
            match.groupValues[4].toDoubleOrNull() ?: return@mapNotNull null,
            if (flags >= 0) rest.substring(flags).trim() else "UNKNOWN")
    }.distinctBy { it.bssid.lowercase() }.toList()
}

object NativeWifiInterfaces {
    fun managedInterface(output: String): String? = managedInterfaces(output).firstOrNull()
    fun managedInterfaces(output: String): List<String> {
        val entries = Regex("""(?m)^\s*Interface ([A-Za-z0-9_]{1,15})\s*$""").findAll(output).toList()
        return entries.indices.mapNotNull { index ->
            val block = output.substring(entries[index].range.first,
                entries.getOrNull(index + 1)?.range?.first ?: output.length)
            if (Regex("""(?m)^\s*type managed\s*$""").containsMatchIn(block)) entries[index].groupValues[1] else null
        }
    }
}
