package com.swp81x.nrsuite

import com.swp81x.nrsuite.core.ducky.DuckyCatalog
import com.swp81x.nrsuite.core.ducky.DuckyCatalogInstall
import com.swp81x.nrsuite.core.ducky.DuckyCatalogPayload
import com.swp81x.nrsuite.core.ducky.DUCKY_CATALOG_METADATA_URL
import com.swp81x.nrsuite.core.ducky.parseDuckyCatalog
import com.swp81x.nrsuite.core.ducky.payloadDownloadUrl
import com.swp81x.nrsuite.core.ducky.uniqueDuckyPayloadName
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.update.ChecksumUtils
import java.io.File
import java.io.IOException
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DuckyCatalogUiState(
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val catalog: DuckyCatalog? = null,
    val sourceLabel: String? = null,
    val lastUpdatedAt: Long? = null,
    val installedByPayloadId: Map<String, DuckyCatalogInstall> = emptyMap(),
    val downloadingPayloadId: String? = null,
    val downloadProgress: Float? = null,
    val message: String? = null,
    val error: String? = null,
)

internal fun MainViewModel.loadDuckyCatalogImpl() {
    if (_duckyCatalogState.value.loading) return
    _duckyCatalogState.update { it.copy(loading = true, error = null) }
    scope.launch(Dispatchers.IO) {
        try {
            val cached = readCachedDuckyCatalog()
            val (catalog, sourceLabel, updatedAt) = cached ?: run {
                val bundled = app.assets
                    .open("ducky-catalog/metadata.json")
                    .use { it.readBytes() }
                    .toString(Charsets.UTF_8)
                Triple(
                    parseDuckyCatalog(bundled),
                    "Bundled catalog",
                    null,
                )
            }
            val installed = reconcileDuckyCatalogInstalls()
            _duckyCatalogState.update {
                it.copy(
                    loading = false,
                    catalog = catalog,
                    sourceLabel = sourceLabel,
                    lastUpdatedAt = updatedAt,
                    installedByPayloadId = installed,
                    error = null,
                )
            }
        } catch (error: Throwable) {
            _duckyCatalogState.update {
                it.copy(
                    loading = false,
                    error = "Could not load DuckyScript catalog: " +
                        (error.message ?: error.javaClass.simpleName),
                )
            }
        }
    }
}

internal fun MainViewModel.refreshDuckyCatalogImpl() {
    if (_duckyCatalogState.value.refreshing) return
    _duckyCatalogState.update {
        it.copy(refreshing = true, error = null, message = null)
    }
    duckyCatalogJob?.cancel()
    duckyCatalogJob = scope.launch(Dispatchers.IO) {
        try {
            val catalog = duckyCatalogClient.fetchCatalog(DUCKY_CATALOG_METADATA_URL)
            writeCachedDuckyCatalog(catalog)
            val installed = reconcileDuckyCatalogInstalls()
            val updatedAt = System.currentTimeMillis()
            _duckyCatalogState.update {
                it.copy(
                    refreshing = false,
                    catalog = catalog,
                    sourceLabel = "Remote catalog",
                    lastUpdatedAt = updatedAt,
                    installedByPayloadId = installed,
                    message = "Catalog updated to version ${catalog.catalogVersion}.",
                    error = null,
                )
            }
            appendLog(
                "DuckyScript catalog updated: ${catalog.catalogVersion} " +
                    "(${catalog.payloads.size} payloads).",
            )
        } catch (error: Throwable) {
            val message = error.message ?: error.javaClass.simpleName
            _duckyCatalogState.update {
                it.copy(
                    refreshing = false,
                    error = "Catalog refresh failed: $message",
                )
            }
            appendLog("DuckyScript catalog refresh failed: $message", LogLevel.ERROR)
        } finally {
            duckyCatalogJob = null
        }
    }
}

