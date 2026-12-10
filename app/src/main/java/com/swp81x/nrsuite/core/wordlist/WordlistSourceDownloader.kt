package com.swp81x.nrsuite.core.wordlist

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class WordlistDownloadProgress(
    val bytesDownloaded: Long,
    val expectedBytes: Long,
)

internal class WordlistSourceDownloader(
    private val cacheDirectory: File,
) {
    suspend fun download(
        source: WordlistDownloadSource,
        onProgress: (WordlistDownloadProgress) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        require(isSecureHttpsUrl(source.downloadUrl)) {
            "Wordlist source must use HTTPS."
        }
        cacheDirectory.mkdirs()
        val temp = File(
            cacheDirectory,
            "wordlist-download-${source.id}-${System.currentTimeMillis()}.part",
        )
        var connection: HttpURLConnection? = null
        try {
            var currentUrl = URL(source.downloadUrl)
            var redirects = 0
            var response: HttpURLConnection
            while (true) {
                currentCoroutineContext().ensureActive()
                require(isSecureHttpsUrl(currentUrl.toString())) {
                    "Wordlist redirects must remain on HTTPS."
                }
                response = (currentUrl.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    useCaches = false
                    setRequestProperty("User-Agent", "NRSuite-Android/1.0.1")
                    setRequestProperty("Accept", "text/plain, application/octet-stream")
                }
                connection = response
                val status = response.responseCode
                if (status in 300..399) {
                    val location = response.getHeaderField("Location")
                        ?: throw IOException("Wordlist redirect omitted Location.")
                    response.disconnect()
                    connection = null
                    redirects++
                    if (redirects > MAX_REDIRECTS) {
                        throw IOException("Too many wordlist redirects.")
                    }
                    currentUrl = URL(currentUrl, location)
                    continue
                }
                if (status != HttpURLConnection.HTTP_OK) {
                    throw IOException("Wordlist download returned HTTP $status.")
                }
                break
            }

            val contentLength = response.contentLengthLong
            if (contentLength > 0L && contentLength != source.expectedSizeBytes) {
                throw IOException(
                    "Wordlist size mismatch: server reports $contentLength bytes, " +
                        "expected ${source.expectedSizeBytes}.",
                )
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            response.inputStream.use { input ->
                temp.outputStream().buffered(256 * 1024).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        total += read
                        if (total > source.expectedSizeBytes) {
                            throw IOException("Wordlist download exceeded its expected size.")
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        onProgress(WordlistDownloadProgress(total, source.expectedSizeBytes))
                    }
                }
            }
            if (total != source.expectedSizeBytes) {
                throw IOException(
                    "Wordlist size mismatch: downloaded $total bytes, " +
                        "expected ${source.expectedSizeBytes}.",
                )
            }
            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha256.equals(source.expectedSha256, ignoreCase = true)) {
                throw IOException("Wordlist SHA-256 verification failed.")
            }
            validatePlainTextDownload(temp)
            temp
        } catch (error: Throwable) {
            temp.delete()
            throw error
        } finally {
            connection?.disconnect()
        }
    }

    private fun validatePlainTextDownload(file: File) {
        val sample = file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            val read = input.read(buffer)
            if (read <= 0) ByteArray(0) else buffer.copyOf(read)
        }
        if (sample.isEmpty()) throw IOException("Downloaded wordlist is empty.")
        if (sample.any { it == 0.toByte() }) {
            throw IOException("Downloaded wordlist contains binary data.")
        }
        val text = runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(sample))
                .toString()
        }.getOrElse {
            throw IOException("Downloaded wordlist is not valid UTF-8 text.")
        }
        if (text.lineSequence().none { it.isNotBlank() }) {
            throw IOException("Downloaded wordlist has no non-empty lines.")
        }
    }

    companion object {
        private const val MAX_REDIRECTS = 3

        internal fun isSecureHttpsUrl(raw: String): Boolean = runCatching {
            val url = URL(raw)
            url.protocol.equals("https", ignoreCase = true) &&
                !url.host.isNullOrBlank()
        }.getOrDefault(false)
    }
}
