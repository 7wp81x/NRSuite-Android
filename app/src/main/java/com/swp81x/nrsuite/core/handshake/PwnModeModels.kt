package com.swp81x.nrsuite.core.handshake

enum class HandshakeCrackStatus {
    UNCLEARED,
    CRACKED,
    FAILED,
}

enum class CrackSource {
    PWN_MODE,
    WPA_CRACKER,
}

enum class CapturedMaterialKind {
    HANDSHAKE,
    PMKID,
}

data class PwnModeState(
    val enabled: Boolean = false,
    val passwords: List<String> = emptyList(),
    val wordlistName: String? = null,
    val wordlistUri: String? = null,
    val sourceLineCount: Int = 0,
    val rejectedLineCount: Int = 0,
    val duplicateLineCount: Int = 0,
    val truncated: Boolean = false,
)

data class PwnVerificationRequest(
    val handshake: com.swp81x.nrsuite.core.wpa.WpaHandshake? = null,
    val pmkid: com.swp81x.nrsuite.core.wpa.CapturedPmkid? = null,
    val ssid: String,
    val entry: CapturedHandshakeEntry,
)

data class PwnModeQueueUiState(
    val active: Boolean = false,
    val queued: Int = 0,
    val currentCandidate: Int = 0,
    val totalCandidates: Int = 0,
    val currentBssid: String? = null,
    val queuedBssids: Set<String> = emptySet(),
)

data class CapturedHandshakeEntry(
    val bssid: String,
    val ssid: String,
    val channel: Int,
    val pcapPath: String,
    val capturedAt: String,
    val status: HandshakeCrackStatus = HandshakeCrackStatus.UNCLEARED,
    val password: String? = null,
    val crackSource: CrackSource? = null,
    /** SAF document URI when the capture lives outside app-private storage. */
    val pcapUri: String? = null,
    val pcapDisplayName: String = "",
    val captureKind: CapturedMaterialKind = CapturedMaterialKind.HANDSHAKE,
    val station: String? = null,
    val pmkidHex: String? = null,
    val wpa22000Line: String? = null,
) {
    val storageKey: String
        get() = pcapUri?.takeIf { it.isNotBlank() } ?: pcapPath

    val displayName: String
        get() = pcapDisplayName.ifBlank { pcapPath.substringAfterLast('/') }
}
