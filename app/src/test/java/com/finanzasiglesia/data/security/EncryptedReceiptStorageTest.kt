package com.finanzasiglesia.data.security

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.util.Constants
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class EncryptedReceiptStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class InMemoryKeyProvider(
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    ) : ReceiptKeyProvider {
        override fun getOrCreateKey(): SecretKey = key
    }

    private fun newStorage(provider: ReceiptKeyProvider = InMemoryKeyProvider()): EncryptedReceiptStorage =
        EncryptedReceiptStorage(
            filesDir = tempFolder.newFolder("files"),
            cacheDir = tempFolder.newFolder("cache"),
            keyProvider = provider
        )

    @Test
    fun `guarda comprobante cifrado en disco y lo descifra exactamente igual`() {
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        val storage = EncryptedReceiptStorage(filesDir, cacheDir, InMemoryKeyProvider())
        val originalBytes = "COMPROBANTE-JPG-SIMULADO-2026-\u00F1".toByteArray(Charsets.UTF_8) + ByteArray(512) { it.toByte() }

        val saved = storage.save(
            receiptId = "rec-1",
            churchId = "ch-1",
            transactionId = "tx-1",
            draft = ReceiptDraft("factura_001.jpg", "image/jpeg", originalBytes),
            now = 1_750_000_000_000L
        )

        assertTrue(storage.fileExists(saved))
        val onDisk = File(filesDir, saved.storedPath).readBytes()
        // Formato: [versión=1][nonce 12][ciphertext + tag 16]
        assertEquals(1.toByte(), onDisk[0])
        assertEquals(1 + 12 + originalBytes.size + 16, onDisk.size)
        assertFalse("No debe guardarse en texto plano", onDisk.toString(Charsets.UTF_8).contains("COMPROBANTE-JPG"))

        assertArrayEquals(originalBytes, storage.readBytes(saved))
        val preview = storage.toPreviewFile(saved)
        assertNotNull(preview)
        assertTrue(preview!!.name.endsWith(".jpg"))
        assertArrayEquals(originalBytes, preview.readBytes())
    }

    @Test
    fun `detecta manipulacion o clave distinta y protege archivos en copia y limpieza`() {
        val filesDir = tempFolder.newFolder("files")
        val cacheDir = tempFolder.newFolder("cache")
        val providerA = InMemoryKeyProvider()
        val providerB = InMemoryKeyProvider()
        val storageA = EncryptedReceiptStorage(filesDir, cacheDir, providerA)
        val storageB = EncryptedReceiptStorage(filesDir, cacheDir, providerB)

        val payload = byteArrayOf(10, 20, 30, 40, 50, 60)
        val r1 = storageA.save("rec-a", "ch-1", "tx-1", ReceiptDraft("a.png", "image/png", payload), 100L)
        val r2 = storageA.copyToTransaction(r1, "tx-2", 200L)

        assertEquals("tx-2", r2.transactionId)
        assertEquals(r1.sha256, r2.sha256)
        assertArrayEquals(payload, storageA.readBytes(r2))
        assertNull("Otra clave no debe descifrar el comprobante", storageB.readBytes(r1))

        val diskFile = File(filesDir, r1.storedPath)
        val tampered = diskFile.readBytes().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
        diskFile.writeBytes(tampered)
        assertNull("Contenido manipulado no debe descifrarse", storageA.readBytes(r1))

        storageA.toPreviewFile(r2)
        storageA.deleteOrphans(setOf(r2.id))
        assertFalse(storageA.fileExists(r1))
        assertTrue(storageA.fileExists(r2))

        storageA.delete(r2)
        assertFalse(storageA.fileExists(r2))
    }

    @Test
    fun `rechaza comprobantes vacios o mayores al limite`() {
        val storage = newStorage()
        assertThrows(AppException::class.java) {
            storage.save("r0", "c1", "t1", ReceiptDraft("vacio.jpg", "image/jpeg", ByteArray(0)), 1L)
        }
        assertThrows(AppException::class.java) {
            storage.save("r1", "c1", "t1", ReceiptDraft("grande.jpg", "image/jpeg", ByteArray(Constants.MAX_RECEIPT_BYTES + 1)), 1L)
        }
    }
}
