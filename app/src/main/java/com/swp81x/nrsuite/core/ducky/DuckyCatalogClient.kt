package com.swp81x.nrsuite.core.ducky

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val DUCKY_CATALOG_METADATA_URL =
    "https://raw.githubusercontent.com/NRSuite/Ducky-payloads/main/metadata.json"

private const val MAX_CATALOG_METADATA_BYTES = 2L * 1024L * 1024L

class DuckyCatalogClient {
    suspend fun fetchCatalog(url: String = DUCKY_CATALOG_METADATA_URL): DuckyCatalog =
        withContext(Dispatchers.IO) {
            val bytes = fetchBytes(
                url = url,
                maxBytes = MAX_CATALOG_METADATA_BYTES,
                accept = "application/json,text/plain,*/*",
                onProgress = { _, _ -> },
            )
            parseDuckyCatalog(bytes.toString(Charsets.UTF_8))
        }

    suspend fun downloadPayload(
        url: String,
        expectedSizeBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): ByteArray = withContext(Dispatchers.IO) {
        val maxBytes = DuckyScriptStore.MAX_DUCKY_SCRIPT_BYTES.toLong()
        if (expectedSizeBytes !in 1L..maxBytes) {
            throw IOException("Payload size is outside the supported limit.")
        }
        val bytes = fetchBytes(
            url = url,
            maxBytes = maxBytes,
            accept = "text/plain,application/octet-stream,*/*",
            onProgress = onProgress,
        )
        if (bytes.size.toLong() != expectedSizeBytes) {
            throw IOException(
                "Payload size mismatch (expected $expectedSizeBytes bytes, got ${bytes.size}).",
            )
        }
        bytes
    }

    private fun fetchBytes(
        url: String,
        maxBytes: Long,
        accept: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): ByteArray {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) {
            throw IOException("Only HTTPS catalog downloads are supported.")
        }
        var connection: HttpURLConnection? = null
        try {
            connection = (parsed.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "NRSuite-Android")
                setRequestProperty("Accept", accept)
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IOException("Catalog download failed with HTTP $status.")
            }
            val declaredLength = connection.contentLengthLong
            if (declaredLength > maxBytes) {
                throw IOException("Catalog download exceeds the supported size limit.")
            }
            val output = ByteArrayOutputStream(
                declaredLength.coerceIn(64L, maxBytes).toInt(),
            )
            connection.inputStream.use { input ->
                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    downloaded += read
                    if (downloaded > maxBytes) {
                        throw IOException("Catalog download exceeds the supported size limit.")
                    }
                    output.write(buffer, 0, read)
                    onProgress(downloaded, declaredLength.takeIf { it > 0L } ?: 0L)
                }
            }
            return output.toByteArray()
        } finally {
            connection?.disconnect()
        }
    }
}
