package com.swp81x.nrsuite

import androidx.core.content.FileProvider
import com.swp81x.nrsuite.core.download.DownloadState
import com.swp81x.nrsuite.core.download.NrSuiteDownloadManager
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.update.FirmwareAssetDownloadState
import com.swp81x.nrsuite.core.update.ChecksumUtils
import com.swp81x.nrsuite.core.update.ReleaseInfo
import com.swp81x.nrsuite.core.update.deleteFirmwareChecksumSidecar
import com.swp81x.nrsuite.core.update.readFirmwareChecksumSidecar
import com.swp81x.nrsuite.core.update.writeFirmwareChecksumSidecar
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.update.compatibleFirmwareAssetsForDevice
import com.swp81x.nrsuite.core.update.firmwareChipFromAssetName
import com.swp81x.nrsuite.core.update.firmwareChipFromFirmwareName
import com.swp81x.nrsuite.core.update.firmwareTargetForConnectedDevice
import java.io.File
import kotlinx.coroutines.launch

internal fun MainViewModel.downloadFirmwareUpdateForCurrentDeviceImpl() {
    val connected = session?.state?.value as? ConnectionState.Connected ?: run {
        appendLog("Connect a device before downloading a firmware update.", level = LogLevel.ERROR)
        return
    }
    val target = firmwareTargetForConnectedDevice(connected.chip, connected.features) ?: run {
        appendLog("Could not determine the connected chip for firmware update.", level = LogLevel.ERROR)
        return
    }
    val release = _firmwareUpdate.value?.latest
        ?: _firmwareReleases.value.firstOrNull {
            it.compatibleFirmwareAssetsForDevice(connected.chip, connected.features).isNotEmpty()
        }
        ?: run {
            appendLog("No firmware release is available for $target.", level = LogLevel.ERROR)
            return
        }
    val asset = release
        .compatibleFirmwareAssetsForDevice(connected.chip, connected.features)
        .firstOrNull() ?: run {
        appendLog("No firmware asset matches $target in ${release.tag}.", level = LogLevel.ERROR)
        return
    }
    downloadFirmwareAssetImpl(release.tag, asset.name)
}

internal fun MainViewModel.prepareFirmwareAssetSelectionImpl(
    releaseTag: String,
    assetName: String,
) {
    if (_firmwareFlashing.value) return
    val release = _firmwareReleases.value.firstOrNull { it.tag == releaseTag } ?: return
    val asset = release.assets.firstOrNull { it.name == assetName } ?: return
    val destination = NrSuiteDownloadManager.destinationFile(
        app,
        "updates/firmware/${sanitizeFirmwareName(releaseTag)}-${sanitizeFirmwareName(asset.name)}",
    )
    val exists = destination.exists() && destination.length() > 0L
    if (exists) {
        val expectedSha256 = readFirmwareChecksumSidecar(destination)
        if (expectedSha256 == null) {
            // A cached remote image without its pinned checksum can no longer
            // be treated as trusted. Force a fresh download rather than
            // silently reusing bytes that may have been replaced on disk.
            destination.delete()
            val current = _firmwareAssetDownload.value
            if (current is FirmwareAssetDownloadState.Downloaded &&
                current.fileName == destination.name
            ) {
                _firmwareAssetDownload.value = FirmwareAssetDownloadState.Idle
            }
            appendLog(
                "Cached firmware ${destination.name} has no trusted SHA-256 sidecar; " +
                    "download it again before flashing.",
                level = LogLevel.ERROR,
                tag = "update",
            )
            return
        }
        if (_firmwareFlashName.value != destination.name) {
            downloadedFirmwarePath = destination.absolutePath
            selectDownloadedFirmwareImpl(destination, expectedSha256)
        }
        val current = _firmwareAssetDownload.value
        if (current !is FirmwareAssetDownloadState.Downloaded ||
            current.fileName != destination.name
        ) {
            _firmwareAssetDownload.value = FirmwareAssetDownloadState.Downloaded(destination.name)
        }
    } else {
        val current = _firmwareAssetDownload.value
        if (current is FirmwareAssetDownloadState.Downloaded &&
            current.fileName != destination.name
        ) {
            _firmwareAssetDownload.value = FirmwareAssetDownloadState.Idle
        }
    }
}

