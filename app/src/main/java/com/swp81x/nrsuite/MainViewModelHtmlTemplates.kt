package com.swp81x.nrsuite

import android.net.Uri
import android.provider.OpenableColumns
import com.swp81x.nrsuite.core.log.LogLevel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Resolve a user-visible SAF document name. [Uri.lastPathSegment] is only a
 * fallback because it commonly contains document-provider paths such as
 * "primary:Download/page.html".
 */
internal fun MainViewModel.resolveSafDisplayName(uri: Uri, fallback: String): String {
    val queryName = runCatching {
        app.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()
    return safeSafBasename(queryName ?: uri.lastPathSegment, fallback)
}

internal fun safeSafBasename(raw: String?, fallback: String): String {
    val candidate = raw
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.substringAfterLast(':')
        ?.trim()
        ?.takeIf { it.isNotBlank() }
    return candidate ?: fallback
}

internal fun MainViewModel.querySafSize(uri: Uri): Long? = runCatching {
    app.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) {
            cursor.getLong(index)
        } else {
            null
        }
    }
}.getOrNull()

internal fun MainViewModel.loadHtmlTemplatesImpl() = refreshHtmlTemplatesImpl()

/**
 * Scans the shared managed template library at <NRSuite root>/Portals.
 * All USB and Remote Captive Portal / Evil Twin screens observe the same
 * [_htmlTemplates] state updated by this function.
 */
internal fun MainViewModel.refreshHtmlTemplatesImpl() {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _htmlTemplates.value = emptyList()
        _htmlTemplateMessage.value = "Choose the NRSuite root directory in Settings to scan NRSuite/Portals."
        _htmlTemplateMessageIsError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        runCatching { htmlTemplateStore.scan(rootUri) }
            .onSuccess { templates ->
                _htmlTemplates.value = templates
                _htmlTemplateMessage.value = if (templates.isEmpty()) {
                    "No HTML templates found in NRSuite/Portals."
                } else {
                    "${templates.size} template(s) in NRSuite/Portals."
                }
                _htmlTemplateMessageIsError.value = false
                val shared = wifiToolPreferences.loadLastSavedTemplate()
                if (shared != null) {
                    val match = templates.firstOrNull { it.uri == shared.uri }
                    if (match != null) {
                        if (_evilTwinHtmlUri.value == null ||
                            _evilTwinHtmlUri.value?.toString() == match.uri
                        ) {
                            _evilTwinHtmlUri.value = Uri.parse(match.uri)
                            _evilTwinHtmlName.value = match.name
                            _evilTwinHtmlSelectedSize.value = match.sizeBytes
                            _evilTwinHtmlComplete.value = false
                        }
                        if (_portalHtmlUri.value == null ||
                            _portalHtmlUri.value?.toString() == match.uri
                        ) {
                            _portalHtmlUri.value = Uri.parse(match.uri)
                            _portalHtmlName.value = match.name
                            _portalHtmlSelectedSize.value = match.sizeBytes
                            _portalHtmlComplete.value = false
                        }
                    } else {
                        if (_evilTwinHtmlUri.value?.toString() == shared.uri &&
                            !_wifiAutoAuditState.value.customTemplateSelected
                        ) {
                            _evilTwinHtmlUri.value = null
                            _evilTwinHtmlName.value = null
                            _evilTwinHtmlSelectedSize.value = null
                            _evilTwinHtmlComplete.value = false
                        }
                        if (_portalHtmlUri.value?.toString() == shared.uri) {
                            _portalHtmlUri.value = null
                            _portalHtmlName.value = null
                            _portalHtmlSelectedSize.value = null
                            _portalHtmlComplete.value = false
                        }
                    }
                }
            }
            .onFailure { error ->
                _htmlTemplates.value = emptyList()
                _htmlTemplateMessage.value =
                    "HTML template scan failed: ${error.message ?: error.javaClass.simpleName}"
                _htmlTemplateMessageIsError.value = true
            }
    }
}

internal fun MainViewModel.importHtmlTemplateImpl(uri: Uri, name: String?) {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _htmlTemplateMessage.value = "Choose the NRSuite root directory in Settings first."
        _htmlTemplateMessageIsError.value = true
        return
    }
    val displayName = name?.let { safeSafBasename(it, "HTML template.html") }
        ?: resolveSafDisplayName(uri, "HTML template.html")
    scope.launch(Dispatchers.IO) {
        try {
            val stream = app.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open the selected HTML file.")
            val template = htmlTemplateStore.import(rootUri, displayName, stream)
            _htmlTemplates.value = htmlTemplateStore.scan(rootUri)
            _htmlTemplateMessage.value =
                "Imported '${template.name}' (${template.sizeBytes} bytes) into NRSuite/Portals."
            _htmlTemplateMessageIsError.value = false
            appendLog("HTML template imported: ${template.name} (${template.sizeBytes} bytes).")
        } catch (error: Throwable) {
            _htmlTemplateMessage.value = error.message ?: error.javaClass.simpleName
            _htmlTemplateMessageIsError.value = true
            appendLog(
                "HTML template import failed: ${error.message ?: error.javaClass.simpleName}",
                level = LogLevel.ERROR,
            )
        }
    }
}

