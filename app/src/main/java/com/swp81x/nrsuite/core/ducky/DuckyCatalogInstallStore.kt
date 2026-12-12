package com.swp81x.nrsuite.core.ducky

import java.io.File
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class DuckyCatalogInstall(
    val payloadId: String,
    val localName: String,
    val sha256: String,
    val catalogVersion: String,
    val downloadedAt: Long,
    val sourceUrl: String,
)

class DuckyCatalogInstallStore(private val file: File) {
    fun load(): Map<String, DuckyCatalogInstall> {
        if (!file.isFile) return emptyMap()
        return runCatching {
            val array = JSONArray(file.readText())
            buildMap {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val payloadId = item.optString("payloadId", "").trim()
                    if (payloadId.isBlank()) continue
                    put(
                        payloadId,
                        DuckyCatalogInstall(
                            payloadId = payloadId,
                            localName = item.optString("localName", ""),
                            sha256 = item.optString("sha256", "").lowercase(Locale.US),
                            catalogVersion = item.optString("catalogVersion", ""),
                            downloadedAt = item.optLong("downloadedAt", 0L),
                            sourceUrl = item.optString("sourceUrl", ""),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun save(records: Map<String, DuckyCatalogInstall>): Boolean = runCatching {
        file.parentFile?.mkdirs()
        val array = JSONArray()
        records.values.sortedBy { it.payloadId }.forEach { record ->
            array.put(
                JSONObject().apply {
                    put("payloadId", record.payloadId)
                    put("localName", record.localName)
                    put("sha256", record.sha256)
                    put("catalogVersion", record.catalogVersion)
                    put("downloadedAt", record.downloadedAt)
                    put("sourceUrl", record.sourceUrl)
                },
            )
        }
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(array.toString())
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("Could not replace the catalog install index.")
        }
        if (!temp.renameTo(file)) {
            file.writeText(array.toString())
            temp.delete()
        }
        true
    }.getOrDefault(false)
}

fun uniqueDuckyPayloadName(baseName: String, existingNames: Set<String>): String {
    val base = baseName.trim()
        .replace(Regex("[\\p{Cntrl}]"), "")
        .ifBlank { "catalog-payload" }
        .take(120)
    if (base !in existingNames) return base
    var index = 2
    while (true) {
        val suffix = " ($index)"
        val candidate = base.take((120 - suffix.length).coerceAtLeast(1)) + suffix
        if (candidate !in existingNames) return candidate
        index++
    }
}
