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
    val targetIds: List<String> = emptyList(),
    val onCheck: (() -> Unit)? = null,
    val onStop: (() -> Unit)? = null,
    val onSelectTarget: ((String) -> Unit)? = null,
)

val LocalRemoteStatus = compositionLocalOf { RemoteStatusUi() }
