package com.finanzasiglesia.data.repositories

import androidx.room.withTransaction
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.CategoryDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.FundDao
import com.finanzasiglesia.data.dao.PeriodDao
import com.finanzasiglesia.data.dao.ReceiptDao
import com.finanzasiglesia.data.dao.TransactionDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.entities.ReceiptEntity
import com.finanzasiglesia.data.entities.TransactionEntity
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.PeriodStatus
import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.domain.security.ReceiptStorage
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransactionRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val transactionDao: TransactionDao,
    private val accountDao: AuthDao,
    private val departmentDao: DepartmentDao,
    private val fundDao: FundDao,
    private val categoryDao: CategoryDao,
    private val periodDao: PeriodDao,
    private val receiptDao: ReceiptDao,
    private val receiptStorage: ReceiptStorage,
    private val auditWriter: AuditWriter,
    private val json: Json,
    private val prefs: com.finanzasiglesia.data.security.AppPreferences
) : TransactionRepository {

    override fun observeTransactions(churchId: String): Flow<List<Transaction>> =
        transactionDao.observeByChurch(churchId).map { rows -> rows.map { it.toDomain() } }

    override fun observeTransaction(id: String): Flow<Transaction?> = combine(
        transactionDao.observeRowById(id),
        receiptDao.observeByTransaction(id)
    ) { row, receipts ->
        row?.toDomain(receipts.map { it.toDomain() })
    }

    override fun observeReceipts(transactionId: String): Flow<List<Receipt>> =
        receiptDao.observeByTransaction(transactionId).map { list -> list.map { it.toDomain() } }

    override suspend fun getTransaction(id: String): Transaction? {
        val row = transactionDao.getRowById(id) ?: return null
        val receipts = receiptDao.getByTransaction(id).map { it.toDomain() }
        return row.toDomain(receipts)
    }

    override suspend fun getTransactionsBetween(churchId: String, startDate: Long, endDate: Long): List<Transaction> =
        transactionDao.getRowsBetween(churchId, startDate, endDate).map { it.toDomain() }

    override suspend fun getReceipts(transactionId: String): List<Receipt> =
        receiptDao.getByTransaction(transactionId).map { it.toDomain() }

    override suspend fun registerIncome(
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
    ): Transaction {
        validateCommon(description, amountCents)
        val created = mutableListOf<Receipt>()
        var newId = ""
        try {
            db.withTransaction {
                val fund = requireActiveFund(fundId, churchId)
                if (fund.fund.departmentId != departmentId) {
                    throw AppException("El fondo seleccionado no pertenece al departamento indicado.")
                }
                requireOpenPeriod(churchId, date)
                validateCategory(churchId, categoryId, TransactionType.INGRESO)
                validateDrafts(receipts)
                val now = System.currentTimeMillis()
                newId = UUID.randomUUID().toString()
                val number = nextMovementNumber(churchId, date, TransactionType.INGRESO)
                val entity = TransactionEntity(
                    id = newId, churchId = churchId, departmentId = departmentId, fundId = fundId,
                    categoryId = categoryId, movementNumber = number, type = TransactionType.INGRESO.name,
                    status = TransactionStatus.CONFIRMADO.name, date = date, description = description.trim(),
                    amountCents = amountCents, beneficiary = null, responsibleUserId = actorUserId,
                    receiptNumber = receiptNumber?.trim()?.takeIf { it.isNotBlank() }, observations = observations?.trim()?.takeIf { it.isNotBlank() },
                    overspendAuthorizedBy = null, overspendJustification = null, transferGroupId = null,
                    replacesTransactionId = null, supersededByTransactionId = null,
                    createdAt = now, updatedAt = now, updatedBy = actorUserId
                )
                transactionDao.insert(entity)
                saveDraftReceipts(receipts, churchId, newId, now, created)
                auditWriter.log(
                    churchId = churchId, userId = actorUserId, departmentId = departmentId,
                    action = "REGISTRAR_INGRESO", entityType = "MOVIMIENTO", entityId = newId,
                    afterJson = json.encodeAudit(entity), now = now
                )
            }
        } catch (t: Throwable) {
            cleanupFiles(created)
            throw t
        }
        return getTransaction(newId) ?: throw AppException("No se pudo cargar el ingreso registrado.")
    }

    override suspend fun registerExpense(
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
    ): Transaction {
        validateCommon(description, amountCents)
        val created = mutableListOf<Receipt>()
        var newId = ""
        try {
            db.withTransaction {
                val fund = requireActiveFund(fundId, churchId)
                if (fund.fund.departmentId != departmentId) {
                    throw AppException("El fondo seleccionado no pertenece al departamento indicado.")
                }
                requireOpenPeriod(churchId, date)
                validateCategory(churchId, categoryId, TransactionType.EGRESO)
                validateDrafts(receipts)
                val needsAuthorization = amountCents > fund.balanceCents
                val auth = resolveOverspendAuthorization(
                    needsAuthorization = needsAuthorization,
                    availableCents = fund.balanceCents,
                    amountCents = amountCents,
                    fundName = fund.fund.name,
                    churchId = churchId,
                    overspendAuthorizedById = overspendAuthorizedById,
                    overspendJustification = overspendJustification
                )
                val now = System.currentTimeMillis()
                newId = UUID.randomUUID().toString()
                val number = nextMovementNumber(churchId, date, TransactionType.EGRESO)
                val entity = TransactionEntity(
                    id = newId, churchId = churchId, departmentId = departmentId, fundId = fundId,
                    categoryId = categoryId, movementNumber = number, type = TransactionType.EGRESO.name,
                    status = TransactionStatus.CONFIRMADO.name, date = date, description = description.trim(),
                    amountCents = amountCents, beneficiary = beneficiary?.trim()?.takeIf { it.isNotBlank() },
                    responsibleUserId = actorUserId, receiptNumber = receiptNumber?.trim()?.takeIf { it.isNotBlank() },
                    observations = observations?.trim()?.takeIf { it.isNotBlank() },
                    overspendAuthorizedBy = auth?.first, overspendJustification = auth?.second,
                    transferGroupId = null, replacesTransactionId = null, supersededByTransactionId = null,
                    createdAt = now, updatedAt = now, updatedBy = actorUserId
                )
                transactionDao.insert(entity)
                saveDraftReceipts(receipts, churchId, newId, now, created)
                auditWriter.log(
                    churchId = churchId, userId = actorUserId, departmentId = departmentId,
                    action = "REGISTRAR_EGRESO", entityType = "MOVIMIENTO", entityId = newId,
                    afterJson = json.encodeAudit(entity),
                    reason = auth?.second, now = now
                )
            }
        } catch (t: Throwable) {
            cleanupFiles(created)
            throw t
        }
        return getTransaction(newId) ?: throw AppException("No se pudo cargar el egreso registrado.")
    }

    override suspend fun registerTransfer(
        actorUserId: String,
        churchId: String,
        sourceFundId: String,
        destinationFundId: String,
        date: Long,
        amountCents: Long,
        description: String,
        observations: String?
    ): Transaction {
        if (description.trim().length < 3) throw AppException("La descripción de la transferencia debe tener al menos 3 caracteres.")
        if (amountCents <= 0) throw AppException("El monto debe ser mayor que cero.")
        if (sourceFundId == destinationFundId) throw AppException("El fondo de origen y el fondo de destino deben ser diferentes.")
        val now = System.currentTimeMillis()
        val transferGroupId = UUID.randomUUID().toString()
        val sourceId = UUID.randomUUID().toString()
        try {
            db.withTransaction {
                val source = requireActiveFund(sourceFundId, churchId)
                val destination = requireActiveFund(destinationFundId, churchId)
                requireOpenPeriod(churchId, date)
                if (amountCents > source.balanceCents) {
                    throw AppException(
                        "Saldo insuficiente en \"${source.fund.name}\": disponible ${Money.format(source.balanceCents)}, " +
                            "se intentó transferir ${Money.format(amountCents)}."
                    )
                }
                val number = nextMovementNumber(churchId, date, TransactionType.TRANSFERENCIA_SALIDA)
                val cleanDescription = description.trim()
                val cleanObservations = observations?.trim()?.takeIf { it.isNotBlank() }
                val outEntity = TransactionEntity(
                    id = sourceId, churchId = churchId, departmentId = source.fund.departmentId,
                    fundId = sourceFundId, categoryId = null, movementNumber = number,
                    type = TransactionType.TRANSFERENCIA_SALIDA.name, status = TransactionStatus.CONFIRMADO.name,
                    date = date, description = cleanDescription, amountCents = amountCents, beneficiary = null,
                    responsibleUserId = actorUserId, receiptNumber = null, observations = cleanObservations,
                    overspendAuthorizedBy = null, overspendJustification = null, transferGroupId = transferGroupId,
                    replacesTransactionId = null, supersededByTransactionId = null,
                    createdAt = now, updatedAt = now, updatedBy = actorUserId
                )
                val inEntity = outEntity.copy(
                    id = UUID.randomUUID().toString(), departmentId = destination.fund.departmentId,
                    fundId = destinationFundId, type = TransactionType.TRANSFERENCIA_ENTRADA.name
                )
                transactionDao.insert(outEntity)
                transactionDao.insert(inEntity)
                auditWriter.log(
                    churchId = churchId, userId = actorUserId, departmentId = outEntity.departmentId,
                    action = "TRANSFERENCIA_ENVIADA", entityType = "MOVIMIENTO", entityId = outEntity.id,
                    afterJson = json.encodeAudit(outEntity), now = now
                )
                auditWriter.log(
                    churchId = churchId, userId = actorUserId, departmentId = inEntity.departmentId,
                    action = "TRANSFERENCIA_RECIBIDA", entityType = "MOVIMIENTO", entityId = inEntity.id,
                    afterJson = json.encodeAudit(inEntity), now = now
                )
            }
        } catch (t: Throwable) {
            cleanupFiles(emptyList())
            throw t
        }
        return getTransaction(sourceId) ?: throw AppException("No se pudo cargar la transferencia registrada.")
    }

    override suspend fun correctTransaction(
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
    ): Transaction {
        validateCommon(description, amountCents)
        val cleanReason = reason.trim()
        if (cleanReason.length < 5) throw AppException("Indique el motivo de la corrección (mínimo 5 caracteres).")
        val created = mutableListOf<Receipt>()
        var newId = ""
        try {
            db.withTransaction {
                val original = transactionDao.getEntityById(originalId) ?: throw AppException("Movimiento no encontrado.")
                if (original.status != TransactionStatus.CONFIRMADO.name) {
                    throw AppException("Solo se pueden corregir movimientos confirmados. Este movimiento está ${TransactionStatus.from(original.status).label.lowercase()}.")
                }
                if (TransactionType.from(original.type).isTransfer) {
                    throw AppException("Las transferencias no se corrigen directamente. Anule la transferencia y registre una nueva.")
                }
                val originalType = TransactionType.from(original.type)
                val newFund = requireActiveFund(fundId, original.churchId)
                requireOpenPeriod(original.churchId, date)
                validateCategory(original.churchId, categoryId, originalType)
                validateDrafts(newReceipts)

                val oldFundBefore = fundDao.getBalanceById(original.fundId)
                    ?: throw AppException("No se encontró el fondo original.")

                var effectiveOverspendAuth: Pair<String, String>? = null
                if (originalType == TransactionType.INGRESO) {
                    val resultingOldFund = if (original.fundId == fundId) {
                        oldFundBefore.balanceCents - original.amountCents + amountCents
                    } else {
                        oldFundBefore.balanceCents - original.amountCents
                    }
                    if (resultingOldFund < 0) {
                        throw AppException(
                            "La corrección dejaría el fondo \"${oldFundBefore.fund.name}\" con saldo negativo " +
                                "(${Money.format(resultingOldFund)}). Ajuste primero los egresos o registre el ajuste en otro fondo."
                        )
                    }
                } else {
                    val availableForNewExpense = newFund.balanceCents +
                        if (original.fundId == fundId) original.amountCents else 0L
                    effectiveOverspendAuth = resolveOverspendAuthorization(
                        needsAuthorization = amountCents > availableForNewExpense,
                        availableCents = availableForNewExpense,
                        amountCents = amountCents,
                        fundName = newFund.fund.name,
                        churchId = original.churchId,
                        overspendAuthorizedById = overspendAuthorizedById,
                        overspendJustification = overspendJustification
                    )
                }

                val now = System.currentTimeMillis()
                newId = UUID.randomUUID().toString()
                val correctionCount = transactionDao.countCorrections(original.churchId, original.movementNumber)
                val newNumber = "${original.movementNumber}-C${correctionCount + 1}"
                val replacement = TransactionEntity(
                    id = newId, churchId = original.churchId, departmentId = newFund.fund.departmentId,
                    fundId = fundId, categoryId = categoryId, movementNumber = newNumber,
                    type = originalType.name, status = TransactionStatus.CONFIRMADO.name, date = date,
                    description = description.trim(), amountCents = amountCents,
                    beneficiary = if (originalType == TransactionType.EGRESO) beneficiary?.trim()?.takeIf { it.isNotBlank() } else null,
                    responsibleUserId = actorUserId,
                    receiptNumber = receiptNumber?.trim()?.takeIf { it.isNotBlank() },
                    observations = observations?.trim()?.takeIf { it.isNotBlank() },
                    overspendAuthorizedBy = effectiveOverspendAuth?.first,
                    overspendJustification = effectiveOverspendAuth?.second,
                    transferGroupId = null, replacesTransactionId = original.id, supersededByTransactionId = null,
                    createdAt = now, updatedAt = now, updatedBy = actorUserId
                )
                val updatedOriginal = original.copy(
                    status = TransactionStatus.CORREGIDO.name,
                    supersededByTransactionId = newId,
                    updatedAt = now,
                    updatedBy = actorUserId
                )
                transactionDao.insert(replacement)
                transactionDao.update(updatedOriginal)

                if (keepExistingReceipts) {
                    receiptDao.getByTransaction(original.id).forEach { oldReceiptEntity ->
                        val copied = receiptStorage.copyToTransaction(oldReceiptEntity.toDomain(), newId, now)
                        created += copied
                        receiptDao.insert(copied.toEntity())
                    }
                }
                saveDraftReceipts(newReceipts, original.churchId, newId, now, created)

                auditWriter.log(
                    churchId = original.churchId, userId = actorUserId, departmentId = replacement.departmentId,
                    action = "CORREGIR_MOVIMIENTO", entityType = "MOVIMIENTO", entityId = original.id,
                    beforeJson = json.encodeAudit(original), afterJson = json.encodeAudit(replacement),
                    reason = cleanReason, now = now
                )
            }
        } catch (t: Throwable) {
            cleanupFiles(created)
            throw t
        }
        return getTransaction(newId) ?: throw AppException("No se pudo cargar el movimiento corregido.")
    }

    override suspend fun reverseTransaction(actorUserId: String, transactionId: String, reason: String): Transaction {
        val cleanReason = reason.trim()
        if (cleanReason.length < 5) throw AppException("Indique el motivo de la anulación (mínimo 5 caracteres).")
        db.withTransaction {
            val original = transactionDao.getEntityById(transactionId) ?: throw AppException("Movimiento no encontrado.")
            if (original.status != TransactionStatus.CONFIRMADO.name) {
                throw AppException("Solo se pueden anular movimientos confirmados. Este movimiento está ${TransactionStatus.from(original.status).label.lowercase()}.")
            }
            val type = TransactionType.from(original.type)
            val now = System.currentTimeMillis()
            if (type.isTransfer) {
                val group = transactionDao.getByTransferGroup(original.transferGroupId ?: "")
                if (group.size != 2 || group.any { it.status != TransactionStatus.CONFIRMADO.name }) {
                    throw AppException("La transferencia ya no está completa o ya fue anulada.")
                }
                val incoming = group.first { TransactionType.from(it.type) == TransactionType.TRANSFERENCIA_ENTRADA }
                val destinationBalance = fundDao.getBalanceById(incoming.fundId)?.balanceCents
                    ?: throw AppException("No se encontró el fondo de destino de la transferencia.")
                if (destinationBalance - incoming.amountCents < 0) {
                    throw AppException(
                        "No se puede anular la transferencia: el fondo de destino quedaría con saldo negativo. " +
                            "Primero deben ajustarse los egresos realizados con esos fondos."
                    )
                }
                group.forEach { leg ->
                    val updated = leg.copy(status = TransactionStatus.ANULADO.name, updatedAt = now, updatedBy = actorUserId)
                    transactionDao.update(updated)
                    auditWriter.log(
                        churchId = leg.churchId, userId = actorUserId, departmentId = leg.departmentId,
                        action = "ANULAR_TRANSFERENCIA", entityType = "MOVIMIENTO", entityId = leg.id,
                        beforeJson = json.encodeAudit(leg), afterJson = json.encodeAudit(updated),
                        reason = cleanReason, now = now
                    )
                }
            } else {
                if (type == TransactionType.INGRESO) {
                    val fund = fundDao.getBalanceById(original.fundId)
                        ?: throw AppException("No se encontró el fondo del ingreso.")
                    if (fund.balanceCents - original.amountCents < 0) {
                        throw AppException(
                            "No se puede anular el ingreso: el fondo \"${fund.fund.name}\" quedaría con saldo negativo " +
                                "(${Money.format(fund.balanceCents - original.amountCents)}). Ajuste primero los egresos relacionados."
                        )
                    }
                }
                val updated = original.copy(status = TransactionStatus.ANULADO.name, updatedAt = now, updatedBy = actorUserId)
                transactionDao.update(updated)
                auditWriter.log(
                    churchId = original.churchId, userId = actorUserId, departmentId = original.departmentId,
                    action = "ANULAR_MOVIMIENTO", entityType = "MOVIMIENTO", entityId = original.id,
                    beforeJson = json.encodeAudit(original), afterJson = json.encodeAudit(updated),
                    reason = cleanReason, now = now
                )
            }
        }
        return getTransaction(transactionId) ?: throw AppException("No se pudo cargar el movimiento anulado.")
    }

    // ---------- Auxiliares (siempre dentro de una transacción Room) ----------

    private fun validateCommon(description: String, amountCents: Long) {
        if (description.trim().length < 3) throw AppException("La descripción debe tener al menos 3 caracteres.")
        if (amountCents <= 0) throw AppException("El monto debe ser mayor que cero.")
    }

    private fun validateDrafts(drafts: List<ReceiptDraft>) {
        if (drafts.size > 3) throw AppException("Puede adjuntar como máximo 3 comprobantes por movimiento.")
        drafts.forEach { draft ->
            if (draft.bytes.isEmpty()) throw AppException("El comprobante \"${draft.fileName}\" está vacío.")
        }
    }

    private suspend fun requireActiveFund(fundId: String, churchId: String) = run {
        val fund = fundDao.getBalanceById(fundId) ?: throw AppException("Fondo no encontrado.")
        if (fund.fund.churchId != churchId) throw AppException("El fondo no pertenece a la iglesia de la sesión.")
        if (fund.fund.status != FundStatus.ACTIVO.name) throw AppException("El fondo \"${fund.fund.name}\" está inactivo.")
        val department = departmentDao.getById(fund.fund.departmentId)
            ?: throw AppException("El departamento del fondo no existe.")
        if (department.churchId != churchId) throw AppException("El departamento del fondo no pertenece a la iglesia.")
        if (department.status != "ACTIVO") throw AppException("El departamento \"${department.name}\" está inactivo.")
        fund
    }

    private suspend fun requireOpenPeriod(churchId: String, date: Long) {
        val open = periodDao.getOpenPeriodForDate(churchId, date)
        if (open != null) return
        val covering = periodDao.getByChurch(churchId).firstOrNull { it.startDate <= date && it.endDate >= date }
        if (covering != null && covering.status == PeriodStatus.CERRADO.name) {
            throw AppException("La fecha seleccionada pertenece al período cerrado \"${covering.name}\". Seleccione otra fecha o reabra el período.")
        }
        throw AppException("No existe un período financiero abierto que cubra la fecha seleccionada. Revise los períodos en Configuración.")
    }

    private suspend fun validateCategory(churchId: String, categoryId: String?, expected: TransactionType) {
        if (categoryId.isNullOrBlank()) throw AppException("Seleccione una categoría para el movimiento.")
        val category = categoryDao.getById(categoryId) ?: throw AppException("La categoría seleccionada no existe.")
        if (category.churchId != churchId) throw AppException("La categoría no pertenece a su iglesia.")
        if (!category.active) throw AppException("La categoría \"${category.name}\" está inactiva.")
        if (category.type != expected.name) {
            throw AppException("La categoría \"${category.name}\" no corresponde al tipo de movimiento seleccionado.")
        }
    }

    private suspend fun resolveOverspendAuthorization(
        needsAuthorization: Boolean,
        availableCents: Long,
        amountCents: Long,
        fundName: String,
        churchId: String,
        overspendAuthorizedById: String?,
        overspendJustification: String?
    ): Pair<String, String>? {
        if (!needsAuthorization) return null
        val justification = overspendJustification?.trim().orEmpty()
        val authorizerId = overspendAuthorizedById
        if (authorizerId.isNullOrBlank() || justification.length < 10) {
            throw AppException(
                "Saldo insuficiente en \"$fundName\": disponible ${Money.format(availableCents)}, " +
                    "monto ${Money.format(amountCents)}. Se requiere autorización especial del administrador y una justificación (mínimo 10 caracteres)."
            )
        }
        val authorizer = accountDao.getUserById(authorizerId)
            ?: throw AppException("El autorizador del sobregiro no existe.")
        if (authorizer.churchId != churchId || authorizer.roleId != UserRole.ADMIN_GENERAL.name || authorizer.status != "ACTIVO") {
            throw AppException("El sobregiro solo puede ser autorizado por un administrador general activo de la iglesia.")
        }
        return authorizerId to justification
    }

    private suspend fun nextMovementNumber(churchId: String, date: Long, type: TransactionType): String {
        val prefix = when (type) {
            TransactionType.INGRESO -> "ING"
            TransactionType.EGRESO -> "EGR"
            else -> "TRF"
        }
        val year = DateUtils.toLocalDate(date).year
        val counter = transactionDao.getCounter(churchId, year, prefix)
        val next = (counter?.lastValue ?: 0) + 1
        transactionDao.upsertCounter(
            com.finanzasiglesia.data.entities.MovementCounterEntity(churchId, year, prefix, next)
        )
        // El código corto del dispositivo evita colisiones de numeración cuando dos teléfonos
        // registran movimientos sin conexión antes de sincronizarse.
        val deviceCode = prefs.getOrCreateDeviceId().replace("-", "").take(4).uppercase(Locale.US)
            .ifBlank { "LOCL" }
        return String.format(Locale.US, "%s-%d-%s-%06d", prefix, year, deviceCode, next)
    }

    private suspend fun saveDraftReceipts(
        drafts: List<ReceiptDraft>,
        churchId: String,
        transactionId: String,
        now: Long,
        created: MutableList<Receipt>
    ) {
        drafts.forEach { draft ->
            val receiptId = UUID.randomUUID().toString()
            val receipt = receiptStorage.save(receiptId, churchId, transactionId, draft, now)
            created += receipt
            receiptDao.insert(receipt.toEntity())
        }
    }

    private fun cleanupFiles(created: List<Receipt>) {
        created.forEach { receipt -> runCatching { receiptStorage.delete(receipt) } }
    }

    private fun Receipt.toEntity(): ReceiptEntity = ReceiptEntity(
        id = id, churchId = churchId, transactionId = transactionId, fileName = fileName,
        mimeType = mimeType, storedPath = storedPath, sizeBytes = sizeBytes, sha256 = sha256,
        createdAt = createdAt, updatedAt = createdAt
    )
}
