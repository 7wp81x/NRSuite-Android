package com.swp81x.nrsuite.core.audit

enum class WifiAutoAuditStage(val label: String) {
    HANDSHAKE_CAPTURE("Handshake capture"),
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

data class WifiAutoAuditSession(
    val id: String,
    val ssid: String,
    val bssid: String,
    val channel: Int,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: WifiAutoAuditSessionStatus = WifiAutoAuditSessionStatus.RUNNING,
    val wordlistName: String = "",
    val captureName: String? = null,
    val resultPassword: String? = null,
    val stages: List<WifiAutoAuditStageRecord> = emptyList(),
    val message: String? = null,
)