internal fun MainViewModel.renameHtmlTemplateImpl(id: String, name: String) {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _htmlTemplateMessage.value = "Choose the NRSuite root directory in Settings first."
        _htmlTemplateMessageIsError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        try {
            val previous = _htmlTemplates.value.firstOrNull { it.id == id }
            htmlTemplateStore.rename(id, name)
            val refreshed = htmlTemplateStore.scan(rootUri)
            _htmlTemplates.value = refreshed
            val renamed = refreshed.firstOrNull { it.id == id }
            if (previous != null && renamed != null) {
                if (_portalHtmlName.value == previous.name) {
                    _portalHtmlName.value = renamed.name
                }
                if (_evilTwinHtmlName.value == previous.name) {
                    _evilTwinHtmlName.value = renamed.name
                }
                if (_remoteHtmlTemplateName.value == previous.name) {
                    _remoteHtmlTemplateName.value = renamed.name
                }
                _htmlTemplateMessage.value = "Renamed '${previous.name}' to '${renamed.name}'."
                _htmlTemplateMessageIsError.value = false
                appendLog("HTML template renamed: ${previous.name} -> ${renamed.name}.")
            }
        } catch (error: Throwable) {
            _htmlTemplateMessage.value = error.message ?: error.javaClass.simpleName
            _htmlTemplateMessageIsError.value = true
            appendLog(
                "HTML template rename failed: ${error.message ?: error.javaClass.simpleName}",
                level = LogLevel.ERROR,
            )
        }
    }
}

internal fun MainViewModel.deleteHtmlTemplateImpl(id: String) {
    val rootUri = _exportDirectory.value
    if (rootUri == null) {
        _htmlTemplateMessage.value = "Choose the NRSuite root directory in Settings first."
        _htmlTemplateMessageIsError.value = true
        return
    }
    scope.launch(Dispatchers.IO) {
        runCatching {
            val template = _htmlTemplates.value.firstOrNull { it.id == id }
            htmlTemplateStore.delete(id)
            val refreshed = htmlTemplateStore.scan(rootUri)
            _htmlTemplates.value = refreshed
            if (template != null && _portalHtmlUri.value?.toString() == template.uri) {
                _portalHtmlUri.value = null
                _portalHtmlName.value = null
                _portalHtmlSelectedSize.value = null
                _portalHtmlComplete.value = false
            }
            if (template != null && _evilTwinHtmlUri.value?.toString() == template.uri) {
                _evilTwinHtmlUri.value = null
                _evilTwinHtmlName.value = null
                _evilTwinHtmlSelectedSize.value = null
                _evilTwinHtmlComplete.value = false
            }
            if (template != null && _remoteHtmlTemplateId.value == template.id) {
                _remoteHtmlTemplateId.value = null
                _remoteHtmlTemplateName.value = null
                _remoteHtmlSelectedSize.value = null
            }
            _htmlTemplateMessage.value = template?.let { "Deleted '${it.name}'." } ?: "Template deleted."
            _htmlTemplateMessageIsError.value = false
        }.onFailure { error ->
            _htmlTemplateMessage.value = error.message ?: error.javaClass.simpleName
            _htmlTemplateMessageIsError.value = true
        }
    }
}

internal fun MainViewModel.useHtmlTemplateForPortalImpl(id: String) {
    val template = _htmlTemplates.value.firstOrNull { it.id == id } ?: return
    runCatching { htmlTemplateStore.uri(template) }
        .onSuccess { uri ->
            _portalHtmlUri.value = uri
            _portalHtmlName.value = template.name
            _portalHtmlSelectedSize.value = template.sizeBytes
            _portalHtmlUploading.value = false
            _portalHtmlUploadProgress.value = 0
            _portalHtmlComplete.value = false
            saveSharedSavedTemplateImpl(uri, template.name)
            _htmlTemplateMessage.value = "Portal will use '${template.name}'."
            _htmlTemplateMessageIsError.value = false
            appendLog("Portal HTML template selected: ${template.name}.")
        }
        .onFailure { error ->
            _htmlTemplateMessage.value = error.message ?: error.javaClass.simpleName
            _htmlTemplateMessageIsError.value = true
        }
}

internal fun MainViewModel.useHtmlTemplateForEvilTwinImpl(id: String) {
    val template = _htmlTemplates.value.firstOrNull { it.id == id } ?: return
    runCatching { htmlTemplateStore.uri(template) }
        .onSuccess { uri ->
            _evilTwinHtmlUri.value = uri
            _evilTwinHtmlName.value = template.name
            _evilTwinHtmlSelectedSize.value = template.sizeBytes
            _evilTwinHtmlUploading.value = false
            _evilTwinHtmlUploadProgress.value = 0
            _evilTwinHtmlComplete.value = false
            _wifiAutoAuditState.update { it.copy(customTemplateSelected = false) }
            saveSharedSavedTemplateImpl(uri, template.name)
            _htmlTemplateMessage.value = "Evil Twin will use '${template.name}'."
            _htmlTemplateMessageIsError.value = false
            appendLog("Evil Twin HTML template selected: ${template.name}.")
        }
        .onFailure { error ->
            _htmlTemplateMessage.value = error.message ?: error.javaClass.simpleName
            _htmlTemplateMessageIsError.value = true
        }
}
