package com.swp81x.nrsuite.core.audit

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class WifiAutoAuditSessionStore(private val file: File) {
    fun load(): List<WifiAutoAuditSession> {
        if (!file.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText())
            val array = root.optJSONArray("sessions") ?: JSONArray()
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(item.toSession())
                }
            }.sortedByDescending { it.startedAt }
        }.getOrDefault(emptyList())
    }

    fun save(sessions: List<WifiAutoAuditSession>): Boolean = runCatching {
        file.parentFile?.mkdirs()
        val array = JSONArray()
        sessions.sortedByDescending { it.startedAt }.forEach { session ->
            array.put(session.toJson())
        }
        file.writeText(JSONObject().put("sessions", array).toString(2))
        true
    }.getOrDefault(false)

    private fun WifiAutoAuditSession.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("ssid", ssid)
        put("bssid", bssid)
        put("channel", channel)
        put("startedAt", startedAt)
        put("endedAt", endedAt ?: JSONObject.NULL)
        put("status", status.name)
        put("wordlistName", wordlistName)
        put("wordlistUri", wordlistUri ?: "")
        put("captureName", captureName ?: "")
        put("captureUri", captureUri ?: "")
        put("resultPassword", resultPassword ?: "")
        put("resultPin", resultPin ?: "")
        put("evilTwinCredentials", evilTwinCredentials)
        put("portalTemplateName", portalTemplateName ?: "")
        put("message", message ?: "")
        put("targetRssi", targetRssi)
        put("targetSecurity", targetSecurity)
        put("targetWps", targetWps)
        put("targetVendor", targetVendor ?: "")
        put("stages", JSONArray().apply {
            stages.forEach { stage ->
                put(JSONObject().apply {
                    put("stage", stage.stage.name)
                    put("status", stage.status.name)
                    put("startedAt", stage.startedAt ?: JSONObject.NULL)
                    put("endedAt", stage.endedAt ?: JSONObject.NULL)
                    put("message", stage.message ?: "")
                })
            }
        })
    }

    private fun JSONObject.toSession(): WifiAutoAuditSession = WifiAutoAuditSession(
        id = optString("id"),
        ssid = optString("ssid"),
        bssid = optString("bssid"),
        channel = optInt("channel", 0),
        startedAt = optLong("startedAt", 0L),
        endedAt = if (isNull("endedAt")) null else optLong("endedAt"),
        status = runCatching {
            WifiAutoAuditSessionStatus.valueOf(optString("status"))
        }.getOrDefault(WifiAutoAuditSessionStatus.FAILED),
        wordlistName = optString("wordlistName"),
        wordlistUri = optString("wordlistUri").takeIf { it.isNotBlank() },
        captureName = optString("captureName").takeIf { it.isNotBlank() },
        captureUri = optString("captureUri").takeIf { it.isNotBlank() },
        resultPassword = optString("resultPassword").takeIf { it.isNotBlank() },
        resultPin = optString("resultPin").takeIf { it.isNotBlank() },
        evilTwinCredentials = optInt("evilTwinCredentials", 0).coerceAtLeast(0),
        portalTemplateName = optString("portalTemplateName").takeIf { it.isNotBlank() },
        message = optString("message").takeIf { it.isNotBlank() },
        targetRssi = optInt("targetRssi", -100),
        targetSecurity = optString("targetSecurity", "UNKNOWN"),
        targetWps = optBoolean("targetWps", false),
        targetVendor = optString("targetVendor").takeIf { it.isNotBlank() },
        stages = runCatching {
            val array = optJSONArray("stages") ?: JSONArray()
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(
                        WifiAutoAuditStageRecord(
                            stage = WifiAutoAuditStage.valueOf(item.optString("stage")),
                            status = WifiAutoAuditStageStatus.valueOf(item.optString("status")),
                            startedAt = if (item.isNull("startedAt")) null else item.optLong("startedAt"),
                            endedAt = if (item.isNull("endedAt")) null else item.optLong("endedAt"),
                            message = item.optString("message").takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList()),
    )
}
