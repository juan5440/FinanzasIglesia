package com.finanzasiglesia.domain.repository

import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.model.Transaction
import kotlinx.coroutines.flow.Flow

/** Borrador de comprobante ya comprimido por la capa de presentación. */
class ReceiptDraft(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

interface TransactionRepository {
    fun observeTransactions(churchId: String): Flow<List<Transaction>>
    fun observeTransaction(id: String): Flow<Transaction?>
    fun observeReceipts(transactionId: String): Flow<List<Receipt>>

    suspend fun getTransaction(id: String): Transaction?
    suspend fun getTransactionsBetween(churchId: String, startDate: Long, endDate: Long): List<Transaction>
    suspend fun getReceipts(transactionId: String): List<Receipt>

    /**
     * Registra un ingreso. El llamador (caso de uso) ya validó permisos, acceso, período y montos.
     */
    suspend fun registerIncome(
        actorUserId: String,
        churchId: String,
        departmentId: String,
        fundId: String,
        categoryId: String?,
        date: Long,
        description: String,
        amountCents: Long,
        receiptNumber: String?,
        observations: String?,
        receipts: List<ReceiptDraft>
    ): Transaction

    suspend fun registerExpense(
        actorUserId: String,
        churchId: String,
        departmentId: String,
        fundId: String,
        categoryId: String?,
        date: Long,
        description: String,
        amountCents: Long,
        beneficiary: String?,
        receiptNumber: String?,
        observations: String?,
        overspendAuthorizedById: String?,
        overspendJustification: String?,
        receipts: List<ReceiptDraft>
    ): Transaction

    /** Crea las dos patas de la transferencia y devuelve la pata de salida. */
    suspend fun registerTransfer(
        actorUserId: String,
        churchId: String,
        sourceFundId: String,
        destinationFundId: String,
        date: Long,
        amountCents: Long,
        description: String,
        observations: String?
    ): Transaction

    suspend fun correctTransaction(
        actorUserId: String,
        originalId: String,
        fundId: String,
        categoryId: String?,
        date: Long,
        description: String,
        amountCents: Long,
        beneficiary: String?,
        receiptNumber: String?,
        observations: String?,
        overspendAuthorizedById: String?,
        overspendJustification: String?,
        reason: String,
        newReceipts: List<ReceiptDraft>,
        keepExistingReceipts: Boolean
    ): Transaction

    /** Anula un movimiento o, si es transferencia, ambas patas del mismo grupo. */
    suspend fun reverseTransaction(actorUserId: String, transactionId: String, reason: String): Transaction
}
