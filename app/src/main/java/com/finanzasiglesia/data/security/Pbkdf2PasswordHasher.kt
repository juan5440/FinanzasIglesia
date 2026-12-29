package com.finanzasiglesia.data.security

import com.finanzasiglesia.domain.security.PasswordHasher
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hash de contraseñas/PIN con PBKDF2-HMAC-SHA256, sal aleatoria de 16 bytes y 120 000 iteraciones.
 * Formato: pbkdf2_sha256$iteraciones$salBase64$hashBase64
 */
@Singleton
class Pbkdf2PasswordHasher @Inject constructor() : PasswordHasher {
    private val random = SecureRandom()

    override fun hash(secret: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val derived = derive(secret, salt, ITERATIONS)
        val enc = Base64.getEncoder()
        return "$ALGORITHM\$$ITERATIONS\$${enc.encodeToString(salt)}\$${enc.encodeToString(derived)}"
    }

    override fun verify(secret: String, encodedHash: String): Boolean {
        val parts = encodedHash.split('$')
        if (parts.size != 4 || parts[0] != ALGORITHM) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations <= 0 || iterations > 2_000_000) return false
        return try {
            val dec = Base64.getDecoder()
            val salt = dec.decode(parts[2])
            val expected = dec.decode(parts[3])
            val actual = derive(secret, salt, iterations, expected.size * 8)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(secret: String, salt: ByteArray, iterations: Int, keyBits: Int = KEY_BITS): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val ALGORITHM = "pbkdf2_sha256"
        private const val ITERATIONS = 120_000
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
    }
}
