package com.swp81x.nrsuite.core.network

import com.swp81x.nrsuite.core.wpa.CapturedPmkid

/** Saveable UI selection shared by Remote Handshake and Remote PMKID capture. */
data class RemoteTargetSelection(
    val ssid: String = "",
    val bssid: String = "",
    val channel: Int = 6,
    val rssi: Int = -127,
    val security: String = "",
    val vendor: String = "",
    val wps: Boolean = false,
) {
    val hasTarget: Boolean get() = bssid.isNotBlank()

    val summaryLine: String
        get() = when {
            !hasTarget -> "No target selected"
            ssid.isNotBlank() -> "$ssid · $bssid"
            else -> bssid
        }
}

fun RemoteWifiNetwork.toTargetSelection(): RemoteTargetSelection = RemoteTargetSelection(
    ssid = ssid,
    bssid = bssid.uppercase(),
    channel = channel,
    rssi = rssi,
    security = security,
    vendor = vendor,
    wps = wps,
)

enum class RemoteArtifactFileState {
    NONE,
    SAVED,
    MISSING,
}

data class RemoteArtifactPresentation(
    val state: RemoteArtifactFileState,
    val title: String,
    val detail: String,
    val validationMessage: String,
    val canDownload: Boolean,
    val canShare: Boolean,
    val canOpenCracker: Boolean,
    val showValidationWarning: Boolean,
) {
    val isMissing: Boolean get() = state == RemoteArtifactFileState.MISSING
    val isSaved: Boolean get() = state == RemoteArtifactFileState.SAVED
}

/**
 * Shared saved/missing/validation state for both remote capture types.
 * [fileExists] is passed in so this remains pure and unit-testable.
 */
fun resolveRemoteArtifactPresentation(
    kind: RemoteCaptureKind,
    artifact: RemoteHandshakeArtifact?,
    fileExists: Boolean,
    captureReady: Boolean,
    sessionId: Long,
    downloading: Boolean,
    pmkid: CapturedPmkid? = null,
): RemoteArtifactPresentation {
    if (artifact == null || artifact.localPath.isBlank()) {
        val readyTitle = when {
            captureReady && kind == RemoteCaptureKind.PMKID -> "PMKID capture ready"
            captureReady -> "Handshake capture ready"
            else -> "No saved ${kind.label.lowercase()} result"
        }
        val readyDetail = when {
            captureReady -> "Download the capture from the device to save it on this phone."
            pmkid != null && !pmkid.isAllZero -> "WPA*01 material is ready to hand off to WPA Cracker."
            else -> "Capture status will appear here after a remote capture."
        }
        return RemoteArtifactPresentation(
            state = RemoteArtifactFileState.NONE,
            title = readyTitle,
            detail = readyDetail,
            validationMessage = "",
            canDownload = captureReady && sessionId != 0L && !downloading,
            canShare = false,
            canOpenCracker = pmkid != null && !pmkid.isAllZero && pmkid.ssid.isNotBlank(),
            showValidationWarning = false,
        )
    }
    val state = if (fileExists) {
        RemoteArtifactFileState.SAVED
    } else {
        RemoteArtifactFileState.MISSING
    }
    val saved: RemoteHandshakeArtifact = artifact
    val valid = saved.valid || (kind == RemoteCaptureKind.PMKID && pmkid?.isValid == true)
    val missingDetail = "The saved ${kind.label.lowercase()} file is no longer present on this phone."
    val validation = saved.validationMessage.ifBlank {
        if (valid) "" else "Saved PCAP could not be validated."
    }
    return RemoteArtifactPresentation(
        state = state,
        title = when {
            state == RemoteArtifactFileState.MISSING -> "${kind.label} file missing"
            valid -> "${kind.label} saved"
            else -> "PCAP saved · validation warning"
        },
        detail = when (state) {
            RemoteArtifactFileState.MISSING -> missingDetail
            else -> listOf(
                saved.ssid.takeIf { it.isNotBlank() }?.let { "SSID $it" },
                saved.bssid.takeIf { it.isNotBlank() }?.let { "BSSID $it" },
            ).filterNotNull().joinToString(" · ").ifBlank {
                "Saved ${kind.label.lowercase()} capture"
            }
        },
        validationMessage = validation,
        canDownload = !downloading && captureReady,
        canShare = state == RemoteArtifactFileState.SAVED && !downloading,
        canOpenCracker = state == RemoteArtifactFileState.SAVED &&
            !downloading &&
            (valid || pmkid?.isValid == true || pmkid != null),
        showValidationWarning = !valid,
    )
}

/**
 * Returns whether the paired firmware advertises the capability required by
 * the selected remote capture mode. Handshake capture is always supported by
 * the Remote Capture v2 API; PMKID capture requires the additive
 * `remote_pmkid` capability flag.
 */
fun isRemoteCaptureFeatureSupported(
    kind: RemoteCaptureKind,
    features: Set<String>,
): Boolean = when (kind) {
    RemoteCaptureKind.HANDSHAKE -> true
    RemoteCaptureKind.PMKID -> "remote_pmkid" in features
}

data class RemoteCaptureActionGate(
    val canScan: Boolean,
    val canStart: Boolean,
    /** One consolidated message for all disabled remote actions. */
    val disabledReason: String?,
)

fun resolveRemoteCaptureActionGate(
    readiness: RemoteReadiness,
    operation: RemoteCaptureOperationState,
    scanning: Boolean,
    scanBusy: Boolean,
    captureBusy: Boolean,
    downloading: Boolean,
    hasTarget: Boolean,
    apiCheckDetail: String = "",
    requiredFeatureSupported: Boolean = true,
    missingFeatureMessage: String =
        "This firmware does not advertise the required remote capture capability.",
): RemoteCaptureActionGate {
    val readinessCopy = remoteReadinessCopy(readiness, apiCheckDetail)
    if (readiness != RemoteReadiness.READY) {
        return RemoteCaptureActionGate(
            canScan = false,
            canStart = false,
            disabledReason = readinessCopy.message,
        )
    }
    if (!requiredFeatureSupported) {
        return RemoteCaptureActionGate(
            canScan = false,
            canStart = false,
            disabledReason = missingFeatureMessage,
        )
    }
    val blockedByOperation = operation.isInProgress || captureBusy
    val blockedByScan = scanning || scanBusy
    val reason = when {
        blockedByOperation -> "A remote capture is already in progress."
        downloading -> "Wait for the current download to finish."
        blockedByScan -> "Remote scan in progress. Tap Stop scan to cancel or wait for results."
        !hasTarget -> "Select a target access point before starting."
        else -> null
    }
    val canScan = !blockedByOperation && !downloading && !blockedByScan
    val canStart = canScan && hasTarget
    return RemoteCaptureActionGate(
        canScan = canScan,
        canStart = canStart,
        disabledReason = reason,
    )
}

fun formatRemoteRssi(rssi: Int): String = "$rssi dBm"

fun formatRemoteTargetMeta(selection: RemoteTargetSelection): String = buildString {
    if (selection.ssid.isNotBlank()) append(selection.ssid)
    if (selection.bssid.isNotBlank()) {
        if (isNotEmpty()) append(" · ")
        append(selection.bssid.uppercase())
    }
    if (selection.channel > 0) append(" · ch ${selection.channel}")
    if (selection.security.isNotBlank()) append(" · ${selection.security}")
    if (selection.rssi > -127) append(" · ${formatRemoteRssi(selection.rssi)}")
    if (selection.wps) append(" · WPS")
    if (selection.vendor.isNotBlank()) append(" · ${selection.vendor}")
}