internal fun MainViewModel.downloadFirmwareAssetImpl(
    releaseTag: String,
    assetName: String,
) {
    val release = _firmwareReleases.value.firstOrNull { it.tag == releaseTag } ?: run {
        _firmwareAssetDownload.value =
            FirmwareAssetDownloadState.Failed("Firmware release $releaseTag not found")
        return
    }
    val asset = release.assets.firstOrNull { it.name == assetName } ?: run {
        _firmwareAssetDownload.value =
            FirmwareAssetDownloadState.Failed("Firmware asset $assetName not found")
        return
    }

    if (_firmwareAssetDownload.value is FirmwareAssetDownloadState.Downloading) return

    val destination = NrSuiteDownloadManager.destinationFile(
        app,
        "updates/firmware/${sanitizeFirmwareName(releaseTag)}-${sanitizeFirmwareName(assetName)}",
    )
    if (destination.exists() && destination.length() > 0L) {
        val expectedSha256 = readFirmwareChecksumSidecar(destination)
        if (expectedSha256 != null) {
            downloadedFirmwarePath = destination.absolutePath
            selectDownloadedFirmwareImpl(destination, expectedSha256)
            _firmwareAssetDownload.value = FirmwareAssetDownloadState.Downloaded(destination.name)
            return
        }
        destination.delete()
    }

    _firmwareAssetDownload.value = FirmwareAssetDownloadState.Downloading(percent = null)
    scope.launch {
        runCatching {
            val downloadId = NrSuiteDownloadManager.enqueue(
                context = app,
                url = asset.url,
                destination = destination,
                title = "NRSuite firmware",
                description = "Downloading ${asset.name}",
                mimeType = NrSuiteDownloadManager.MIME_BINARY,
            )
            NrSuiteDownloadManager.observe(app, downloadId).collect { state ->
                when (state) {
                    is DownloadState.Pending -> {
                        _firmwareAssetDownload.value =
                            FirmwareAssetDownloadState.Downloading(percent = null)
                    }
                    is DownloadState.Running -> {
                        _firmwareAssetDownload.value =
                            FirmwareAssetDownloadState.Downloading(state.percent)
                    }
                    is DownloadState.Paused -> {
                        _firmwareAssetDownload.value =
                            FirmwareAssetDownloadState.Downloading(state.percent)
                    }
                    DownloadState.Completed -> {
                        if (destination.exists() && destination.length() > 0L) {
                            val verification = verifyFirmwareAsset(release, asset.name, destination)
                            if (!verification.ok) {
                                destination.delete()
                                deleteFirmwareChecksumSidecar(destination)
                                _firmwareAssetDownload.value =
                                    FirmwareAssetDownloadState.Failed("SHA-256 verification failed")
                                appendLog(
                                    "Firmware SHA-256 verification failed for ${asset.name}.",
                                    level = LogLevel.ERROR,
                                )
                                return@collect
                            }
                            verification.expectedSha256?.let { expected ->
                                if (!writeFirmwareChecksumSidecar(destination, expected)) {
                                    appendLog(
                                        "Could not persist the pinned SHA-256 sidecar for " +
                                            "${asset.name}; the image must be downloaded again " +
                                            "after an app restart.",
                                        level = LogLevel.ERROR,
                                        tag = "update",
                                    )
                                }
                            }
                            purgeOldFirmwareFiles(destination, asset.name)
                            downloadedFirmwarePath = destination.absolutePath
                            selectDownloadedFirmwareImpl(
                                destination,
                                verification.expectedSha256,
                            )
                            _firmwareAssetDownload.value =
                                FirmwareAssetDownloadState.Downloaded(destination.name)
                            appendLog(
                                "Firmware downloaded: ${asset.name}" +
                                    verification.expectedSha256
                                        ?.let { " (SHA-256 verified)" }
                                        .orEmpty(),
                                tag = "update",
                            )
                        } else {
                            _firmwareAssetDownload.value =
                                FirmwareAssetDownloadState.Failed("Downloaded firmware is empty")
                        }
                    }
                    is DownloadState.Failed -> {
                        _firmwareAssetDownload.value =
                            FirmwareAssetDownloadState.Failed(state.reason)
                        _toastMessage.value = state.reason
                        appendLog(
                            "Firmware download failed: ${state.reason}",
                            level = LogLevel.ERROR,
                        )
                    }
                }
            }
        }.onFailure { error ->
            val message = error.message ?: "Firmware download failed"
            _firmwareAssetDownload.value = FirmwareAssetDownloadState.Failed(message)
            _toastMessage.value = message
            appendLog("Firmware download failed: $message", level = LogLevel.ERROR)
        }
    }
}

internal fun MainViewModel.prepareFirmwareFlasherForUpdateImpl() {
    val file = downloadedFirmwarePath?.let(::File)
    if (file != null && file.exists() && file.length() > 0L) {
        selectDownloadedFirmwareImpl(file)
    }
}

