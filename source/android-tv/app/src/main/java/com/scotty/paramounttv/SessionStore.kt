package com.scotty.paramounttv

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Verified cookies and the local shelf. Passwords and activation codes are never written. */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("encrypted_session", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun read(): JSONObject? {
        val cipherText = prefs.getString("ciphertext", null) ?: return null
        val iv = prefs.getString("iv", null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        cipher.updateAAD(BuildConfig.APPLICATION_ID.toByteArray())
        val clear = cipher.doFinal(Base64.decode(cipherText, Base64.NO_WRAP))
        return JSONObject(String(clear, Charsets.UTF_8))
    }

    fun write(session: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(BuildConfig.APPLICATION_ID.toByteArray())
        val encrypted = cipher.doFinal(session.toString().toByteArray(Charsets.UTF_8))
        val ok = prefs.edit()
            .putString("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()
        if (!ok) error("Session storage failed")
    }

    fun clear() {
        if (!prefs.edit().clear().commit()) error("Session removal failed")
    }

    private companion object {
        const val ALIAS = "smooth_paramount_session_v1"
    }
}
