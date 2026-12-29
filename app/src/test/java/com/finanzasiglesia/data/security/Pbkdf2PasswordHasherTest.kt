package com.finanzasiglesia.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Pbkdf2PasswordHasherTest {

    private val hasher = Pbkdf2PasswordHasher()

    @Test
    fun `genera hash PBKDF2 con sal aleatoria y verifica credenciales correctas`() {
        val h1 = hasher.hash("Iglesia2026")
        val h2 = hasher.hash("Iglesia2026")

        assertTrue(h1.startsWith("pbkdf2_sha256\$120000\$"))
        assertNotEquals("Cada hash debe usar una sal aleatoria distinta", h1, h2)
        assertTrue(hasher.verify("Iglesia2026", h1))
        assertTrue(hasher.verify("Iglesia2026", h2))
    }

    @Test
    fun `rechaza credenciales incorrectas y hashes malformados`() {
        val hash = hasher.hash("ClaveSegura99")
        assertFalse(hasher.verify("ClaveIncorrecta", hash))
        assertFalse(hasher.verify("", hash))
        assertFalse(hasher.verify("ClaveSegura99", ""))
        assertFalse(hasher.verify("ClaveSegura99", "md5\$1000\$abc\$def"))
        assertFalse(hasher.verify("ClaveSegura99", "pbkdf2_sha256\$0\$YWJj\$YWJj"))
        assertFalse(hasher.verify("ClaveSegura99", "pbkdf2_sha256\$9999999\$YWJj\$YWJj"))
        assertFalse(hasher.verify("ClaveSegura99", "pbkdf2_sha256\$1000\$no-base64!@#\$YWJj"))
    }
}
