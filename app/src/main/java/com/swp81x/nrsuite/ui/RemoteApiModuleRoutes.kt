package com.swp81x.nrsuite.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun RemoteHandshakeCaptureModuleRoute(
    onNavigateModule: (String) -> Unit,
) {
    RemoteHandshakeCaptureScreen(
        modifier = Modifier,
        onOpenCracker = { onNavigateModule("wpa_cracker") },
        onOpenEvilTwin = { onNavigateModule("remote_evil_twin") },
    )
}

@Composable
internal fun RemotePortalDemoModuleRoute() {
    RemotePortalDemoScreen(modifier = Modifier)
}

@Composable
internal fun RemoteEvilTwinDemoModuleRoute(
    onNavigateModule: (String) -> Unit,
) {
    RemoteEvilTwinDemoScreen(
        modifier = Modifier,
        onOpenHandshakeCapture = {
            onNavigateModule("remote_handshake_capture")
        },
    )
}
