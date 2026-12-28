package com.swp81x.nrsuite.core.network

/** Shared Remote API readiness states used by every Remote screen. */
enum class RemoteReadiness {
    READY,
    NOT_PAIRED,
    API_KEY_MISSING,
    REMOTE_MODE_OFF,
    MANAGEMENT_AP_NOT_CONNECTED,
    WRONG_NETWORK,
    ANOTHER_REMOTE_SESSION_ACTIVE,
    CAPTURE_AP_TEMPORARILY_OFFLINE,
    DEVICE_UNREACHABLE,
}

data class RemoteManagementApConnectivity(
    /** null = unknown; true/false = observed Wi-Fi transport state. */
    val wifiConnected: Boolean? = null,
    /**
     * True when the phone's Wi-Fi IPv4 address is in the same /24 as the
     * configured management-AP API endpoint. null when it cannot be inferred.
     */
    val onExpectedManagementNetwork: Boolean? = null,
    val localIpv4: String = "",
    val updatedAtMs: Long = 0L,
)

data class RemoteReadinessInput(
    val expectedDeviceId: String = "",
    val apiUrl: String = "",
    val apiKeyAvailable: Boolean = false,
    val networkModeConnectedToUsb: Boolean = false,
    val networkModeRunning: Boolean = false,
    val networkModeApiUp: Boolean = false,
    val networkModeMode: String = "",
    val apiCheckKind: NetworkApiCheckKind = NetworkApiCheckKind.IDLE,
    val apiCheckDetail: String = "",
    val apiCheckDeviceId: String = "",
    val activeRemoteFeature: Boolean = false,
    val operationPhase: RemoteCaptureOperationPhase = RemoteCaptureOperationPhase.READY,
    val captureStatusReachable: Boolean = false,
    val managementApConnected: Boolean? = null,
    val onExpectedManagementNetwork: Boolean? = null,
)

data class RemoteReadinessCopy(
    val title: String,
    val message: String,
    val actionHint: String,
    val showWifiSettings: Boolean,
    val blocksRemoteActions: Boolean,
)

/**
 * One resolver for Remote Handshake Capture, Remote PMKID Capture and Network
 * Mode. Precedence is intentional: an intentional management-AP outage is
 * reported as capture-offline before an unreachable API, and a known missing
 * key or stopped Remote Mode is reported before transport errors.
 */
fun resolveRemoteReadiness(input: RemoteReadinessInput): RemoteReadiness {
    if (input.expectedDeviceId.isBlank()) return RemoteReadiness.NOT_PAIRED

    if (input.operationPhase == RemoteCaptureOperationPhase.MANAGEMENT_AP_OFFLINE_EXPECTED ||
        input.operationPhase == RemoteCaptureOperationPhase.CAPTURE_RUNNING ||
        input.operationPhase == RemoteCaptureOperationPhase.WAITING_FOR_MANAGEMENT_AP
    ) {
        return RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE
    }

    if (input.activeRemoteFeature) return RemoteReadiness.ANOTHER_REMOTE_SESSION_ACTIVE

    if (!input.apiKeyAvailable) return RemoteReadiness.API_KEY_MISSING
    if (input.apiCheckKind == NetworkApiCheckKind.UNAUTHORIZED ||
        input.apiCheckKind == NetworkApiCheckKind.KEY_MISMATCH
    ) {
        return RemoteReadiness.API_KEY_MISSING
    }

    if (input.apiCheckKind == NetworkApiCheckKind.DEVICE_MISMATCH) {
        return RemoteReadiness.WRONG_NETWORK
    }

    val remoteModeOffKnown = input.networkModeConnectedToUsb &&
        !input.networkModeRunning &&
        !input.networkModeApiUp
    if (remoteModeOffKnown) return RemoteReadiness.REMOTE_MODE_OFF

    if (input.apiCheckKind == NetworkApiCheckKind.READY) return RemoteReadiness.READY

    if (input.managementApConnected == false) {
        return RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED
    }
    if (input.onExpectedManagementNetwork == false) {
        return RemoteReadiness.WRONG_NETWORK
    }

    if (input.captureStatusReachable) return RemoteReadiness.READY

    if (input.apiCheckKind == NetworkApiCheckKind.UNREACHABLE) {
        return when {
            input.managementApConnected == true -> RemoteReadiness.DEVICE_UNREACHABLE
            input.networkModeRunning || input.networkModeApiUp ->
                RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED
            else -> RemoteReadiness.DEVICE_UNREACHABLE
        }
    }

    if (input.apiCheckKind == NetworkApiCheckKind.IDLE ||
        input.apiCheckKind == NetworkApiCheckKind.CHECKING
    ) {
        return if (input.networkModeRunning || input.networkModeApiUp) {
            RemoteReadiness.READY
        } else if (input.managementApConnected == true) {
            RemoteReadiness.DEVICE_UNREACHABLE
        } else {
            RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED
        }
    }

    // ERROR, INVALID_RESPONSE and VERSION_MISMATCH all mean we reached
    // something at the API URL that is not a usable NRSuite endpoint.
    return RemoteReadiness.DEVICE_UNREACHABLE
}

