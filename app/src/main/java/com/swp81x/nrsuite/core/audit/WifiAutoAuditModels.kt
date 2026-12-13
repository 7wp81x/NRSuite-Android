package com.swp81x.nrsuite.core.audit

enum class WifiAutoAuditStage(val label: String) {
    WPS_PIXIE("WPS Pixie"),
    PMKID_CAPTURE("PMKID capture"),
    HANDSHAKE_CAPTURE("Handshake capture"),
    EVIL_TWIN("Evil Twin fallback"),
    WPA_CRACKER("WPA/WPA2 Cracker"),
}

enum class WifiAutoAuditStageStatus {
    PENDING,
    RUNNING,
    SUCCEEDED,
    FAILED,
    TIMED_OUT,
    SKIPPED,
    CANCELLED,
}

enum class WifiAutoAuditSessionStatus {
    RUNNING,
    COMPLETED,
    STOPPED,
    FAILED,
}

data class WifiAutoAuditStageRecord(
    val stage: WifiAutoAuditStage,
    val status: WifiAutoAuditStageStatus = WifiAutoAuditStageStatus.PENDING,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val message: String? = null,
)

data class WifiAutoAuditPasswordCandidate(
    val password: String,
    val validated: Boolean = false,
    val status: String? = null,
    val capturedAt: String? = null,
)

data class WifiAutoAuditSession(
    val id: String,
    val ssid: String,
    val bssid: String,
    val channel: Int,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: WifiAutoAuditSessionStatus = WifiAutoAuditSessionStatus.RUNNING,
    val wordlistName: String = "",
    val wordlistUri: String? = null,
    val captureName: String? = null,
    val captureUri: String? = null,
    val resultPassword: String? = null,
    val resultPin: String? = null,
    val resultSource: String? = null,
    val evilTwinCredentials: Int = 0,
    val evilTwinCandidates: List<WifiAutoAuditPasswordCandidate> = emptyList(),
    val portalTemplateName: String? = null,
    val stages: List<WifiAutoAuditStageRecord> = emptyList(),
    val message: String? = null,
    val targetRssi: Int = -100,
    val targetSecurity: String = "UNKNOWN",
    val targetWps: Boolean = false,
    val targetVendor: String? = null,
)
