package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.credentialsDataStore by preferencesDataStore(name = "storyforge_secure_vault")

/**
 * Encrypts and stores optional third-party AI provider credentials using AndroidKeyStore AES-256-GCM
 * backed by DataStore Preferences. Never writes plaintext secrets to disk or logs credentials.
 */
class SecureCredentialVault(private val context: Context) {

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "storyforge_provider_aes_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val IV_SEPARATOR = ":"
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64$IV_SEPARATOR$dataB64"
    }

    private fun decrypt(payload: String): String? {
        val parts = payload.split(IV_SEPARATOR)
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun saveSecret(slotKey: String, secret: String) {
        val prefKey = stringPreferencesKey("enc_$slotKey")
        context.credentialsDataStore.edit { prefs ->
            if (secret.isBlank()) {
                prefs.remove(prefKey)
            } else {
                prefs[prefKey] = encrypt(secret.trim())
            }
        }
    }

    suspend fun getSecret(slotKey: String): String? {
        val prefKey = stringPreferencesKey("enc_$slotKey")
        val raw = context.credentialsDataStore.data.first()[prefKey] ?: return null
        return decrypt(raw)
    }

    fun observeConfiguredSlots(
        slots: List<String>,
        allowEndpointOnlySlots: Set<String> = emptySet()
    ): Flow<Map<String, Boolean>> =
        context.credentialsDataStore.data.map { prefs ->
            slots.associateWith { slot ->
                val hasKey = !prefs[stringPreferencesKey("enc_$slot")].isNullOrBlank()
                val hasUrl = !prefs[stringPreferencesKey("url_$slot")].isNullOrBlank()
                hasKey || (slot in allowEndpointOnlySlots && hasUrl)
            }
        }

    suspend fun saveEndpointConfig(slotKey: String, url: String) {
        val prefKey = stringPreferencesKey("url_$slotKey")
        context.credentialsDataStore.edit { prefs ->
            if (url.isBlank()) prefs.remove(prefKey) else prefs[prefKey] = url.trim()
        }
    }

    suspend fun getEndpointConfig(slotKey: String): String? {
        val prefKey = stringPreferencesKey("url_$slotKey")
        return context.credentialsDataStore.data.first()[prefKey]
    }

    fun observeEndpoint(slotKey: String): Flow<String> {
        val prefKey = stringPreferencesKey("url_$slotKey")
        return context.credentialsDataStore.data.map { it[prefKey].orEmpty() }
    }
}
