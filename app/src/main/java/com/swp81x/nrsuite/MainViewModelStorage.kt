package com.swp81x.nrsuite

import android.hardware.usb.UsbDevice
import android.net.Uri
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import com.swp81x.nrsuite.core.ducky.DuckyScriptSource
import com.swp81x.nrsuite.core.ducky.uniqueDuckyPayloadName
import com.swp81x.nrsuite.core.history.HistoryLevel
import com.swp81x.nrsuite.core.log.LogLevel
import com.swp81x.nrsuite.core.session.ConnectionState
import com.swp81x.nrsuite.core.storage.StorageFile
import com.swp81x.nrsuite.core.update.ChecksumUtils
import com.swp81x.nrsuite.core.usb.UsbSerialDeviceCatalog
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.update
import org.json.JSONObject

private const val PREF_DUCKY_SCRIPTS = "ducky_scripts"
private const val BADUSB_RAW_CHUNK_SIZE = 693

// BadUSB, DuckyScript library, and mass-storage file operations.

internal fun MainViewModel.setBadUsbPayloadImpl(uri: Uri, name: String?) {
    _badUsbPayloadUri.value = uri
    _badUsbPayloadName.value = name ?: uri.lastPathSegment ?: "payload.txt"
    _badUsbProgress.value = 0
    _badUsbArmedFingerprints.value = emptySet()
    appendLog("BadUSB payload selected: ${_badUsbPayloadName.value}")
}

internal fun MainViewModel.clearBadUsbPayloadImpl() {
    _badUsbPayloadUri.value = null
    _badUsbPayloadName.value = null
    _badUsbSavedScriptText.value = null
    _badUsbProgress.value = 0
    _badUsbArmedFingerprints.value = emptySet()
    appendLog("BadUSB payload cleared.")
}

internal fun MainViewModel.saveDuckyScriptImpl(name: String, script: String) {
    val cleanName = name.trim()
    if (cleanName.isBlank()) {
        _toastMessage.value = "Script name cannot be blank."
        return
    }
    scope.launch(Dispatchers.IO) {
        runCatching {
            val localUri = _duckyScriptEntries.value
                .firstOrNull { it.name == cleanName }
                ?.localUri
            if (localUri != null) {
                val document = DocumentFile.fromSingleUri(app, Uri.parse(localUri))
                    ?: throw IOException("DuckyScript no longer exists.")
                app.contentResolver.openOutputStream(document.uri, "wt")?.use { output ->
                    output.write(script.toByteArray(Charsets.UTF_8))
                } ?: throw IOException("Could not write the DuckyScript.")
            } else {
                duckyScriptStore.save(cleanName, script)
            }
        }.onSuccess {
            refreshDuckyScriptsFromStore()
            appendLog("Saved DuckyScript '$cleanName'.")
            _toastMessage.value = "Saved DuckyScript '$cleanName'."
        }.onFailure { error ->
            val message = error.message ?: "Could not save DuckyScript."
            appendLog("Could not save DuckyScript '$cleanName': $message", LogLevel.ERROR)
            _toastMessage.value = message
        }
    }
}

internal fun MainViewModel.deleteDuckyScriptImpl(name: String) {
    scope.launch(Dispatchers.IO) {
        runCatching {
            val entry = _duckyScriptEntries.value.firstOrNull { it.name == name }
            val localUri = entry?.localUri
            if (localUri != null) {
                val document = DocumentFile.fromSingleUri(app, Uri.parse(localUri))
                    ?: throw IOException("DuckyScript no longer exists.")
                if (!document.delete()) {
                    throw IOException("Storage provider refused to delete the DuckyScript.")
                }
                true
            } else {
                duckyScriptStore.delete(name)
            }
        }.onSuccess { deleted ->
            refreshDuckyScriptsFromStore()
            if (deleted) {
                appendLog("Deleted DuckyScript '$name'.")
                _toastMessage.value = "Deleted DuckyScript '$name'."
            } else {
                val message = "DuckyScript '$name' no longer exists."
                appendLog(message, LogLevel.ERROR)
                _toastMessage.value = message
            }
        }.onFailure { error ->
            val message = error.message ?: "Could not delete DuckyScript."
            appendLog("Could not delete DuckyScript '$name': $message", LogLevel.ERROR)
            _toastMessage.value = message
        }
    }
}

