package com.swp81x.nrsuite.core.settings

import android.content.Context
import android.content.SharedPreferences

data class StoredWifiAsset(
    val uri: String,
    val name: String,
)

data class StoredWifiScanPreferences(
    val autoScanOnModuleOpen: Boolean = false,
    val resumeScanAfterModule: Boolean = false,
)

data class StoredWifiAutoAuditConfig(
    val wpsPixiePreferenceEnabled: Boolean = true,
    val pmkidEnabled: Boolean = true,
    val crackerEnabled: Boolean = true,
    val evilTwinEnabled: Boolean = false,
    val deauthAssistEnabled: Boolean = true,
    val captureTimeoutSeconds: Int = 120,
    val wpsTimeoutSeconds: Int = 90,
    val evilTwinTimeoutSeconds: Int = 300,
    val deauthCount: Int = 8,
    val managedWordlist: StoredWifiAsset? = null,
)

/**
 * Small, app-private preference store for WiFi tool configuration defaults.
 *
 * Only managed/saved assets are persisted. Custom SAF files and transient
 * campaign state are deliberately excluded.
 */
class WifiToolPreferences(context: Context) {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadWifiScanPreferences(): StoredWifiScanPreferences = StoredWifiScanPreferences(
        autoScanOnModuleOpen = preferences.getBoolean(KEY_SCAN_AUTO_OPEN, false),
        resumeScanAfterModule = preferences.getBoolean(KEY_SCAN_RESUME_AFTER_MODULE, false),
    )

    fun saveWifiScanPreferences(config: StoredWifiScanPreferences) {
        preferences.edit()
            .putBoolean(KEY_SCAN_AUTO_OPEN, config.autoScanOnModuleOpen)
            .putBoolean(KEY_SCAN_RESUME_AFTER_MODULE, config.resumeScanAfterModule)
            .apply()
    }

    fun loadAutoAuditConfig(): StoredWifiAutoAuditConfig = StoredWifiAutoAuditConfig(
        wpsPixiePreferenceEnabled = preferences.getBoolean(KEY_AUDIT_WPS, true),
        pmkidEnabled = preferences.getBoolean(KEY_AUDIT_PMKID, true),
        crackerEnabled = preferences.getBoolean(KEY_AUDIT_CRACKER, true),
        evilTwinEnabled = preferences.getBoolean(KEY_AUDIT_EVIL_TWIN, false),
        deauthAssistEnabled = preferences.getBoolean(KEY_AUDIT_DEAUTH_ASSIST, true),
        captureTimeoutSeconds = preferences.getInt(KEY_AUDIT_CAPTURE_TIMEOUT, 120)
            .coerceIn(30, 600),
        wpsTimeoutSeconds = preferences.getInt(KEY_AUDIT_WPS_TIMEOUT, 90)
            .coerceIn(30, 600),
        evilTwinTimeoutSeconds = preferences.getInt(KEY_AUDIT_EVIL_TWIN_TIMEOUT, 300)
            .coerceIn(60, 3_600),
        deauthCount = preferences.getInt(KEY_AUDIT_DEAUTH_COUNT, 8).coerceIn(1, 20),
        managedWordlist = loadAsset(KEY_AUDIT_WORDLIST_URI, KEY_AUDIT_WORDLIST_NAME),
    )

    fun saveAutoAuditConfig(config: StoredWifiAutoAuditConfig) {
        preferences.edit()
            .putBoolean(KEY_AUDIT_WPS, config.wpsPixiePreferenceEnabled)
            .putBoolean(KEY_AUDIT_PMKID, config.pmkidEnabled)
            .putBoolean(KEY_AUDIT_CRACKER, config.crackerEnabled)
            .putBoolean(KEY_AUDIT_EVIL_TWIN, config.evilTwinEnabled)
            .putBoolean(KEY_AUDIT_DEAUTH_ASSIST, config.deauthAssistEnabled)
            .putInt(KEY_AUDIT_CAPTURE_TIMEOUT, config.captureTimeoutSeconds.coerceIn(30, 600))
            .putInt(KEY_AUDIT_WPS_TIMEOUT, config.wpsTimeoutSeconds.coerceIn(30, 600))
            .putInt(KEY_AUDIT_EVIL_TWIN_TIMEOUT, config.evilTwinTimeoutSeconds.coerceIn(60, 3_600))
            .putInt(KEY_AUDIT_DEAUTH_COUNT, config.deauthCount.coerceIn(1, 20))
            .putString(KEY_AUDIT_WORDLIST_URI, config.managedWordlist?.uri)
            .putString(KEY_AUDIT_WORDLIST_NAME, config.managedWordlist?.name)
            .apply()
    }

    fun loadLastManagedWordlist(): StoredWifiAsset? =
        loadAsset(KEY_LAST_WORDLIST_URI, KEY_LAST_WORDLIST_NAME)

    fun saveLastManagedWordlist(asset: StoredWifiAsset) {
        preferences.edit()
            .putString(KEY_LAST_WORDLIST_URI, asset.uri)
            .putString(KEY_LAST_WORDLIST_NAME, asset.name)
            .apply()
    }

    fun loadLastSavedTemplate(): StoredWifiAsset? =
        loadAsset(KEY_LAST_TEMPLATE_URI, KEY_LAST_TEMPLATE_NAME)

    fun saveLastSavedTemplate(asset: StoredWifiAsset) {
        preferences.edit()
            .putString(KEY_LAST_TEMPLATE_URI, asset.uri)
            .putString(KEY_LAST_TEMPLATE_NAME, asset.name)
            .apply()
    }

    private fun loadAsset(uriKey: String, nameKey: String): StoredWifiAsset? {
        val uri = preferences.getString(uriKey, null)?.takeIf { it.isNotBlank() }
            ?: return null
        val name = preferences.getString(nameKey, null)?.takeIf { it.isNotBlank() }
            ?: uri.substringAfterLast('/')
        return StoredWifiAsset(uri = uri, name = name)
    }

    private companion object {
        const val PREFS_NAME = "nrsuite_wifi_tool_preferences"
        const val KEY_SCAN_AUTO_OPEN = "scan_auto_open"
        const val KEY_SCAN_RESUME_AFTER_MODULE = "scan_resume_after_module"
        const val KEY_AUDIT_WPS = "audit_wps"
        const val KEY_AUDIT_PMKID = "audit_pmkid"
        const val KEY_AUDIT_CRACKER = "audit_cracker"
        const val KEY_AUDIT_EVIL_TWIN = "audit_evil_twin"
        const val KEY_AUDIT_DEAUTH_ASSIST = "audit_deauth_assist"
        const val KEY_AUDIT_CAPTURE_TIMEOUT = "audit_capture_timeout"
        const val KEY_AUDIT_WPS_TIMEOUT = "audit_wps_timeout"
        const val KEY_AUDIT_EVIL_TWIN_TIMEOUT = "audit_evil_twin_timeout"
        const val KEY_AUDIT_DEAUTH_COUNT = "audit_deauth_count"
        const val KEY_AUDIT_WORDLIST_URI = "audit_wordlist_uri"
        const val KEY_AUDIT_WORDLIST_NAME = "audit_wordlist_name"
        const val KEY_LAST_WORDLIST_URI = "last_wordlist_uri"
        const val KEY_LAST_WORDLIST_NAME = "last_wordlist_name"
        const val KEY_LAST_TEMPLATE_URI = "last_template_uri"
        const val KEY_LAST_TEMPLATE_NAME = "last_template_name"
    }
}
