package com.voiprecorderroot.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureRecordingStore(private val context: Context) {

    private val keyAlias = "voip_recorder_root_aes"

    fun getSessionOutputFile(sessionId: String): File {
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        return File(dir, "${sessionId}.enc")
    }

    fun getWorkingWavFile(sessionId: String): File {
        val dir = File(context.cacheDir, "working").apply { mkdirs() }
        return File(dir, "${sessionId}.wav")
    }

    fun sealRecording(sessionId: String, wavFile: File): File {
        val output = getSessionOutputFile(sessionId)
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)

        try {
            FileInputStream(wavFile).use { source ->
                FileOutputStream(output).use { sink ->
                    val iv = cipher.iv
                    // Write IV size as 4-byte little-endian integer
                    val ivSizeBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(iv.size).array()
                    sink.write(ivSizeBuf)
                    sink.write(iv)

                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = source.read(buffer)
                        if (read <= 0) break
                        val encrypted = cipher.update(buffer, 0, read)
                        if (encrypted != null && encrypted.isNotEmpty()) {
                            sink.write(encrypted)
                        }
                    }

                    val finalBytes = cipher.doFinal()
                    if (finalBytes.isNotEmpty()) {
                        sink.write(finalBytes)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to seal recording for session $sessionId", e)
            output.delete()  // Clean up failed output
            throw e
        }

        try {
            wavFile.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete temp WAV file: ${wavFile.absolutePath}")
        }
        Log.d(TAG, "Recording sealed successfully: ${output.absolutePath}")
        return output
    }

    fun decryptForDebug(inputFile: File): ByteArray {
        val key = getOrCreateKey()
        try {
            FileInputStream(inputFile).use { source ->
                // Read IV size as 4-byte little-endian integer
                val ivSizeBuf = ByteArray(4)
                if (source.read(ivSizeBuf) != 4) {
                    throw IllegalArgumentException("Invalid encrypted file: cannot read IV size")
                }
                val ivSize = ByteBuffer.wrap(ivSizeBuf).order(ByteOrder.LITTLE_ENDIAN).int
                if (ivSize <= 0 || ivSize > 256) {
                    throw IllegalArgumentException("Invalid IV size: $ivSize")
                }
                val iv = ByteArray(ivSize)
                if (source.read(iv) != ivSize) {
                    throw IllegalArgumentException("Invalid encrypted file: cannot read IV")
                }

                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))

                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    val clear = cipher.update(buffer, 0, read)
                    if (clear != null && clear.isNotEmpty()) out.write(clear)
                }

                out.write(cipher.doFinal())
                return out.toByteArray()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt file: ${inputFile.absolutePath}", e)
            throw e
        }
    }

    fun applyRetentionPolicy(maxDays: Int) {
        if (maxDays <= 0) return

        val cutoff = System.currentTimeMillis() - (maxDays * 24L * 60L * 60L * 1000L)
        val dir = File(context.filesDir, "recordings")
        if (!dir.exists()) return

        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    private fun getOrCreateKey(): SecretKey {
        try {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = store.getKey(keyAlias, null) as? SecretKey
            if (existing != null) {
                Log.d(TAG, "Using existing encryption key")
                return existing
            }

            Log.d(TAG, "Generating new AES-256 encryption key")
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()

            generator.init(spec)
            return generator.generateKey()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get or create encryption key", e)
            throw e
        }
    }

    companion object {
        private const val TAG = "SecureRecordingStore"
    }
}
