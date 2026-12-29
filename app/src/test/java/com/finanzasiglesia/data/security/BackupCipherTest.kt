package com.finanzasiglesia.data.security

import com.finanzasiglesia.domain.AppException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCipherTest {

    private val passphrase = "frase-segura-2026".toCharArray()

    @Test
    fun `cifra y descifra conservando exactamente el contenido`() {
        val plain = buildString { append("{\"iglesias\":[\"Central\"],\"monto\":123456}"); append("\n"); append("ñandú €") }
            .toByteArray(Charsets.UTF_8) + ByteArray(256) { (it and 0xFF).toByte() }
        val encrypted = BackupCipher.encrypt(plain, passphrase)
        val decrypted = BackupCipher.decrypt(encrypted, passphrase)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun `formato binario FIBK1 con sal nonce y etiqueta GCM`() {
        val plain = "datos".toByteArray()
        val encrypted = BackupCipher.encrypt(plain, passphrase)
        assertEquals("FIBK1", encrypted.copyOfRange(0, 5).toString(Charsets.US_ASCII))
        // 5 magia + 16 sal + 12 nonce + contenido + 16 etiqueta de autenticación
        assertEquals(5 + 16 + 12 + plain.size + 16, encrypted.size)
        val second = BackupCipher.encrypt(plain, passphrase)
        assertFalse(encrypted.contentEquals(second))
        assertArrayEquals(plain, BackupCipher.decrypt(second, passphrase))
    }

    @Test
    fun `rechaza frase incorrecta`() {
        val encrypted = BackupCipher.encrypt("contenido".toByteArray(), passphrase)
        val error = assertThrows(AppException::class.java) {
            BackupCipher.decrypt(encrypted, "otra-frase-distinta".toCharArray())
        }
        assertTrue(error.message!!.contains("Frase de contraseña incorrecta"))
    }

    @Test
    fun `detecta manipulacion del texto cifrado o de la cabecera`() {
        val encrypted = BackupCipher.encrypt("contenido confidencial".toByteArray(), passphrase)

        val tampered = encrypted.copyOf()
        tampered[tampered.lastIndex - 3] = (tampered[tampered.lastIndex - 3].toInt() xor 0x01).toByte()
        val tamperError = assertThrows(AppException::class.java) { BackupCipher.decrypt(tampered, passphrase) }
        assertTrue(tamperError.message!!.contains("dañado"))
        assertTrue(tamperError.message!!.contains("Frase de contraseña incorrecta"))

        val badMagic = encrypted.copyOf()
        badMagic[0] = 'X'.code.toByte()
        val magicError = assertThrows(AppException::class.java) { BackupCipher.decrypt(badMagic, passphrase) }
        assertTrue(magicError.message!!.contains("no es un respaldo válido"))

        val truncated = encrypted.copyOf(encrypted.size - 1)
        assertThrows(AppException::class.java) { BackupCipher.decrypt(truncated, passphrase) }
    }

    @Test
    fun `exige frase de al menos ocho caracteres al cifrar`() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCipher.encrypt("x".toByteArray(), "corta".toCharArray())
        }
    }
}
