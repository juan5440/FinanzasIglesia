package com.finanzasiglesia.domain.security

import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.repository.ReceiptDraft
import java.io.File

/** Contrato de hashing de contraseñas/PIN. La implementación usa PBKDF2-HMAC-SHA256. */
interface PasswordHasher {
    fun hash(secret: String): String
    fun verify(secret: String, encodedHash: String): Boolean
}

/** Almacenamiento cifrado de comprobantes (AES-GCM con clave de Android Keystore). */
interface ReceiptStorage {
    fun save(receiptId: String, churchId: String, transactionId: String, draft: ReceiptDraft, now: Long): Receipt
    fun readBytes(receipt: Receipt): ByteArray?
    fun toPreviewFile(receipt: Receipt): File?
    fun copyToTransaction(receipt: Receipt, newTransactionId: String, now: Long): Receipt
    fun delete(receipt: Receipt)
    fun fileExists(receipt: Receipt): Boolean
    /** Elimina archivos de comprobantes que ya no existen en la base (p. ej. tras restaurar un respaldo). */
    fun deleteOrphans(validReceiptIds: Set<String>)
}

/** Validaciones de contraseñas y PIN compartidas por casos de uso. */
object CredentialPolicy {
    const val MIN_PASSWORD_LENGTH = 8

    fun validatePassword(password: String, label: String = "La contraseña"): String? = when {
        password.length < MIN_PASSWORD_LENGTH -> "$label debe tener al menos $MIN_PASSWORD_LENGTH caracteres."
        password.none { it.isLetter() } || password.none { it.isDigit() } ->
            "$label debe combinar letras y números."
        else -> null
    }

    fun validatePin(pin: String): String? = when {
        pin.length != 6 || pin.any { !it.isDigit() } -> "El PIN debe tener exactamente 6 dígitos."
        pin.toSet().size == 1 -> "El PIN no puede ser una secuencia repetida."
        pin == "123456" || pin == "654321" -> "Elija un PIN menos predecible."
        else -> null
    }

    fun validateUsername(username: String): String? {
        val u = username.trim().lowercase()
        return when {
            u.length < 4 -> "El usuario debe tener al menos 4 caracteres."
            !u.matches(Regex("^[a-z0-9._-]+$")) -> "El usuario solo puede tener letras minúsculas, números, punto, guion y guion bajo."
            else -> null
        }
    }
}
