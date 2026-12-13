package com.swp81x.nrsuite.core.audit

import org.json.JSONArray
import org.json.JSONObject

/**
 * Stable, shareable audit report. The report deliberately contains only data
 * already owned by the app-local audit session and never includes signing keys,
 * API tokens, or unrelated credentials.
 */
fun WifiAutoAuditSession.toAuditReportJson(): JSONObject = JSONObject().apply {
    put("schema", "nrsuite.wifi_auto_audit.report/v1")
    put("id", id)
    put("status", status.name.lowercase())
    put("startedAt", startedAt)
    put("endedAt", endedAt ?: JSONObject.NULL)
    put("durationMs", endedAt?.let { (it - startedAt).coerceAtLeast(0L) } ?: JSONObject.NULL)
    put("message", message ?: "")
    put("target", JSONObject().apply {
        put("ssid", ssid)
        put("bssid", bssid)
        put("channel", channel)
        put("rssi", targetRssi)
        put("security", targetSecurity)
        put("wps", targetWps)
        put("vendor", targetVendor ?: "")
    })
    put("wordlist", JSONObject().apply {
        put("name", wordlistName)
        put("uri", wordlistUri ?: "")
    })
    put("capture", JSONObject().apply {
        put("name", captureName ?: "")
        put("uri", captureUri ?: "")
    })
    put("resultPassword", resultPassword ?: "")
    put("resultPin", resultPin ?: "")
    put("resultSource", resultSource ?: "")
    put("evilTwinCredentials", evilTwinCredentials)
    put("evilTwinCandidates", JSONArray().apply {
        evilTwinCandidates.forEach { candidate ->
            put(JSONObject().apply {
                put("password", candidate.password)
                put("validated", candidate.validated)
                put("status", candidate.status ?: "")
                put("capturedAt", candidate.capturedAt ?: "")
            })
        }
    })
    put("portalTemplateName", portalTemplateName ?: "")
    put("stages", JSONArray().apply {
        stages.forEach { record ->
            put(JSONObject().apply {
                put("stage", record.stage.name.lowercase())
                put("label", record.stage.label)
                put("status", record.status.name.lowercase())
                put("startedAt", record.startedAt ?: JSONObject.NULL)
                put("endedAt", record.endedAt ?: JSONObject.NULL)
                put("durationMs", if (record.startedAt != null && record.endedAt != null) {
                    (record.endedAt - record.startedAt).coerceAtLeast(0L)
                } else {
                    JSONObject.NULL
                })
                put("message", record.message ?: "")
            })
        }
    })
}

fun WifiAutoAuditSession.toAuditReportText(): String = toAuditReportJson().toString(2)
