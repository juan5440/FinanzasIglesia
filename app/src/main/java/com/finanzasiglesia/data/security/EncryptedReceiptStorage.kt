package com.finanzasiglesia.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.domain.security.ReceiptStorage
import com.finanzasiglesia.util.Constants
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

interface ReceiptKeyProvider {
    fun getOrCreateKey(): SecretKey
}

/** Provee una clave AES-256 no exportable desde Android Keystore. */
@Singleton
class AndroidKeystoreReceiptKeyProvider @Inject constructor() : ReceiptKeyProvider {
    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "finanzas_iglesia_receipt_key_v1"
    }
}

/**
 * Guarda los comprobantes cifrados con AES-256-GCM. El archivo en disco contiene:
 * [versión=1][nonce 12 bytes][ciphertext + tag].
 * La clave nunca sale del Keystore en producción.
 */
@Singleton
class EncryptedReceiptStorage(
    private val filesDir: File,
    private val cacheDir: File,
    private val keyProvider: ReceiptKeyProvider
) : ReceiptStorage {

    private val random = SecureRandom()

    @Synchronized
    override fun save(receiptId: String, churchId: String, transactionId: String, draft: ReceiptDraft, now: Long): Receipt {
        if (draft.bytes.isEmpty()) throw AppException("El comprobante está vacío.")
        if (draft.bytes.size > Constants.MAX_RECEIPT_BYTES) {
            throw AppException("El comprobante supera el tamaño máximo permitido (${Constants.MAX_RECEIPT_BYTES / (1024 * 1024)} MB).")
        }
        val relativePath = "$RECEIPTS_DIR/$receiptId.enc"
        val target = File(filesDir, relativePath)
        target.parentFile?.mkdirs()
        val encrypted = encrypt(draft.bytes)
        target.writeBytes(encrypted)
        val sha = MessageDigest.getInstance("SHA-256").digest(draft.bytes).joinToString("") { "%02x".format(it) }
        return Receipt(
            id = receiptId,
            churchId = churchId,
            transactionId = transactionId,
            fileName = draft.fileName.take(120),
            mimeType = draft.mimeType.ifBlank { "image/jpeg" },
            storedPath = relativePath,
            sizeBytes = draft.bytes.size.toLong(),
            sha256 = sha,
            createdAt = now
        )
    }

    override fun readBytes(receipt: Receipt): ByteArray? {
        val file = File(filesDir, receipt.storedPath)
        if (!file.exists()) return null
        return try {
            decrypt(file.readBytes())
        } catch (_: Exception) {
            null
        }
    }

    override fun toPreviewFile(receipt: Receipt): File? {
        val bytes = readBytes(receipt) ?: return null
        val previewDir = File(cacheDir, PREVIEW_DIR).apply { mkdirs() }
        val extension = when {
            receipt.mimeType.contains("png") -> "png"
            receipt.mimeType.contains("webp") -> "webp"
            else -> "jpg"
        }
        val out = File(previewDir, "${receipt.id}.$extension")
        if (!out.exists() || out.length() != bytes.size.toLong()) {
            out.writeBytes(bytes)
        }
        return out
    }

    override fun copyToTransaction(receipt: Receipt, newTransactionId: String, now: Long): Receipt {
        val bytes = readBytes(receipt)
            ?: throw AppException("No se pudo leer el comprobante original para conservarlo.")
        return save(
            receiptId = UUID.randomUUID().toString(),
            churchId = receipt.churchId,
            transactionId = newTransactionId,
            draft = ReceiptDraft(receipt.fileName, receipt.mimeType, bytes),
            now = now
        )
    }

    override fun delete(receipt: Receipt) {
        File(filesDir, receipt.storedPath).delete()
        File(cacheDir, "$PREVIEW_DIR/${receipt.id}.jpg").delete()
        File(cacheDir, "$PREVIEW_DIR/${receipt.id}.png").delete()
        File(cacheDir, "$PREVIEW_DIR/${receipt.id}.webp").delete()
    }

    override fun fileExists(receipt: Receipt): Boolean = File(filesDir, receipt.storedPath).exists()

    override fun deleteOrphans(validReceiptIds: Set<String>) {
        val dir = File(filesDir, RECEIPTS_DIR)
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".enc")) {
                val id = file.name.removeSuffix(".enc")
                if (id !in validReceiptIds) runCatching { file.delete() }
            }
        }
        val previewDir = File(cacheDir, PREVIEW_DIR)
        previewDir.listFiles()?.forEach { file ->
            val id = file.nameWithoutExtension
            if (id !in validReceiptIds) runCatching { file.delete() }
        }
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain)
        return byteArrayOf(FORMAT_VERSION) + iv + cipherText
    }

    private fun decrypt(data: ByteArray): ByteArray {
        if (data.size < 1 + IV_BYTES + 16 || data[0] != FORMAT_VERSION) {
            throw AppException("El archivo del comprobante está dañado.")
        }
        val iv = data.copyOfRange(1, 1 + IV_BYTES)
        val cipherText = data.copyOfRange(1 + IV_BYTES, data.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    companion object {
        private const val RECEIPTS_DIR = "receipts"
        private const val PREVIEW_DIR = "receipt_previews"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION: Byte = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
    }
}

/** Fabrica de producción para Hilt. */
object ReceiptStorageFactory {
    fun create(context: Context, keyProvider: ReceiptKeyProvider): EncryptedReceiptStorage =
        EncryptedReceiptStorage(context.filesDir, context.cacheDir, keyProvider)
}
