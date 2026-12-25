package com.nexor.vpn

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores imported VPN configurations as AES-GCM ciphertext. The AES key is
 * generated and retained by Android Keystore and is never written to disk.
 */
object ConfigVault {
    private const val PREFS = "nexor_secure_vault"
    private const val VALUE = "encrypted_profiles_v1"
    private const val KEY_ALIAS = "nexor_vpn_config_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun load(context: Context): MutableList<WireGuardProfile> {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(VALUE, null) ?: return mutableListOf()
        val blob = Base64.decode(encoded, Base64.NO_WRAP)
        require(blob.size > 12) { "Зашифрованное хранилище повреждено." }
        val iv = blob.copyOfRange(0, 12)
        val ciphertext = blob.copyOfRange(12, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        val json = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        val array = JSONArray(json)
        return MutableList(array.length()) { index ->
            val item = array.getJSONObject(index)
            WireGuardProfile(
                id = item.getString("id"),
                name = item.getString("name"),
                source = item.getString("source"),
                configText = item.getString("config"),
                approvedByUser = item.optBoolean("approved", false),
                lastVerifiedAt = item.optNullableLong("verifiedAt"),
                latencyMs = item.optNullableLong("latency")?.toInt(),
                jitterMs = item.optNullableLong("jitter")?.toInt(),
                packetLossPercent = item.optNullableDouble("loss"),
                throughputMbps = item.optNullableDouble("speed")
            )
        }
    }

    fun save(context: Context, profiles: List<WireGuardProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            val item = JSONObject()
                .put("id", profile.id)
                .put("name", profile.name)
                .put("source", profile.source)
                .put("config", profile.configText)
                .put("approved", profile.approvedByUser)
                .putNullable("verifiedAt", profile.lastVerifiedAt)
                .putNullable("latency", profile.latencyMs)
                .putNullable("jitter", profile.jitterMs)
                .putNullable("loss", profile.packetLossPercent)
                .putNullable("speed", profile.throughputMbps)
            array.put(item)
        }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(array.toString().toByteArray(Charsets.UTF_8))
        val blob = cipher.iv + encrypted
        val value = Base64.encodeToString(blob, Base64.NO_WRAP)
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(VALUE, value).commit()
        ) { "Не удалось сохранить зашифрованную конфигурацию." }
    }

    private fun JSONObject.putNullable(name: String, value: Any?): JSONObject =
        put(name, value ?: JSONObject.NULL)

    private fun JSONObject.optNullableLong(name: String): Long? =
        if (isNull(name) || !has(name)) null else optLong(name)

    private fun JSONObject.optNullableDouble(name: String): Double? =
        if (isNull(name) || !has(name)) null else optDouble(name)
}
