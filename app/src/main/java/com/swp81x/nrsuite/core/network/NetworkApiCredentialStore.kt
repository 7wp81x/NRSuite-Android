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
 * Encrypted storage for persistent remote API bearer tokens.
 *
 * The firmware stores only a SHA-256 hash of the token. If app data is cleared,
 * the device must be connected over USB to rotate/pair a new key.
 */
class NetworkApiCredentialStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        runCatching {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
    }

    fun load(deviceId: String): NetworkApiCredential? {
        return runCatching {
            val store = prefs ?: return@runCatching null
            val encrypted = store.getString(nodeKey(deviceId), null) ?: return@runCatching null
            val json = JSONObject(String(decrypt(encrypted), Charsets.UTF_8))
            val token = json.optString("token", "")
            val keyId = json.optString("key_id", "")
            val storedDeviceId = json.optString("device_id", deviceId)
            if (token.isBlank() || keyId.isBlank() || storedDeviceId.isBlank()) {
                null
            } else {
                NetworkApiCredential(
                    token = token,
                    keyId = keyId,
                    deviceId = storedDeviceId,
                    apiUrl = json.optString("api_url", ""),
                )
            }
        }.getOrNull()
    }

    fun save(credential: NetworkApiCredential): Boolean {
        return runCatching {
            val store = prefs ?: return@runCatching false
            val json = JSONObject().apply {
                put("token", credential.token)
                put("key_id", credential.keyId)
                put("device_id", credential.deviceId)
                put("api_url", credential.apiUrl)
            }
            store.edit()
                .putString(
                    nodeKey(credential.deviceId),
                    encrypt(json.toString().toByteArray(Charsets.UTF_8)),
                )
                .apply()
            true
        }.getOrDefault(false)
    }

    fun remove(deviceId: String) {
        runCatching { prefs?.edit()?.remove(nodeKey(deviceId))?.apply() }
    }

    private fun nodeKey(deviceId: String): String =
        "device_${deviceId.trim().uppercase()}"

    private fun encrypt(plain: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return base64(cipher.iv) + ":" + base64(cipher.doFinal(plain))
    }

    private fun decrypt(value: String): ByteArray {
        val parts = value.split(":", limit = 2)
        require(parts.size == 2) { "invalid stored API credential" }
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
        private const val PREFS_NAME = "nrsuite_network_api_credentials"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nrsuite_network_api_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
