package me.rerere.rikkahub.maginid

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Call only from IO. No shared preferences, cloud backup, chat export or plaintext fallback. */
internal class MaginSessionVault(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "magin-id-v1.bin"))
    private val aad = context.packageName.toByteArray(Charsets.UTF_8)
    private val alias = "magin.verified.session.v1"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(spec)
        return generator.generateKey()
    }

    fun save(token: String) {
        require(MaginIdRules.session(token))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad)
        val iv = cipher.iv
        check(iv.size == 12)
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.US_ASCII))
        val stream = file.startWrite()
        try {
            stream.write(iv)
            stream.write(encrypted)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    fun read(): String? {
        if (!file.baseFile.exists()) return null
        val data = file.readFully()
        check(data.size == 12 + 68 + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        cipher.updateAAD(aad)
        val token = String(cipher.doFinal(data, 12, data.size - 12), Charsets.US_ASCII)
        check(MaginIdRules.session(token))
        return token
    }

    fun clear() {
        file.delete()
        if (file.baseFile.exists()) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            store.deleteEntry(alias)
        }
    }
}