internal fun MainViewModel.useBadUsbSavedScriptImpl(name: String) {
    val script = _duckyScriptMap.value[name] ?: return
    _badUsbPayloadUri.value = null
    _badUsbPayloadName.value = name
    _badUsbSavedScriptText.value = script
    _badUsbArmedFingerprints.value = emptySet()
    appendLog("BadUSB script selected: $name")
}

internal fun MainViewModel.useBleSavedScriptImpl(name: String) {
    val script = _duckyScriptMap.value[name] ?: return
    _blePayloadUri.value = null
    _blePayloadName.value = name
    _bleSavedScriptText.value = script
    appendLog("BLE script selected: $name")
}

internal fun MainViewModel.loadDuckyScriptsImpl() {
    scope.launch(Dispatchers.IO) {
        _duckyScriptsLoading.value = true
        try {
            migrateLegacyDuckyScripts()
            migrateLegacyAppDuckyScripts()
            refreshDuckyScriptsFromStore()
        } finally {
            _duckyScriptsLoading.value = false
        }
    }
}

private fun MainViewModel.migrateLegacyDuckyScripts() {
    val raw = preferences.getString(PREF_DUCKY_SCRIPTS, null) ?: return
    val legacy = runCatching {
        val json = JSONObject(raw)
        buildMap {
            json.keys().forEach { key -> put(key, json.optString(key, "")) }
        }
    }.getOrElse {
        appendLog("Could not migrate legacy DuckyScripts.", LogLevel.ERROR)
        return
    }
    var migrated = 0
    var failed = 0
    legacy.forEach { (name, script) ->
        if (duckyScriptStore.get(name) == null) {
            runCatching { duckyScriptStore.save(name, script) }
                .onSuccess { migrated++ }
                .onFailure { error ->
                    failed++
                    appendLog(
                        "Could not migrate DuckyScript '$name': ${error.message}",
                        LogLevel.ERROR,
                    )
                }
        }
    }
    if (migrated > 0) {
        appendLog("Migrated $migrated legacy DuckyScript payload(s) to file storage.")
    }
    // Keep the legacy JSON if any payload failed to migrate so a later launch
    // can retry instead of silently losing scripts.
    if (failed == 0) {
        preferences.edit().remove(PREF_DUCKY_SCRIPTS).apply()
    }
}

private fun MainViewModel.migrateLegacyAppDuckyScripts() {
    val legacyEntries = runCatching { legacyDuckyScriptStore.list() }.getOrDefault(emptyList())
    var migrated = 0
    legacyEntries.forEach { entry ->
        if (duckyScriptStore.get(entry.name) == null) {
            runCatching { duckyScriptStore.save(entry.name, entry.script) }
                .onSuccess { migrated++ }
                .onFailure { error ->
                    appendLog(
                        "Could not migrate app-local DuckyScript '${entry.name}': " +
                            "${error.message}",
                        LogLevel.ERROR,
                    )
                }
        }
    }
    if (migrated > 0) {
        appendLog("Migrated $migrated app-local DuckyScript payload(s).")
    }
}

internal suspend fun MainViewModel.refreshDuckyScriptsFromStore() {
    runCatching {
        val installByLocalName = duckyCatalogInstallStore.load().values
            .associateBy { it.localName }
        val appEntries = duckyScriptStore.list().map { entry ->
            val install = installByLocalName[entry.name]
            if (install?.sha256?.equals(entry.sha256, ignoreCase = true) == true) {
                entry.copy(
                    source = DuckyScriptSource.DOWNLOADED,
                    catalogPayloadId = install.payloadId,
                )
            } else {
                entry.copy(source = DuckyScriptSource.USER_ADDED)
            }
        }
        val names = appEntries.mapTo(mutableSetOf()) { it.name }
        val localEntries = readLocalDuckyScripts(names)
        val entries = (appEntries + localEntries)
            .sortedWith(compareBy({ it.name.lowercase(java.util.Locale.US) }))
        _duckyScriptEntries.value = entries
        _duckyScriptMap.value = entries.associate { it.name to it.script }
    }.onFailure { error ->
        appendLog(
            "Could not load DuckyScript library: ${error.message}",
            LogLevel.ERROR,
        )
    }
}

