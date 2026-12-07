package com.swp81x.nrsuite.ui

import androidx.compose.runtime.compositionLocalOf

enum class RemoteStatusKind {
    HIDDEN,
    CHECKING,
    READY,
    ATTENTION,
}

data class RemoteStatusUi(
    val kind: RemoteStatusKind = RemoteStatusKind.HIDDEN,
    val label: String = "Remote",
    val detail: String = "",
    val activeDeviceId: String? = null,
    val usbWebModeActive: Boolean = false,
    val remoteModeActive: Boolean = false,
    val hasTarget: Boolean = false,
    val clientModeActive: Boolean = false,
    val clientSsid: String = "",
    val clientIp: String = "",
    val clientStaConnected: Boolean = false,
    val uptimeMs: Long = 0L,
    val heapBytes: Int = 0,
    val heapMinFreeBytes: Int = 0,
    val heapMaxAllocBytes: Int = 0,
    val lastCheckedAtMs: Long = 0L,
    val apiUrl: String = "",
    val canCheck: Boolean = false,
    val canStopUsb: Boolean = false,
    val canStopRemote: Boolean = false,
    val onCheck: (() -> Unit)? = null,
    val onStopUsb: (() -> Unit)? = null,
    val onStopRemote: (() -> Unit)? = null,
    val onOpenWifiSettings: (() -> Unit)? = null,
)

val LocalRemoteStatus = compositionLocalOf { RemoteStatusUi() }
