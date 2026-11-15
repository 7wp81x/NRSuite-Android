package com.swp81x.nrsuite.core.network

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/**
 * Encrypted app-side storage for the last Network Mode profile.
 *
 * This contains the AP/STA password and the remote API URL. API bearer tokens
 * are stored separately in [NetworkApiCredentialStore] keyed by device ID.
 */
class NetworkSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        runCatching {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
    }

    fun load(deviceId: String, mode: NetworkModeSelection): NetworkProfile? {
        return runCatching {
            val store = prefs ?: return@runCatching null
            val encrypted = store.getString(profileKey(deviceId, mode), null)
                ?: store.getString(legacyDeviceKey(deviceId), null)
                ?: return@runCatching null
            decodeProfile(encrypted, deviceId).copy(mode = mode)
        }.getOrNull()
    }

    fun loadAllForMode(mode: NetworkModeSelection): Map<String, NetworkProfile> {
        return runCatching {
            val store = prefs ?: return@runCatching emptyMap()
            val ids = store.getStringSet(KEY_DEVICE_IDS, emptySet()).orEmpty()
            ids.mapNotNull { raw ->
                val deviceId = raw.trim()
                if (deviceId.isBlank()) return@mapNotNull null
                load(deviceId, mode)?.let { deviceId.uppercase() to it }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun save(deviceId: String, profile: NetworkProfile): Boolean {
        val cleanId = deviceId.trim()
        if (cleanId.isBlank()) return false
        return runCatching {
            val store = prefs ?: return@runCatching false
            val json = JSONObject().apply {
                put("mode", profile.mode.wireName)
                put("ssid", profile.ssid)
                put("password", profile.password)
                put("channel", profile.channel.coerceIn(1, 14))
                put("hidden_ssid", profile.hiddenSsid)
                put("auto_start", profile.autoStart)
                put("api_url", profile.apiUrl)
                put("expected_device_id", cleanId)
                put("last_check_at_ms", profile.lastCheckAtMs)
                put("last_success_at_ms", profile.lastSuccessAtMs)
            }
            val ids = store.getStringSet(KEY_DEVICE_IDS, emptySet()).orEmpty().toMutableSet()
            ids.add(cleanId.uppercase())
            store.edit()
                .putString(
                    profileKey(cleanId, profile.mode),
                    encrypt(json.toString().toByteArray(Charsets.UTF_8)),
                )
                .putStringSet(KEY_DEVICE_IDS, ids)
                .apply()
            true
        }.getOrDefault(false)
    }

    fun remove(deviceId: String) {
        runCatching {
            val store = prefs ?: return@runCatching
            val ids = store.getStringSet(KEY_DEVICE_IDS, emptySet()).orEmpty().toMutableSet()
            ids.remove(deviceId.trim().uppercase())
            store.edit()
                .remove(profileKey(deviceId, NetworkModeSelection.ACCESS_POINT))
                .remove(profileKey(deviceId, NetworkModeSelection.STATION))
                .remove(legacyDeviceKey(deviceId))
                .putStringSet(KEY_DEVICE_IDS, ids)
                .apply()
        }
    }

    fun selectedDeviceId(): String? =
        prefs?.getString(KEY_SELECTED_DEVICE_ID, null)?.takeIf { it.isNotBlank() }

    fun setSelectedDeviceId(deviceId: String?) {
        runCatching {
            val store = prefs ?: return@runCatching
            if (deviceId.isNullOrBlank()) {
                store.edit().remove(KEY_SELECTED_DEVICE_ID).apply()
            } else {
                store.edit().putString(KEY_SELECTED_DEVICE_ID, deviceId.uppercase()).apply()
            }
        }
    }

    /** Profile format from the first Network Mode implementation. */
    fun loadLegacy(): NetworkProfile? {
        return runCatching {
            val store = prefs ?: return@runCatching null
            val encrypted = store.getString(KEY_LEGACY_PROFILE, null)
                ?: return@runCatching null
            decodeProfile(encrypted, "", includeDeviceId = false)
        }.getOrNull()
    }

    fun clearLegacy() {
        runCatching { prefs?.edit()?.remove(KEY_LEGACY_PROFILE)?.apply() }
    }

    private fun decodeProfile(
        encrypted: String,
        deviceId: String,
        includeDeviceId: Boolean = true,
    ): NetworkProfile {
        val json = JSONObject(String(decrypt(encrypted), Charsets.UTF_8))
        return NetworkProfile(
            mode = when (json.optString("mode", "ap")) {
                "sta" -> NetworkModeSelection.STATION
                else -> NetworkModeSelection.ACCESS_POINT
            },
            ssid = json.optString("ssid", ""),
            password = json.optString("password", ""),
            channel = json.optInt("channel", 6).coerceIn(1, 14),
            hiddenSsid = json.optBoolean("hidden_ssid", false),
            autoStart = json.optBoolean("auto_start", false),
            apiUrl = json.optString("api_url", ""),
            lastCheckAtMs = json.optLong("last_check_at_ms", 0L),
            lastSuccessAtMs = json.optLong("last_success_at_ms", 0L),
            expectedDeviceId = if (includeDeviceId) {
                deviceId.ifBlank { json.optString("expected_device_id", "") }
            } else {
                ""
            },
        )
    }

    private fun profileKey(deviceId: String, mode: NetworkModeSelection): String =
        "profile_${deviceId.trim().uppercase()}_${mode.wireName}"

    private fun legacyDeviceKey(deviceId: String): String =
        "profile_${deviceId.trim().uppercase()}"

    private fun encrypt(plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return base64(cipher.iv) + ":" + base64(cipher.doFinal(plain))
    }

    private fun decrypt(value: String): ByteArray {
        val parts = value.split(":", limit = 2)
        require(parts.size == 2) { "invalid stored network profile" }
        val iv = Base64.getDecoder().decode(parts[0])
        val ciphertext = Base64.getDecoder().decode(parts[1])
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    companion object {
        private const val PREFS_NAME = "nrsuite_network_settings"
        private const val KEY_DEVICE_IDS = "network_profile_device_ids"
        private const val KEY_SELECTED_DEVICE_ID = "network_profile_selected_device_id"
        private const val KEY_LEGACY_PROFILE = "network_profile"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nrsuite_network_profile_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