private suspend fun MainViewModel.importDuckyScriptToLocalLibrary(
    name: String,
    script: String,
): String {
    val rootUri = _exportDirectory.value
        ?: return importDuckyScriptToAppStorage(name, script)
    val root = DocumentFile.fromTreeUri(app, rootUri)
        ?: throw IOException("Could not open the selected NRSuite root.")
    val library = root.findFile("DuckyLibrary") ?: root.createDirectory("DuckyLibrary")
        ?: throw IOException("Could not create NRSuite/DuckyLibrary.")
    val local = library.findFile("Local") ?: library.createDirectory("Local")
        ?: throw IOException("Could not create NRSuite/DuckyLibrary/Local.")
    if (script.toByteArray(Charsets.UTF_8).size > com.swp81x.nrsuite.core.ducky.DuckyScriptStore.MAX_DUCKY_SCRIPT_BYTES) {
        throw IOException("DuckyScript exceeds the library size limit.")
    }
    val existingNames = _duckyScriptEntries.value.mapTo(mutableSetOf()) { it.name }
    val uniqueName = uniqueDuckyPayloadName(name, existingNames)
    val safeFileStem = uniqueName
        .replace(Regex("[\\/:*?\"<>|]"), "_")
        .trim()
        .ifBlank { "duckyscript" }
    val target = local.createFile("text/plain", "$safeFileStem.txt")
        ?: throw IOException("Could not create the DuckyScript file in NRSuite/DuckyLibrary/Local.")
    try {
        app.contentResolver.openOutputStream(target.uri, "wt")?.use { output ->
            output.write(script.toByteArray(Charsets.UTF_8))
        } ?: throw IOException("Could not write the imported DuckyScript.")
    } catch (error: Throwable) {
        runCatching { target.delete() }
        throw error
    }
    return uniqueName
}

private fun MainViewModel.importDuckyScriptToAppStorage(name: String, script: String): String {
    val existingNames = _duckyScriptEntries.value.mapTo(mutableSetOf()) { it.name }
    val uniqueName = uniqueDuckyPayloadName(name, existingNames)
    duckyScriptStore.save(uniqueName, script)
    return uniqueName
}

internal fun MainViewModel.importDuckyScriptImpl(name: String, script: String) {
    scope.launch(Dispatchers.IO) {
        runCatching {
            importDuckyScriptToLocalLibrary(name, script)
        }.onSuccess { actualName ->
            refreshDuckyScriptsFromStore()
            appendLog("Imported DuckyScript '$actualName'.")
            _toastMessage.value = "Imported DuckyScript '$actualName'."
        }.onFailure { error ->
            val message = error.message ?: "Could not import DuckyScript."
            appendLog("DuckyScript import failed: $message", LogLevel.ERROR)
            _toastMessage.value = message
        }
    }
}

private suspend fun MainViewModel.readLocalDuckyScripts(
    existingNames: MutableSet<String>,
): List<com.swp81x.nrsuite.core.ducky.DuckyScriptEntry> {
    val rootUri = _exportDirectory.value ?: return emptyList()
    val root = runCatching { DocumentFile.fromTreeUri(app, rootUri) }.getOrNull()
        ?: return emptyList()
    val library = root.findFile("DuckyLibrary")
        ?: root.createDirectory("DuckyLibrary")
        ?: return emptyList()
    val local = library.findFile("Local")
        ?: library.createDirectory("Local")
        ?: return emptyList()
    return local.listFiles()
        .asSequence()
        .filter { file ->
            file.isFile &&
                file.name?.let {
                    it.endsWith(".txt", ignoreCase = true) ||
                        it.endsWith(".duck", ignoreCase = true)
                } == true
        }
        .mapNotNull { file ->
            runCatching {
                val bytes = app.contentResolver.openInputStream(file.uri)?.use { it.readBytes() }
                    ?: return@runCatching null
                if (bytes.isEmpty() ||
                    bytes.size > com.swp81x.nrsuite.core.ducky.DuckyScriptStore.MAX_DUCKY_SCRIPT_BYTES
                ) {
                    return@runCatching null
                }
                val text = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
                if (text.contains('\u0000')) return@runCatching null
                val baseName = file.name
                    ?.substringBeforeLast('.', file.name ?: "duckyscript")
                    ?.trim()
                    ?.ifBlank { "duckyscript" }
                    ?: "duckyscript"
                val uniqueName = uniqueDuckyPayloadName(baseName, existingNames)
                existingNames += uniqueName
                com.swp81x.nrsuite.core.ducky.DuckyScriptEntry(
                    name = uniqueName,
                    script = text,
                    sizeBytes = bytes.size.toLong(),
                    updatedAt = file.lastModified(),
                    sha256 = ChecksumUtils.sha256(bytes),
                    source = DuckyScriptSource.USER_ADDED,
                    localUri = file.uri.toString(),
                )
            }.getOrNull()
        }
        .toList()
}

