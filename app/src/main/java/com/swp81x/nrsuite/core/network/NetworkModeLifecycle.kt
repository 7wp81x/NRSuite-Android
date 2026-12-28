package com.swp81x.nrsuite.core.network

enum class RemoteModeLifecycle {
    REMOTE_MODE_STOPPED,
    STARTING_MANAGEMENT_AP,
    API_LISTENING,
    MANAGEMENT_AP_CONNECTED,
    MANAGEMENT_AP_NOT_CONNECTED,
    WRONG_NETWORK,
    DEVICE_UNREACHABLE,
    ANOTHER_REMOTE_SESSION_ACTIVE,
    API_KEY_MISSING,
    CAPTURE_AP_TEMPORARILY_OFFLINE,
    RECONNECTING,
}

enum class RemoteModeLifecycleSeverity {
    NEUTRAL,
    INFO,
    OK,
    WARNING,
    ERROR,
}

data class RemoteModeLifecyclePresentation(
    val lifecycle: RemoteModeLifecycle,
    val title: String,
    val detail: String,
    val severity: RemoteModeLifecycleSeverity,
    val showWifiSettings: Boolean,
    val pairedDeviceLabel: String,
)

fun resolveRemoteModeLifecycle(
    profile: NetworkProfile,
    status: NetworkModeStatus,
    apiKeyAvailable: Boolean,
    apiKeyId: String,
    readiness: RemoteReadiness,
    operation: RemoteCaptureOperationState,
    starting: Boolean,
    managementApConnected: Boolean?,
    activeTargetDeviceId: String? = null,
): RemoteModeLifecyclePresentation {
    val pairedDevice = profile.expectedDeviceId
        .ifBlank { activeTargetDeviceId.orEmpty() }
        .trim()
        .uppercase()
        .ifBlank { "Not paired" }
    val displaySsid = status.ssid.ifBlank { profile.ssid }
    val apiUrl = status.apiUrl.ifBlank { profile.apiUrl }
    val lifecycle = when {
        operation.phase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP ||
            operation.phase == RemoteCaptureOperationPhase.RECONNECTED ->
            RemoteModeLifecycle.RECONNECTING
        operation.phase == RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ||
            operation.phase == RemoteCaptureOperationPhase.CAPTURE_RUNNING ->
            RemoteModeLifecycle.CAPTURE_AP_TEMPORARILY_OFFLINE
        starting -> RemoteModeLifecycle.STARTING_MANAGEMENT_AP
        !apiKeyAvailable || readiness == RemoteReadiness.API_KEY_MISSING ->
            RemoteModeLifecycle.API_KEY_MISSING
        readiness == RemoteReadiness.ANOTHER_REMOTE_SESSION_ACTIVE ->
            RemoteModeLifecycle.ANOTHER_REMOTE_SESSION_ACTIVE
        readiness == RemoteReadiness.WRONG_NETWORK -> RemoteModeLifecycle.WRONG_NETWORK
        readiness == RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED ->
            RemoteModeLifecycle.MANAGEMENT_AP_NOT_CONNECTED
        readiness == RemoteReadiness.DEVICE_UNREACHABLE ->
            RemoteModeLifecycle.DEVICE_UNREACHABLE
        readiness == RemoteReadiness.READY -> {
            // USB confirms the API listener is up, but without positive phone
            // Wi-Fi context we should not claim the phone is on the AP.
            if (status.connectedToUsb && status.apiUp && managementApConnected != true) {
                RemoteModeLifecycle.API_LISTENING
            } else {
                RemoteModeLifecycle.MANAGEMENT_AP_CONNECTED
            }
        }
        !status.running && !status.apiUp && status.connectedToUsb ->
            RemoteModeLifecycle.REMOTE_MODE_STOPPED
        !status.running && !status.apiUp && !status.connectedToUsb -> {
            when {
                status.mode.equals("off", ignoreCase = true) &&
                    profile.expectedDeviceId.isNotBlank() -> RemoteModeLifecycle.REMOTE_MODE_STOPPED
                managementApConnected == false -> RemoteModeLifecycle.MANAGEMENT_AP_NOT_CONNECTED
                else -> RemoteModeLifecycle.REMOTE_MODE_STOPPED
            }
        }
        status.running && !status.apiUp -> RemoteModeLifecycle.STARTING_MANAGEMENT_AP
        status.apiUp -> if (managementApConnected == false) {
            RemoteModeLifecycle.MANAGEMENT_AP_NOT_CONNECTED
        } else {
            RemoteModeLifecycle.API_LISTENING
        }
        status.running -> RemoteModeLifecycle.API_LISTENING
        else -> RemoteModeLifecycle.REMOTE_MODE_STOPPED
    }

    val (title, detail, severity, showWifi) = when (lifecycle) {
        RemoteModeLifecycle.REMOTE_MODE_STOPPED -> LifecycleCopy(
            "Remote Mode stopped",
            if (status.connectedToUsb) {
                "Start Remote Mode to bring up the management AP and authenticated API."
            } else {
                "Connect a device over USB to start or reconfigure Remote Mode."
            },
            RemoteModeLifecycleSeverity.NEUTRAL,
            false,
        )
        RemoteModeLifecycle.STARTING_MANAGEMENT_AP -> LifecycleCopy(
            "Starting management AP / API",
            "Remote Mode is starting. Wait for the API listener to come up.",
            RemoteModeLifecycleSeverity.INFO,
            false,
        )
        RemoteModeLifecycle.API_LISTENING -> LifecycleCopy(
            "API listening",
            "API ${apiUrl.ifBlank { "endpoint" }} is listening on the management AP ($displaySsid).",
            RemoteModeLifecycleSeverity.OK,
            managementApConnected == false,
        )
        RemoteModeLifecycle.MANAGEMENT_AP_CONNECTED -> LifecycleCopy(
            "Phone connected to management AP",
            "Authenticated Remote API is reachable at ${apiUrl.ifBlank { "the management AP" }}.",
            RemoteModeLifecycleSeverity.OK,
            false,
        )
        RemoteModeLifecycle.MANAGEMENT_AP_NOT_CONNECTED -> LifecycleCopy(
            "Phone not on management AP",
            "Join ${displaySsid.ifBlank { "the NRSuite management AP" }} to use Remote API features.",
            RemoteModeLifecycleSeverity.WARNING,
            true,
        )
        RemoteModeLifecycle.WRONG_NETWORK -> LifecycleCopy(
            "Wrong Wi-Fi network",
            "The phone is connected to a different network. Join " +
                "${displaySsid.ifBlank { "the NRSuite management AP" }} and retry.",
            RemoteModeLifecycleSeverity.ERROR,
            true,
        )
        RemoteModeLifecycle.DEVICE_UNREACHABLE -> LifecycleCopy(
            "Remote API unreachable",
            "The management AP is known but the authenticated API did not respond. " +
                "Reconnect to ${displaySsid.ifBlank { "the management AP" }} and retry.",
            RemoteModeLifecycleSeverity.ERROR,
            true,
        )
        RemoteModeLifecycle.ANOTHER_REMOTE_SESSION_ACTIVE -> LifecycleCopy(
            "Another Remote session is active",
            "Stop the active Remote Portal or Evil Twin session before starting a capture.",
            RemoteModeLifecycleSeverity.WARNING,
            false,
        )
        RemoteModeLifecycle.API_KEY_MISSING -> LifecycleCopy(
            "API key missing",
            if (apiKeyId.isNotBlank()) {
                "The device reports key $apiKeyId, but this phone has no stored key. Pair it over USB."
            } else {
                "No shared API key is available. Connect over USB and select Change key."
            },
            RemoteModeLifecycleSeverity.WARNING,
            false,
        )
        RemoteModeLifecycle.CAPTURE_AP_TEMPORARILY_OFFLINE -> LifecycleCopy(
            "Capture temporarily offline",
            "The management AP is intentionally offline while the capture runs. " +
                "Do not start another remote operation.",
            RemoteModeLifecycleSeverity.INFO,
            false,
        )
        RemoteModeLifecycle.RECONNECTING -> LifecycleCopy(
            "Reconnecting",
            "Waiting for the management AP to return. Capture status and artifact will sync automatically.",
            RemoteModeLifecycleSeverity.INFO,
            true,
        )
    }
    return RemoteModeLifecyclePresentation(
        lifecycle = lifecycle,
        title = title,
        detail = detail,
        severity = severity,
        showWifiSettings = showWifi,
        pairedDeviceLabel = pairedDevice,
    )
}

private data class LifecycleCopy(
    val title: String,
    val detail: String,
    val severity: RemoteModeLifecycleSeverity,
    val showWifiSettings: Boolean,
)
