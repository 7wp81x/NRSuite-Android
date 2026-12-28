package com.swp81x.nrsuite

import android.net.Uri
import com.swp81x.nrsuite.core.settings.StoredWifiAsset
import com.swp81x.nrsuite.core.settings.StoredWifiScanPreferences
import com.swp81x.nrsuite.core.settings.StoredWifiAutoAuditConfig
import com.swp81x.nrsuite.core.wordlist.ManagedWordlist
import kotlinx.coroutines.flow.update

internal fun MainViewModel.restoreWifiToolDefaultsImpl() {
    val scanPreferences = wifiToolPreferences.loadWifiScanPreferences()
    _wifiAutoScanOnOpen.value = scanPreferences.autoScanOnModuleOpen
    _wifiResumeScanAfterModule.value = scanPreferences.resumeScanAfterModule
    val config = wifiToolPreferences.loadAutoAuditConfig()
    val sharedWordlist = wifiToolPreferences.loadLastManagedWordlist()
    val auditWordlist = config.managedWordlist ?: sharedWordlist
    _wifiAutoAuditState.update { state ->
        state.copy(
            wpsPixiePreferenceEnabled = config.wpsPixiePreferenceEnabled,
            wpsPixieEnabled = config.wpsPixiePreferenceEnabled && state.target?.wps == true,
            pmkidEnabled = config.pmkidEnabled,
            crackerEnabled = config.crackerEnabled,
            evilTwinEnabled = config.evilTwinEnabled,
            deauthAssistEnabled = config.deauthAssistEnabled,
            captureTimeoutSeconds = config.captureTimeoutSeconds,
            wpsTimeoutSeconds = config.wpsTimeoutSeconds,
            evilTwinTimeoutSeconds = config.evilTwinTimeoutSeconds,
            deauthCount = config.deauthCount,
            wordlist = auditWordlist?.toManagedWordlist(),
            customWordlistUri = null,
            customWordlistName = null,
        )
    }
    if (_crackerWordlist.value == null && sharedWordlist != null) {
        _crackerWordlist.value = CrackerWordlistOption(
            uri = Uri.parse(sharedWordlist.uri),
            name = sharedWordlist.name,
        )
    }
    wifiToolPreferences.loadLastSavedTemplate()?.let(::applySharedSavedTemplateImpl)
}

internal fun MainViewModel.saveWifiAutoAuditConfigImpl() {
    val state = _wifiAutoAuditState.value
    wifiToolPreferences.saveAutoAuditConfig(
        StoredWifiAutoAuditConfig(
            wpsPixiePreferenceEnabled = state.wpsPixiePreferenceEnabled,
            pmkidEnabled = state.pmkidEnabled,
            crackerEnabled = state.crackerEnabled,
            evilTwinEnabled = state.evilTwinEnabled,
            deauthAssistEnabled = state.deauthAssistEnabled,
            captureTimeoutSeconds = state.captureTimeoutSeconds,
            wpsTimeoutSeconds = state.wpsTimeoutSeconds,
            evilTwinTimeoutSeconds = state.evilTwinTimeoutSeconds,
            deauthCount = state.deauthCount,
            managedWordlist = state.wordlist?.let { wordlist ->
                StoredWifiAsset(uri = wordlist.uri, name = wordlist.name)
            },
        ),
    )
}

internal fun MainViewModel.saveSharedManagedWordlistImpl(uri: Uri, name: String) {
    wifiToolPreferences.saveLastManagedWordlist(
        StoredWifiAsset(uri = uri.toString(), name = name),
    )
}

internal fun MainViewModel.saveSharedSavedTemplateImpl(uri: Uri, name: String) {
    wifiToolPreferences.saveLastSavedTemplate(
        StoredWifiAsset(uri = uri.toString(), name = name),
    )
}

