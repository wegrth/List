package com.example.nbook.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * DeepSeek API Key 加密存储（契约 §22.3）：
 * AndroidKeyStore 里的 AES-256 密钥（别名 nbook-ai-key）+ AES/GCM/NoPadding，
 * 密文以 base64(iv + ciphertext) 存入 SharedPreferences（文件名 ai_secure）。
 * 明文 Key 不落盘；清除时同时删除 Keystore 密钥与 Prefs 密文。
 */
object SecureKeyStore {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "nbook-ai-key"
    private const val PREFS_NAME = "ai_secure"
    private const val PREF_KEY_BLOB = "ai_key_blob"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    /** 加密保存 API Key；传空串等价于清除 */
    fun save(context: Context, key: String) {
        val normalized = key.trim()
        if (normalized.isEmpty()) {
            clear(context)
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val cipherText = cipher.doFinal(normalized.toByteArray(Charsets.UTF_8))
        val blob = cipher.iv + cipherText
        prefs(context).edit()
            .putString(PREF_KEY_BLOB, Base64.encodeToString(blob, Base64.NO_WRAP))
            .apply()
    }

    /** 解密读取 API Key；未保存 / 解密失败（密钥被清除等）返回 null */
    fun load(context: Context): String? {
        val stored = prefs(context).getString(PREF_KEY_BLOB, null)
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return runCatching {
            val blob = Base64.decode(stored, Base64.NO_WRAP)
            require(blob.size > IV_BYTES) { "密文长度非法" }
            val iv = blob.copyOfRange(0, IV_BYTES)
            val cipherText = blob.copyOfRange(IV_BYTES, blob.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        }.getOrNull()
    }

    /** 清除 Key：删 Prefs 密文 + 删除 Keystore 密钥，避免残留 */
    fun clear(context: Context) {
        prefs(context).edit().remove(PREF_KEY_BLOB).apply()
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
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
}
