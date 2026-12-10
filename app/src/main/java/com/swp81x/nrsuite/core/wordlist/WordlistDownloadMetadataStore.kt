package com.swp81x.nrsuite.core.wordlist

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class WordlistDownloadRecord(
    val sourceId: String,
    val fileName: String,
    val uri: String,
    val sha256: String,
    val sourceVersion: String,
    val downloadedAt: Long,
)

class WordlistDownloadMetadataStore(rootDirectory: File) {
    private val file = File(rootDirectory, "wordlist-downloads.json")

    @Synchronized
    fun load(): Map<String, WordlistDownloadRecord> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            val array = JSONArray(file.readText())
            buildMap {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val sourceId = item.optString("sourceId")
                    if (sourceId.isBlank()) continue
                    put(
                        sourceId,
                        WordlistDownloadRecord(
                            sourceId = sourceId,
                            fileName = item.optString("fileName"),
                            uri = item.optString("uri"),
                            sha256 = item.optString("sha256"),
                            sourceVersion = item.optString("sourceVersion"),
                            downloadedAt = item.optLong("downloadedAt"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun upsert(record: WordlistDownloadRecord) {
        val records = load().toMutableMap()
        records[record.sourceId] = record
        file.parentFile?.mkdirs()
        val array = JSONArray()
        records.values.sortedBy { it.sourceId }.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("sourceId", item.sourceId)
                    put("fileName", item.fileName)
                    put("uri", item.uri)
                    put("sha256", item.sha256)
                    put("sourceVersion", item.sourceVersion)
                    put("downloadedAt", item.downloadedAt)
                },
            )
        }
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(array.toString())
        if (!temp.renameTo(file)) {
            file.writeText(array.toString())
            temp.delete()
        }
    }
}
