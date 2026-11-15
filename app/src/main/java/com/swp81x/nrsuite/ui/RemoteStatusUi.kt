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
)

val LocalRemoteStatus = compositionLocalOf { RemoteStatusUi() }
