package com.finanzasiglesia.data.security

import com.finanzasiglesia.domain.AppException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de respaldos. Formato binario:
 * "FIBK1" (5) | sal (16) | nonce (12) | ciphertext AES-256-GCM + tag.
 * Clave derivada con PBKDF2-HMAC-SHA256 (200 000 iteraciones).
 */
object BackupCipher {
    private val MAGIC = "FIBK1".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val ITERATIONS = 200_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val random = SecureRandom()

    fun encrypt(plain: ByteArray, passphrase: CharArray): ByteArray {
        require(passphrase.size >= 8) { "La frase de respaldo debe tener al menos 8 caracteres." }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(MAGIC)
        val cipherText = cipher.doFinal(plain)
        return MAGIC + salt + nonce + cipherText
    }

    fun decrypt(data: ByteArray, passphrase: CharArray): ByteArray {
        val minSize = MAGIC.size + SALT_BYTES + NONCE_BYTES + 16
        if (data.size < minSize || !data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw AppException("El archivo no es un respaldo válido de Finanzas Iglesia o está dañado.")
        }
        val salt = data.copyOfRange(MAGIC.size, MAGIC.size + SALT_BYTES)
        val nonce = data.copyOfRange(MAGIC.size + SALT_BYTES, MAGIC.size + SALT_BYTES + NONCE_BYTES)
        val cipherText = data.copyOfRange(MAGIC.size + SALT_BYTES + NONCE_BYTES, data.size)
        return try {
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(MAGIC)
            cipher.doFinal(cipherText)
        } catch (_: Exception) {
            throw AppException("Frase de contraseña incorrecta o archivo de respaldo dañado.")
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