internal fun MainViewModel.downloadDuckyCatalogPayloadImpl(payloadId: String) {
    val catalog = _duckyCatalogState.value.catalog ?: return
    val payload = catalog.payloads.firstOrNull { it.id == payloadId } ?: return
    if (_duckyCatalogState.value.downloadingPayloadId != null) return
    _duckyCatalogState.update {
        it.copy(
            downloadingPayloadId = payload.id,
            downloadProgress = 0f,
            error = null,
            message = null,
        )
    }
    scope.launch(Dispatchers.IO) {
        try {
            val bytes = duckyCatalogClient.downloadPayload(
                url = catalog.payloadDownloadUrl(payload),
                expectedSizeBytes = payload.sizeBytes,
                onProgress = { downloaded, total ->
                    val fraction = if (total > 0L) {
                        (downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                    } else {
                        null
                    }
                    _duckyCatalogState.update { it.copy(downloadProgress = fraction) }
                },
            )
            val actualSha = ChecksumUtils.sha256(bytes)
            if (!actualSha.equals(payload.sha256, ignoreCase = true)) {
                throw IOException("SHA-256 verification failed for ${payload.name}.")
            }
            val script = decodeDuckyCatalogScript(bytes)
            val existingScripts = duckyScriptStore.list()
            val existing = existingScripts.firstOrNull { it.sha256 == payload.sha256 }
            val localName = existing?.name ?: uniqueDuckyPayloadName(
                baseName = payload.name,
                existingNames = existingScripts.mapTo(mutableSetOf()) { it.name },
            )
            if (existing == null) {
                duckyScriptStore.save(localName, script)
            }
            val install = DuckyCatalogInstall(
                payloadId = payload.id,
                localName = localName,
                sha256 = payload.sha256,
                catalogVersion = catalog.catalogVersion,
                downloadedAt = System.currentTimeMillis(),
                sourceUrl = catalog.payloadDownloadUrl(payload),
            )
            val installed = reconcileDuckyCatalogInstalls().toMutableMap().apply {
                put(payload.id, install)
            }
            duckyCatalogInstallStore.save(installed)
            refreshDuckyScriptsFromStore()
            _duckyCatalogState.update {
                it.copy(
                    downloadingPayloadId = null,
                    downloadProgress = null,
                    installedByPayloadId = installed,
                    message = if (existing != null) {
                        "${payload.name} is already downloaded as $localName."
                    } else {
                        "Downloaded ${payload.name} as $localName."
                    },
                    error = null,
                )
            }
            appendLog(
                "DuckyScript payload downloaded: ${payload.name} -> $localName.",
                LogLevel.SUCCESS,
            )
        } catch (error: Throwable) {
            val message = error.message ?: error.javaClass.simpleName
            _duckyCatalogState.update {
                it.copy(
                    downloadingPayloadId = null,
                    downloadProgress = null,
                    error = "Payload download failed: $message",
                )
            }
            appendLog("DuckyScript payload download failed: $message", LogLevel.ERROR)
        }
    }
}

private suspend fun MainViewModel.readCachedDuckyCatalog(): Triple<DuckyCatalog, String, Long>? =
    withContext(Dispatchers.IO) {
        val file = duckyCatalogCacheFile
        if (!file.isFile) return@withContext null
        runCatching {
            val catalog = parseDuckyCatalog(file.readText(Charsets.UTF_8))
            Triple(catalog, "Cached remote catalog", file.lastModified())
        }.getOrNull()
    }

private suspend fun MainViewModel.writeCachedDuckyCatalog(catalog: DuckyCatalog) =
    withContext(Dispatchers.IO) {
        duckyCatalogCacheFile.parentFile?.mkdirs()
        val temp = File(duckyCatalogCacheFile.parentFile, "${duckyCatalogCacheFile.name}.tmp")
        temp.writeText(catalogJsonText(catalog))
        if (duckyCatalogCacheFile.exists() && !duckyCatalogCacheFile.delete()) {
            throw IOException("Could not replace the cached catalog.")
        }
        if (!temp.renameTo(duckyCatalogCacheFile)) {
            duckyCatalogCacheFile.writeText(catalogJsonText(catalog))
            temp.delete()
        }
    }

private fun catalogJsonText(catalog: DuckyCatalog): String {
    // The catalog was already parsed/validated. Preserve the remote source file
    // itself instead of re-encoding every field when the cache is written.
    return org.json.JSONObject().apply {
        put("schemaVersion", catalog.schemaVersion)
        put("catalogId", catalog.catalogId)
        put("catalogVersion", catalog.catalogVersion)
        put("generatedAt", catalog.generatedAt)
        put("repository", catalog.repository)
        put("ref", catalog.ref)
        put("license", catalog.license)
        put("attribution", catalog.attribution)
        put("platforms", org.json.JSONArray().apply {
            catalog.platforms.forEach { platform ->
                put(org.json.JSONObject().apply {
                    put("id", platform.id)
                    put("name", platform.name)
                    put("order", platform.order)
                })
            }
        })
        put("categories", org.json.JSONArray().apply {
            catalog.categories.forEach { category ->
                put(org.json.JSONObject().apply {
                    put("id", category.id)
                    put("platformId", category.platformId)
                    put("name", category.name)
                    put("description", category.description)
                    put("order", category.order)
                })
            }
        })
        put("payloads", org.json.JSONArray().apply {
            catalog.payloads.forEach { payload ->
                put(org.json.JSONObject().apply {
                    put("id", payload.id)
                    put("name", payload.name)
                    put("description", payload.description)
                    put("categoryId", payload.categoryId)
                    put("path", payload.path)
                    put("sha256", payload.sha256)
                    put("sizeBytes", payload.sizeBytes)
                    put("tags", org.json.JSONArray(payload.tags))
                    put("risk", payload.risk)
                    put("requiresAdmin", payload.requiresAdmin)
                    put("author", payload.author)
                    put("license", payload.license)
                })
            }
        })
    }.toString()
}

private suspend fun MainViewModel.reconcileDuckyCatalogInstalls(): Map<String, DuckyCatalogInstall> =
    withContext(Dispatchers.IO) {
        val installed = duckyCatalogInstallStore.load()
        val scriptsByName = duckyScriptStore.list().associateBy { it.name }
        val valid = installed.filterValues { record ->
            scriptsByName[record.localName]?.sha256?.equals(record.sha256, ignoreCase = true) == true
        }
        if (valid.size != installed.size) {
            duckyCatalogInstallStore.save(valid)
        }
        valid
    }

private fun decodeDuckyCatalogScript(bytes: ByteArray): String {
    val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    val text = runCatching { decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString() }
        .getOrElse { throw IOException("Downloaded payload is not valid UTF-8 text.") }
    if (text.contains('\u0000')) throw IOException("Downloaded payload contains binary data.")
    return text
}