fun remoteReadinessCopy(
    readiness: RemoteReadiness,
    apiCheckDetail: String = "",
): RemoteReadinessCopy = when (readiness) {
    RemoteReadiness.READY -> RemoteReadinessCopy(
        title = "Remote API ready",
        message = "Management AP and authenticated Remote API are ready.",
        actionHint = "",
        showWifiSettings = false,
        blocksRemoteActions = false,
    )
    RemoteReadiness.NOT_PAIRED -> RemoteReadinessCopy(
        title = "No paired device",
        message = "Connect an NRSuite device over USB and pair its Remote API key first.",
        actionHint = "Connect over USB",
        showWifiSettings = false,
        blocksRemoteActions = true,
    )
    RemoteReadiness.API_KEY_MISSING -> RemoteReadinessCopy(
        title = "API key missing",
        message = if (apiCheckDetail.isNotBlank()) {
            "$apiCheckDetail Connect over USB and select Change key."
        } else {
            "No saved Remote API key for this device. Connect over USB and select Change key."
        },
        actionHint = "Pair over USB",
        showWifiSettings = false,
        blocksRemoteActions = true,
    )
    RemoteReadiness.REMOTE_MODE_OFF -> RemoteReadinessCopy(
        title = "Remote Mode is off",
        message = "Start Remote Mode from Network Mode while the device is connected over USB.",
        actionHint = "Start Remote Mode",
        showWifiSettings = false,
        blocksRemoteActions = true,
    )
    RemoteReadiness.MANAGEMENT_AP_NOT_CONNECTED -> RemoteReadinessCopy(
        title = "Not on management AP",
        message = "Connect your phone to the NRSuite management AP, then retry.",
        actionHint = "Open Wi-Fi settings",
        showWifiSettings = true,
        blocksRemoteActions = true,
    )
    RemoteReadiness.WRONG_NETWORK -> RemoteReadinessCopy(
        title = "Wrong Wi-Fi network",
        message = if (apiCheckDetail.isNotBlank()) {
            apiCheckDetail
        } else {
            "Your phone is connected to a different network. Join the NRSuite management AP."
        },
        actionHint = "Open Wi-Fi settings",
        showWifiSettings = true,
        blocksRemoteActions = true,
    )
    RemoteReadiness.ANOTHER_REMOTE_SESSION_ACTIVE -> RemoteReadinessCopy(
        title = "Another Remote session is active",
        message = "Stop the active Remote Portal or Evil Twin session before starting a capture.",
        actionHint = "Stop active session",
        showWifiSettings = false,
        blocksRemoteActions = true,
    )
    RemoteReadiness.CAPTURE_AP_TEMPORARILY_OFFLINE -> RemoteReadinessCopy(
        title = "Management AP temporarily offline",
        message = "Waiting for the management AP to return… Capture continues on the device.",
        actionHint = "Open Wi-Fi settings",
        showWifiSettings = true,
        blocksRemoteActions = true,
    )
    RemoteReadiness.DEVICE_UNREACHABLE -> RemoteReadinessCopy(
        title = "Device unreachable",
        message = if (apiCheckDetail.isNotBlank()) {
            apiCheckDetail
        } else {
            "The Remote API did not respond. Confirm the management AP is in range and retry."
        },
        actionHint = "Retry",
        showWifiSettings = true,
        blocksRemoteActions = true,
    )
}

/**
 * Builds the single shared readiness input from the same profile/network/API
 * snapshot used by the remote screens and Network Mode.
 */
fun buildRemoteReadinessInput(
    profile: NetworkProfile,
    activeTargetDeviceId: String? = null,
    networkStatus: NetworkModeStatus,
    apiCheck: NetworkApiCheckResult,
    apiKeyAvailable: Boolean,
    connectivity: RemoteManagementApConnectivity = RemoteManagementApConnectivity(),
    activeRemoteFeature: Boolean = false,
    operation: RemoteCaptureOperationState = RemoteCaptureOperationState(),
    captureStatusReachable: Boolean = false,
): RemoteReadinessInput {
    val expectedDeviceId = profile.expectedDeviceId
        .ifBlank { activeTargetDeviceId.orEmpty() }
        .trim()
    return RemoteReadinessInput(
        expectedDeviceId = expectedDeviceId,
        apiUrl = profile.apiUrl,
        apiKeyAvailable = apiKeyAvailable,
        networkModeConnectedToUsb = networkStatus.connectedToUsb,
        networkModeRunning = networkStatus.running,
        networkModeApiUp = networkStatus.apiUp,
        networkModeMode = networkStatus.mode,
        apiCheckKind = apiCheck.kind,
        apiCheckDetail = apiCheck.detail,
        apiCheckDeviceId = apiCheck.deviceId,
        activeRemoteFeature = activeRemoteFeature,
        operationPhase = operation.phase,
        captureStatusReachable = captureStatusReachable,
        managementApConnected = connectivity.wifiConnected,
        onExpectedManagementNetwork = connectivity.onExpectedManagementNetwork,
    )
}

/** Returns the first three IPv4 octets used to compare the management subnet. */
fun ipv4Slash24Prefix(address: String): String? {
    val parts = address.trim().split('.')
    if (parts.size != 4) return null
    if (parts.any { part -> part.toIntOrNull()?.let { it in 0..255 } != true }) return null
    return parts.take(3).joinToString(".")
}

/** Derives the expected /24 prefix from a configured HTTP API base URL. */
fun managementSubnetPrefix(apiUrl: String): String? {
    val host = runCatching { java.net.URI(apiUrl.trim()).host }.getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: return null
    return ipv4Slash24Prefix(host)
}
