package com.swp81x.nrsuite.core.credentials

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * App-private persistence for Remote Evil Twin candidate sessions.
 *
 * These sessions are separate from CredentialStore because they may contain
 * unverified candidates. Only a verified password is promoted to the normal
 * credential-session store.
 */
class RemoteEvilTwinSessionStore(rootDirectory: File) {
    private val sessionsFile = File(rootDirectory, "remote_evil_twin_sessions.json")

    @Synchronized
    fun loadSessions(): List<RemoteEvilTwinSession> {
        if (!sessionsFile.exists()) return emptyList()
        val raw = runCatching { sessionsFile.readText() }.getOrNull() ?: return emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("sessions") ?: return emptyList()
        val sessions = mutableListOf<RemoteEvilTwinSession>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            runCatching { item.toRemoteSession() }.getOrNull()?.let { sessions += it }
        }
        return sessions.sortedByDescending { it.startedAt }
    }

    @Synchronized
    fun saveSessions(sessions: List<RemoteEvilTwinSession>) {
        sessionsFile.parentFile?.mkdirs()
        val root = JSONObject().apply {
            put("sessions", JSONArray().apply {
                sessions.forEach { put(it.toJson()) }
            })
        }
        val serialized = root.toString(2)
        val temp = File(sessionsFile.parentFile, "${sessionsFile.name}.tmp")
        temp.writeText(serialized)
        if (!temp.renameTo(sessionsFile)) {
            sessionsFile.writeText(serialized)
            temp.delete()
        }
    }

    @Synchronized
    fun upsert(session: RemoteEvilTwinSession) {
        val updated = (loadSessions().filterNot { it.id == session.id } + session)
            .sortedByDescending { it.startedAt }
        saveSessions(updated)
    }

    @Synchronized
    fun delete(id: String) {
        saveSessions(loadSessions().filterNot { it.id == id })
    }

    private fun RemoteEvilTwinSession.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("remoteDeviceId", remoteDeviceId)
        put("ssid", ssid)
        put("bssid", bssid)
        put("channel", channel ?: JSONObject.NULL)
        put("startedAt", startedAt)
        put("endedAt", endedAt ?: JSONObject.NULL)
        put("state", state.name)
        put("lastVerifiedAt", lastVerifiedAt ?: JSONObject.NULL)
        put("verificationAttemptCount", verificationAttemptCount)
        put("pcapPath", pcapPath ?: JSONObject.NULL)
        put("candidates", JSONArray().apply {
            candidates.forEach { credential ->
                put(JSONObject().apply {
                    put("value", credential.value)
                    put("capturedAt", credential.capturedAt)
                    put("status", credential.status.name)
                    put("source", credential.source.name)
                    put("details", JSONObject().apply {
                        credential.details.forEach { (key, value) -> put(key, value) }
                    })
                })
            }
        })
        attachedHandshake?.let { handshake ->
            put("attachedHandshake", JSONObject().apply {
                put("reference", handshake.reference)
                put("displayName", handshake.displayName)
                put("source", handshake.source.name)
                put("bssid", handshake.bssid)
                put("ssid", handshake.ssid)
                put("attachedAt", handshake.attachedAt)
            })
        }
    }

    private fun JSONObject.toRemoteSession(): RemoteEvilTwinSession {
        val candidates = mutableListOf<CapturedCredential>()
        optJSONArray("candidates")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val details = linkedMapOf<String, String>()
                item.optJSONObject("details")?.let { objectValue ->
                    objectValue.keys().forEach { key -> details[key] = objectValue.optString(key) }
                }
                candidates += CapturedCredential(
                    value = item.optString("value"),
                    capturedAt = item.optString("capturedAt"),
                    status = runCatching {
                        CredentialStatus.valueOf(item.optString("status"))
                    }.getOrDefault(CredentialStatus.PENDING),
                    source = runCatching {
                        CredentialSource.valueOf(item.optString("source"))
                    }.getOrDefault(CredentialSource.EVIL_TWIN),
                    details = details,
                )
            }
        }
        val attached = optJSONObject("attachedHandshake")?.let { handshake ->
            RemoteHandshakeAttachment(
                reference = handshake.optString("reference"),
                displayName = handshake.optString("displayName"),
                source = runCatching {
                    RemoteHandshakeAttachmentSource.valueOf(handshake.optString("source"))
                }.getOrDefault(RemoteHandshakeAttachmentSource.CUSTOM_PCAP),
                bssid = handshake.optString("bssid"),
                ssid = handshake.optString("ssid"),
                attachedAt = handshake.optString("attachedAt"),
            )
        }
        return RemoteEvilTwinSession(
            id = optString("id"),
            remoteDeviceId = optString("remoteDeviceId"),
            ssid = optString("ssid"),
            bssid = optString("bssid"),
            channel = optInt("channel", 0).takeIf { it > 0 },
            startedAt = optString("startedAt"),
            endedAt = optString("endedAt").takeIf { it.isNotBlank() },
            candidates = candidates,
            state = runCatching {
                RemoteEvilTwinSessionState.valueOf(optString("state"))
            }.getOrDefault(RemoteEvilTwinSessionState.PENDING_HANDSHAKE),
            attachedHandshake = attached,
            lastVerifiedAt = optString("lastVerifiedAt").takeIf { it.isNotBlank() },
            verificationAttemptCount = optInt("verificationAttemptCount", 0),
            pcapPath = optString("pcapPath").takeIf { it.isNotBlank() },
        )
    }
}