internal fun MainViewModel.selectBadUsbTargetImpl(device: UsbDevice) {
    val entry = _devices.value.firstOrNull { it.device.deviceId == device.deviceId }
        ?: UsbSerialDeviceCatalog.find(usbManager, device)
    if (entry == null) {
        appendLog("No supported USB serial driver for ${device.deviceName}.")
        return
    }
    val previousDeviceId = _badUsbTargetDevice.value?.device?.deviceId
    _badUsbTargetDevice.value = entry
    if (previousDeviceId != entry.device.deviceId) {
        _badUsbProgress.value = 0
    }
    appendLog("BadUSB target: ${entry.displayName}")
}

internal fun MainViewModel.armBadUsbImpl(mscMode: Boolean) {
    val targetEntry = _badUsbTargetDevice.value
    if (targetEntry == null) {
        appendLog("Choose a BadUSB target device first.")
        return
    }

    val targetFingerprint = deviceFingerprintImpl(targetEntry.device)
    val targetSession = deviceSessions[targetFingerprint]?.session
    if (targetSession == null) {
        appendLog("Connect the selected BadUSB target first.")
        return
    }

    val targetState = targetSession.state.value as? ConnectionState.Connected
    if (targetState == null) {
        appendLog("The selected BadUSB target is not connected.")
        return
    }
    if (targetState.chip !in setOf("ESP32-S2", "ESP32-S3")) {
        appendLog("BadUSB requires ESP32-S2 or ESP32-S3 (selected chip: ${targetState.chip ?: "unknown"}).")
        return
    }
    if (targetState.features.isNotEmpty() && "badusb" !in targetState.features) {
        appendLog("The selected firmware does not advertise BadUSB support.")
        return
    }
    if (_badUsbUploading.value) return

    val payloadUri = _badUsbPayloadUri.value
    val savedScript = _badUsbSavedScriptText.value
    if (payloadUri == null && savedScript == null) {
        appendLog("Choose a DuckyScript payload first.")
        return
    }

    scope.launch {
        _badUsbUploading.value = true
        _badUsbProgress.value = 0
        try {
            val bytes = savedScript?.toByteArray(Charsets.UTF_8)
                ?: withContext(Dispatchers.IO) {
                    runCatching {
                        payloadUri?.let {
                            app.contentResolver
                                .openInputStream(it)
                                ?.use { stream -> stream.readBytes() }
                        }
                    }.getOrNull()
                }
            if (bytes == null) {
                appendLog("Could not read the selected BadUSB payload.")
                return@launch
            }
            if (bytes.isEmpty()) {
                appendLog("BadUSB payload is empty.")
                return@launch
            }

            val remoteFilename = "ducky.txt"
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + BADUSB_RAW_CHUNK_SIZE, bytes.size)
                val chunk = bytes.copyOfRange(offset, end)
                val encoded = android.util.Base64.encodeToString(chunk, android.util.Base64.NO_WRAP)
                val isLast = end == bytes.size

                var success = false
                for (attempt in 1..3) {
                    val response = targetSession.sendCommand(
                        "SET_FILE_CHUNK",
                        JSONObject().apply {
                            put("filename", remoteFilename)
                            put("data", encoded)
                            put("last", isLast)
                        },
                        timeoutMs = 6_000,
                    )
                    if (response?.optBoolean("ok") == true) {
                        success = true
                        break
                    }
                    appendLog("BadUSB chunk attempt $attempt failed; retrying...")
                    delay(300)
                }
                if (!success) {
                    appendLog("BadUSB upload failed at byte $offset.")
                    return@launch
                }

                offset = end
                _badUsbProgress.value = ((offset * 100) / bytes.size)
            }

            val response = targetSession.sendCommand(
                "START_BADUSB",
                JSONObject().apply {
                    put("filename", remoteFilename)
                    put("msc", mscMode)
                },
                timeoutMs = 10_000,
            )
            if (response?.optBoolean("ok") == true) {
                _badUsbArmedFingerprints.update { it + targetFingerprint }
                appendLog(
                    "BadUSB payload armed on ${targetEntry.displayName}. " +
                        "Unplug and re-plug the device to execute it once."
                )
                addHistory("badusb", "Payload armed for ${targetEntry.displayName}", HistoryLevel.SUCCESS)
            } else {
                appendLog("Failed to arm BadUSB payload: ${response?.optString("msg") ?: "timeout"}")
            }
        } finally {
            _badUsbUploading.value = false
        }
    }
}