internal fun MainViewModel.prepareFirmwareFlasherForDiagnosticImpl(
    chip: String?,
    deviceId: Int? = null,
) {
    if (deviceId != null && !chip.isNullOrBlank()) {
        firmwareTargetChipHints[deviceId] = chip
        _firmwareTargetChip.value = chip
    }
    val file = downloadedFirmwarePath?.let(::File)
    val matchesChip = file != null &&
        file.exists() &&
        file.length() > 0L &&
        !chip.isNullOrBlank() &&
        firmwareChipFromFirmwareName(file.name) == chip
    if (matchesChip) {
        selectDownloadedFirmwareImpl(file!!)
        return
    }
    // Do not let a previously downloaded firmware for another board silently
    // become the selected image when entering the flasher from a failed
    // connection diagnostic.
    _firmwareFlashUri.value = null
    _firmwareFlashName.value = null
    _firmwareFlashSize.value = 0
    _firmwareExpectedSha256.value = null
    _firmwareFlashProgress.value = 0
    _firmwareFlashStatus.value = null
}

internal fun MainViewModel.selectDownloadedFirmwareImpl(
    file: File,
    expectedSha256: String? = readFirmwareChecksumSidecar(file),
) {
    runCatching {
        val uri = FileProvider.getUriForFile(
            app,
            "${app.packageName}.fileprovider",
            file,
        )
        _firmwareFlashUri.value = uri
        _firmwareFlashName.value = file.name
        _firmwareFlashSize.value = file.length()
        _firmwareExpectedSha256.value = expectedSha256
        _firmwareFlashProgress.value = 0
        _firmwareFlashStatus.value = null
        appendLog(
            "Firmware image selected: ${file.name}" +
                if (expectedSha256 != null) {
                    " (SHA-256 pinned; re-verified before flash)."
                } else {
                    " (no trusted SHA-256 available)."
                },
        )
    }.onFailure { error ->
        _firmwareAssetDownload.value =
            FirmwareAssetDownloadState.Failed(error.message ?: "Could not select firmware")
        appendLog(
            "Could not select downloaded firmware: ${error.message}",
            level = LogLevel.ERROR,
        )
    }
}

private fun sanitizeFirmwareName(raw: String): String =
    raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

private data class FirmwareAssetVerification(
    val ok: Boolean,
    val expectedSha256: String?,
)

private suspend fun MainViewModel.verifyFirmwareAsset(
    release: ReleaseInfo,
    assetName: String,
    file: File,
): FirmwareAssetVerification {
    val sumsAsset = release.assets.firstOrNull {
        it.name.equals("SHA256SUMS", ignoreCase = true)
    } ?: run {
        appendLog("No SHA256SUMS asset in ${release.tag}; skipping verification.", tag = "update")
        return FirmwareAssetVerification(ok = true, expectedSha256 = null)
    }

    val sumsText = ChecksumUtils.fetchText(sumsAsset.url)
    if (sumsText.isNullOrBlank()) {
        appendLog("Could not download SHA256SUMS for ${release.tag}.", level = LogLevel.ERROR)
        return FirmwareAssetVerification(ok = false, expectedSha256 = null)
    }
    val expected = ChecksumUtils.expectedHashFor(sumsText, assetName)
    if (expected.isNullOrBlank()) {
        appendLog("No checksum entry for $assetName in SHA256SUMS.", level = LogLevel.ERROR)
        return FirmwareAssetVerification(ok = false, expectedSha256 = null)
    }
    val actual = ChecksumUtils.sha256(file)
    if (actual == null) {
        appendLog("Could not compute SHA-256 for $assetName.", level = LogLevel.ERROR)
        return FirmwareAssetVerification(ok = false, expectedSha256 = expected)
    }
    return FirmwareAssetVerification(
        ok = actual.equals(expected, ignoreCase = true),
        expectedSha256 = expected,
    )
}

private fun purgeOldFirmwareFiles(current: File, assetName: String) {
    val parent = current.parentFile ?: return
    val chip = firmwareChipFromAssetName(assetName) ?: return
    parent.listFiles()?.forEach { file ->
        if (file.isFile &&
            file.name != current.name &&
            firmwareChipFromAssetName(file.name) == chip
        ) {
            runCatching { file.delete() }
            deleteFirmwareChecksumSidecar(file)
        }
    }
}

internal fun MainViewModel.clearUpdateDownloadsImpl() {
    val updateRoot = NrSuiteDownloadManager.destinationFile(app, "updates")
    runCatching { updateRoot.deleteRecursively() }
    _appUpdateDownload.value = com.swp81x.nrsuite.core.update.AppUpdateDownloadState.Idle
    _firmwareAssetDownload.value = FirmwareAssetDownloadState.Idle
    downloadedFirmwarePath = null
    appendLog("Downloaded update files cleared.", tag = "update")
}
