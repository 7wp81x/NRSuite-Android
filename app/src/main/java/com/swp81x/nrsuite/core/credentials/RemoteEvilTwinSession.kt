package com.swp81x.nrsuite.core.credentials

enum class RemoteEvilTwinSessionState {
    ACTIVE,
    PENDING_HANDSHAKE,
    VERIFYING,
    VERIFIED,
    NO_MATCH,
}

enum class RemoteHandshakeAttachmentSource {
    REMOTE_CAPTURE,
    SCANNED_CAPTURE,
    CUSTOM_PCAP,
    IMPORTED_22000,
}

data class RemoteHandshakeAttachment(
    val reference: String,
    val displayName: String,
    val source: RemoteHandshakeAttachmentSource,
    val bssid: String,
    val ssid: String,
    val attachedAt: String,
)

data class RemoteEvilTwinSession(
    val id: String,
    val remoteDeviceId: String,
    val ssid: String,
    val bssid: String,
    val channel: Int?,
    val startedAt: String,
    val endedAt: String?,
    val candidates: List<CapturedCredential>,
    val state: RemoteEvilTwinSessionState,
    val attachedHandshake: RemoteHandshakeAttachment? = null,
    val lastVerifiedAt: String? = null,
    val verificationAttemptCount: Int = 0,
    val pcapPath: String? = null,
)