internal fun MainViewModel.setWifiAutoAuditCustomHtmlFileImpl(uri: Uri, name: String?) {
    if (_wifiAutoAuditState.value.running) return
    setEvilTwinHtmlFileImpl(uri, name)
    _wifiAutoAuditState.update { it.copy(customTemplateSelected = true) }
}

internal fun MainViewModel.onWifiAutoAuditScreenOpenedImpl() {
    wifiAutoAuditScreenVisible = true
    val state = _wifiAutoAuditState.value
    if (!state.running) {
        _wifiAutoAuditState.update {
            it.copy(
                target = null,
                wpsPixieEnabled = false,
                error = null,
                status = "Select a target and enable at least one attack plan.",
            )
        }
    }
    if (state.wordlist == null && state.customWordlistUri == null) {
        wifiToolPreferences.loadLastManagedWordlist()?.let { asset ->
            _wifiAutoAuditState.update { it.copy(wordlist = asset.toManagedWordlist()) }
        }
    }
    if (!state.customTemplateSelected) {
        wifiToolPreferences.loadLastSavedTemplate()?.let(::applySharedSavedTemplateImpl)
    }
}

internal fun MainViewModel.onWifiAutoAuditScreenClosedImpl() {
    wifiAutoAuditScreenVisible = false
    if (!_wifiAutoAuditState.value.running) {
        clearWifiAutoAuditTransientAssetsImpl()
    }
}

internal fun MainViewModel.clearWifiAutoAuditTransientAssetsImpl() {
    val state = _wifiAutoAuditState.value
    if (state.customWordlistUri != null) {
        val fallback = wifiToolPreferences.loadAutoAuditConfig().managedWordlist
            ?: wifiToolPreferences.loadLastManagedWordlist()
        _wifiAutoAuditState.update {
            it.copy(
                wordlist = fallback?.toManagedWordlist(),
                customWordlistUri = null,
                customWordlistName = null,
            )
        }
    }
    if (state.customTemplateSelected) {
        val saved = wifiToolPreferences.loadLastSavedTemplate()
        if (saved == null) {
            _evilTwinHtmlUri.value = null
            _evilTwinHtmlName.value = null
            _evilTwinHtmlSelectedSize.value = null
            _evilTwinHtmlComplete.value = false
        } else {
            applySharedSavedTemplateImpl(saved)
        }
        _wifiAutoAuditState.update { it.copy(customTemplateSelected = false) }
    }
}

internal fun MainViewModel.applySharedSavedTemplateImpl(asset: StoredWifiAsset) {
    val uri = runCatching { Uri.parse(asset.uri) }.getOrNull() ?: return
    _evilTwinHtmlUri.value = uri
    _evilTwinHtmlName.value = asset.name
    _evilTwinHtmlSelectedSize.value = null
    _evilTwinHtmlComplete.value = false
    _portalHtmlUri.value = uri
    _portalHtmlName.value = asset.name
    _portalHtmlSelectedSize.value = null
    _portalHtmlComplete.value = false
}

private fun StoredWifiAsset.toManagedWordlist(): ManagedWordlist = ManagedWordlist(
    name = name,
    uri = uri,
    sizeBytes = 0L,
    lastModified = 0L,
)

internal fun MainViewModel.setWifiAutoScanOnOpenImpl(enabled: Boolean) {
    _wifiAutoScanOnOpen.value = enabled
    wifiToolPreferences.saveWifiScanPreferences(
        StoredWifiScanPreferences(
            autoScanOnModuleOpen = enabled,
            resumeScanAfterModule = _wifiResumeScanAfterModule.value,
        ),
    )
}

internal fun MainViewModel.setWifiResumeScanAfterModuleImpl(enabled: Boolean) {
    _wifiResumeScanAfterModule.value = enabled
    wifiToolPreferences.saveWifiScanPreferences(
        StoredWifiScanPreferences(
            autoScanOnModuleOpen = _wifiAutoScanOnOpen.value,
            resumeScanAfterModule = enabled,
        ),
    )
}
