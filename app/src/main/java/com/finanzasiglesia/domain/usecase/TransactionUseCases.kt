package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import com.finanzasiglesia.util.appRunCatching
import java.time.LocalDate
import javax.inject.Inject

private fun parseAmount(input: String): Long {
    val cents = Money.parseToCents(input.trim())
        ?: throw AppException("El monto no es válido. Escriba un número como 125.50 (sin signos ni letras).")
    if (cents <= 0) throw AppException("El monto debe ser mayor que cero.")
    return cents
}

private fun accountingDate(date: LocalDate): Long = DateUtils.startOfDayUtc(date)

class RegisterIncomeUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: TransactionRepository
) {
    suspend operator fun invoke(
        departmentId: String,
        fundId: String,
        categoryId: String?,
        date: LocalDate,
        description: String,
        amountInput: String,
        receiptNumber: String?,
        observations: String?,
        receipts: List<ReceiptDraft>
    ): Result<Transaction> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.REGISTRAR_INGRESOS)
        actor.requireActiveDepartment(departmentId)
        val amount = parseAmount(amountInput)
        repository.registerIncome(
            actorUserId = actor.userId,
            churchId = actor.churchId,
            departmentId = departmentId,
            fundId = fundId,
            categoryId = categoryId,
            date = accountingDate(date),
            description = description.trim(),
            amountCents = amount,
            receiptNumber = receiptNumber,
            observations = observations,
            receipts = receipts
        )
    }
}

class RegisterExpenseUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: TransactionRepository
) {
    suspend operator fun invoke(
        departmentId: String,
        fundId: String,
        categoryId: String?,
        date: LocalDate,
        description: String,
        amountInput: String,
        beneficiary: String?,
        receiptNumber: String?,
        observations: String?,
        authorizeOverspend: Boolean,
        overspendJustification: String?,
        receipts: List<ReceiptDraft>
    ): Result<Transaction> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.REGISTRAR_EGRESOS)
        actor.requireActiveDepartment(departmentId)
        val amount = parseAmount(amountInput)
        var authorizerId: String? = null
        if (authorizeOverspend) {
            actor.require(PermissionCode.AUTORIZAR_SOBREGIRO)
            authorizerId = actor.userId
        }
        repository.registerExpense(
            actorUserId = actor.userId,
            churchId = actor.churchId,
            departmentId = departmentId,
            fundId = fundId,
            categoryId = categoryId,
            date = accountingDate(date),
            description = description.trim(),
            amountCents = amount,
            beneficiary = beneficiary,
            receiptNumber = receiptNumber,
            observations = observations,
            overspendAuthorizedById = authorizerId,
            overspendJustification = overspendJustification,
            receipts = receipts
        )
    }
}

class RegisterTransferUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: TransactionRepository,
    private val fundRepository: FundRepository
) {
    suspend operator fun invoke(
        sourceFundId: String,
        destinationFundId: String,
        date: LocalDate,
        amountInput: String,
        description: String,
        observations: String?
    ): Result<Transaction> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        if (sourceFundId == destinationFundId) throw AppException("El fondo de origen y el de destino deben ser diferentes.")
        val source = fundRepository.getFund(sourceFundId) ?: throw AppException("El fondo de origen no existe.")
        val destination = fundRepository.getFund(destinationFundId) ?: throw AppException("El fondo de destino no existe.")
        if (source.churchId != actor.churchId || destination.churchId != actor.churchId) {
            throw AppException("Los fondos seleccionados no pertenecen a su iglesia.")
        }
        actor.requireActiveDepartment(source.departmentId)
        actor.requireActiveDepartment(destination.departmentId)
        val amount = parseAmount(amountInput)
        repository.registerTransfer(
            actorUserId = actor.userId,
            churchId = actor.churchId,
            sourceFundId = sourceFundId,
            destinationFundId = destinationFundId,
            date = accountingDate(date),
            amountCents = amount,
            description = description.trim(),
            observations = observations
        )
    }
}

class CorrectTransactionUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: TransactionRepository,
    private val fundRepository: FundRepository
) {
    suspend operator fun invoke(
        originalId: String,
        fundId: String,
        categoryId: String?,
        date: LocalDate,
        description: String,
        amountInput: String,
        beneficiary: String?,
        receiptNumber: String?,
        observations: String?,
        authorizeOverspend: Boolean,
        overspendJustification: String?,
        reason: String,
        newReceipts: List<ReceiptDraft>,
        keepExistingReceipts: Boolean
    ): Result<Transaction> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.CORREGIR_MOVIMIENTOS)
        val original = repository.getTransaction(originalId) ?: throw AppException("El movimiento original no existe.")
        if (original.churchId != actor.churchId) throw AppException("El movimiento no pertenece a su iglesia.")
        actor.requireActiveDepartment(original.departmentId)
        val fund = fundRepository.getFund(fundId) ?: throw AppException("El fondo seleccionado no existe.")
        if (fund.churchId != actor.churchId) throw AppException("El fondo no pertenece a su iglesia.")
        actor.requireActiveDepartment(fund.departmentId)
        val amount = parseAmount(amountInput)
        if (reason.trim().length < 5) throw AppException("Indique el motivo de la corrección (mínimo 5 caracteres).")
        var authorizerId: String? = null
        if (authorizeOverspend) {
            actor.require(PermissionCode.AUTORIZAR_SOBREGIRO)
            authorizerId = actor.userId
        }
        repository.correctTransaction(
            actorUserId = actor.userId,
            originalId = originalId,
            fundId = fundId,
            categoryId = categoryId,
            date = accountingDate(date),
            description = description.trim(),
            amountCents = amount,
            beneficiary = beneficiary,
            receiptNumber = receiptNumber,
            observations = observations,
            overspendAuthorizedById = authorizerId,
            overspendJustification = overspendJustification,
            reason = reason.trim(),
            newReceipts = newReceipts,
            keepExistingReceipts = keepExistingReceipts
        )
    }
}

class ReverseTransactionUseCase @Inject constructor(
    private val session: SessionRepository,
    private val repository: TransactionRepository
) {
    suspend operator fun invoke(transactionId: String, reason: String): Result<Transaction> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ANULAR_MOVIMIENTOS)
        val original = repository.getTransaction(transactionId) ?: throw AppException("El movimiento no existe.")
        if (original.churchId != actor.churchId) throw AppException("El movimiento no pertenece a su iglesia.")
        actor.requireActiveDepartment(original.departmentId)
        if (reason.trim().length < 5) throw AppException("Indique el motivo de la anulación (mínimo 5 caracteres).")
        repository.reverseTransaction(actor.userId, transactionId, reason.trim())
    }
}