internal fun MainViewModel.refreshStorageImpl() {
    val activeSession = session
    if (activeSession == null) {
        appendLog("Connect to a device before browsing storage.")
        return
    }
    if (_storageLoading.value) return

    _storageLoading.value = true
    scope.launch {
        val response = activeSession.sendCommand("MSC_LIST", timeoutMs = 8_000)
        _storageLoading.value = false
        if (response?.optBoolean("ok") != true) {
            appendLog("Failed to list storage: ${response?.optString("msg") ?: "timeout"}")
            return@launch
        }

        _storageTotal.value = response.optLong("total", 0L)
        _storageUsed.value = response.optLong("used", 0L)
        _storageFree.value = response.optLong("free", 0L)

        val files = mutableListOf<StorageFile>()
        val jsonFiles = response.optJSONArray("files")
        if (jsonFiles != null) {
            for (index in 0 until jsonFiles.length()) {
                val item = jsonFiles.optJSONObject(index) ?: continue
                files += StorageFile(
                    name = item.optString("name"),
                    size = item.optInt("size", 0),
                )
            }
        }
        _storageFiles.value = files
        appendLog("Storage: ${files.size} file(s), ${_storageFree.value} bytes free.")
    }
}

internal fun MainViewModel.deleteStorageFileImpl(name: String) {
    val activeSession = session
    if (activeSession == null) {
        appendLog("Connect to a device before deleting files.")
        return
    }
    scope.launch {
        val response = activeSession.sendCommand(
            "MSC_DELETE",
            JSONObject().put("path", name),
            timeoutMs = 8_000,
        )
        if (response?.optBoolean("ok") == true) {
            appendLog("Deleted $name.")
            refreshStorageImpl()
        } else {
            appendLog("Failed to delete $name: ${response?.optString("msg") ?: "timeout"}")
        }
    }
}

internal fun MainViewModel.startMassStorageImpl() {
    val activeSession = session
    if (activeSession == null) {
        appendLog("Connect to a device before entering mass storage mode.")
        return
    }
    val chip = (_connectionState.value as? ConnectionState.Connected)?.chip
    if (chip !in setOf("ESP32-S2", "ESP32-S3")) {
        appendLog("Mass storage start requires ESP32-S2 or ESP32-S3 (connected chip: ${chip ?: "unknown"}).")
        return
    }

    scope.launch {
        appendLog("Switching device to USB mass storage mode...")
        val response = activeSession.sendCommand("START_MSC", timeoutMs = 5_000)
        if (response?.optBoolean("ok") == true) {
            appendLog("Device is rebooting into mass storage mode; the USB bridge will disappear.")
        } else if (response == null) {
            appendLog("No response, expected: USB is re-enumerating as mass storage.")
        } else {
            appendLog("Device refused mass storage mode: ${response.optString("msg")}")
        }
    }
}
