package com.finanzasiglesia.data.synchronization

import androidx.room.withTransaction
import com.finanzasiglesia.data.dao.AuditDao
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.CategoryDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.FundDao
import com.finanzasiglesia.data.dao.PeriodDao
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.dao.ReceiptDao
import com.finanzasiglesia.data.dao.SyncDao
import com.finanzasiglesia.data.dao.TransactionDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.entities.AccountingPeriodEntity
import com.finanzasiglesia.data.entities.AuditLogEntity
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.FundEntity
import com.finanzasiglesia.data.entities.ReceiptEntity
import com.finanzasiglesia.data.entities.SyncConflictEntity
import com.finanzasiglesia.data.entities.SyncStateEntity
import com.finanzasiglesia.data.entities.SynchronizationRecordEntity
import com.finanzasiglesia.data.entities.TransactionCategoryEntity
import com.finanzasiglesia.data.entities.TransactionEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.data.entities.UserPermissionEntity
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.SyncConflictStatus
import com.finanzasiglesia.domain.model.SyncDirection
import com.finanzasiglesia.domain.model.SyncStatus
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.data.repositories.toDomain
import com.finanzasiglesia.domain.security.ReceiptStorage
import com.finanzasiglesia.util.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Núcleo de sincronización local. Independiente del transporte:
 * construye la "foto" local de la iglesia, mezcla una foto remota y resuelve conflictos.
 */
@Singleton
class SyncEngine @Inject constructor(
    private val db: AppDatabase,
    private val churchDao: ChurchDao,
    private val authDao: AuthDao,
    private val permissionDao: PermissionDao,
    private val departmentDao: DepartmentDao,
    private val memberDao: DepartmentMemberDao,
    private val fundDao: FundDao,
    private val categoryDao: CategoryDao,
    private val periodDao: PeriodDao,
    private val transactionDao: TransactionDao,
    private val receiptDao: ReceiptDao,
    private val auditDao: AuditDao,
    private val syncDao: SyncDao,
    private val receiptStorage: ReceiptStorage,
    private val json: Json
) {

    suspend fun buildLocalEnvelope(churchId: String, deviceId: String, deviceName: String): SyncEnvelope {
        val records = collectLocalRecords(churchId).values.sortedBy { it.key }
        return SyncEnvelope(
            protocolVersion = Constants.SYNC_PROTOCOL_VERSION,
            churchId = churchId,
            deviceId = deviceId,
            deviceName = deviceName,
            sentAt = System.currentTimeMillis(),
            records = records
        )
    }

    /** Construye todos los registros sincronizables de una iglesia, indexados por tipo|id. */
    suspend fun collectLocalRecords(churchId: String): Map<String, SyncRecord> {
        val out = LinkedHashMap<String, SyncRecord>()

        fun put(record: SyncRecord) {
            out[record.key] = record
        }

        churchDao.getById(churchId)?.let { church ->
            put(makeRecord(SyncEntityType.CHURCH, church.id, church.updatedAt, json.encodeToString(church)))
        }

        authDao.getUsersByChurch(churchId).forEach { user ->
            val payload = UserSyncPayload(user, permissionDao.getCodesForUser(user.id).sorted())
            put(makeRecord(SyncEntityType.USER, user.id, user.updatedAt, json.encodeToString(payload)))
        }

        departmentDao.getRowsByChurch(churchId).forEach { row ->
            val members = memberDao.getByDepartment(row.department.id).sortedBy { it.id }
            val payload = DepartmentSyncPayload(row.department, members)
            put(makeRecord(SyncEntityType.DEPARTMENT, row.department.id, row.department.updatedAt, json.encodeToString(payload)))
        }

        fundDao.getEntitiesByChurch(churchId).forEach { fund ->
            put(makeRecord(SyncEntityType.FUND, fund.id, fund.updatedAt, json.encodeToString(fund)))
        }

        categoryDao.getByChurch(churchId).forEach { category ->
            put(makeRecord(SyncEntityType.CATEGORY, category.id, category.updatedAt, json.encodeToString(category)))
        }

        periodDao.getByChurch(churchId).forEach { period ->
            put(makeRecord(SyncEntityType.PERIOD, period.id, period.updatedAt, json.encodeToString(period)))
        }

        transactionDao.getAllByChurch(churchId).forEach { transaction ->
            put(makeRecord(SyncEntityType.TRANSACTION, transaction.id, transaction.updatedAt, json.encodeToString(transaction)))
        }

        receiptDao.getByChurch(churchId).forEach { receipt ->
            val bytes = receiptStorage.readBytes(receipt.toDomainEntity()) ?: return@forEach
            val payload = ReceiptSyncPayload(receipt, Base64.getEncoder().encodeToString(bytes))
            put(makeRecord(SyncEntityType.RECEIPT, receipt.id, receipt.updatedAt, json.encodeToString(payload)))
        }

        auditDao.getByChurch(churchId).forEach { log ->
            put(makeRecord(SyncEntityType.AUDIT_LOG, log.id, log.createdAt, json.encodeToString(log)))
        }

        return out
    }

    private fun makeRecord(type: String, id: String, updatedAt: Long, payload: String): SyncRecord =
        SyncRecord(entityType = type, entityId = id, updatedAt = updatedAt, hash = sha256Hex(payload), payload = payload)

    /**
     * Mezcla una foto remota con los datos locales y devuelve la foto resultante que se enviará de vuelta.
     * Nunca sobrescribe un cambio local en conflicto: lo registra en sync_conflicts.
     */
    suspend fun mergeIncoming(
        churchId: String,
        localDeviceId: String,
        localDeviceName: String,
        incoming: SyncEnvelope
    ): MergeOutcome {
        if (incoming.protocolVersion != Constants.SYNC_PROTOCOL_VERSION) {
            throw AppException("La versión del protocolo de sincronización no es compatible.")
        }
        if (incoming.churchId != churchId) {
            throw AppException("La iglesia del dispositivo remoto no coincide con la iglesia de la sesión.")
        }

        val now = System.currentTimeMillis()
        val local = LinkedHashMap(collectLocalRecords(churchId))
        val states = syncDao.getStatesForChurch(churchId).associate { recordKey(it.entityType, it.entityId) to it.lastSyncedHash }
        val openConflicts = syncDao.getConflicts(churchId)
            .filter { it.status == SyncConflictStatus.PENDIENTE.name }
            .associate { recordKey(it.entityType, it.entityId) to OpenConflict(it.id, it.remoteJson) }

        val plan = MergePlanner.plan(local, states, incoming.records, openConflicts)

        val order = SyncEntityType.APPLY_ORDER.withIndex().associate { it.value to it.index }
        val orderedApply = plan.applyRemote.sortedBy { order[it.entityType] ?: Int.MAX_VALUE }
        val succeededKeys = HashSet<String>()
        val appliedKeys = plan.applyRemote.map { it.key }.toSet()

        for (record in orderedApply) {
            val ok = try {
                applyRemoteRecord(churchId, record)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (ok) {
                succeededKeys += record.key
                local[record.key] = record
            }
        }

        val statesToWrite = plan.statesToSet.filter { it.key !in appliedKeys || it.key in succeededKeys }
        var conflictsTouched = 0

        db.withTransaction {
            statesToWrite.forEach { r ->
                syncDao.upsertState(
                    SyncStateEntity(
                        churchId = churchId,
                        entityType = r.entityType,
                        entityId = r.entityId,
                        lastSyncedAt = now,
                        lastSyncedHash = r.hash
                    )
                )
            }
            plan.conflictsToCreate.forEach { r ->
                val localRecord = local[r.key]
                syncDao.insertConflict(
                    SyncConflictEntity(
                        id = UUID.randomUUID().toString(),
                        churchId = churchId,
                        entityType = r.entityType,
                        entityId = r.entityId,
                        localUpdatedAt = localRecord?.updatedAt ?: 0L,
                        remoteUpdatedAt = r.updatedAt,
                        localJson = localRecord?.payload.orEmpty(),
                        remoteJson = r.payload,
                        status = SyncConflictStatus.PENDIENTE.name,
                        createdAt = now,
                        resolvedAt = null,
                        resolvedBy = null,
                        resolutionNote = null
                    )
                )
                conflictsTouched++
            }
            plan.conflictsToUpdate.forEach { (conflictId, r) ->
                val existing = syncDao.getConflict(conflictId)
                if (existing != null) {
                    syncDao.updateConflict(existing.copy(remoteJson = r.payload, remoteUpdatedAt = r.updatedAt))
                    conflictsTouched++
                }
            }
            plan.autoResolvedConflictIds.forEach { conflictId ->
                val existing = syncDao.getConflict(conflictId)
                if (existing != null && existing.status == SyncConflictStatus.PENDIENTE.name) {
                    syncDao.updateConflict(
                        existing.copy(
                            status = SyncConflictStatus.RESUELTO_REMOTO.name,
                            resolvedAt = now,
                            resolutionNote = "Ambos dispositivos ya tienen el mismo contenido."
                        )
                    )
                }
            }
        }

        val response = SyncEnvelope(
            protocolVersion = Constants.SYNC_PROTOCOL_VERSION,
            churchId = churchId,
            deviceId = localDeviceId,
            deviceName = localDeviceName,
            sentAt = System.currentTimeMillis(),
            records = local.values.sortedBy { it.key }
        )
        return MergeOutcome(
            response = response,
            recordsReceived = incoming.records.size,
            recordsSent = response.records.size,
            conflicts = conflictsTouched,
            appliedFromRemote = succeededKeys.size
        )
    }

    private suspend fun applyRemoteRecord(churchId: String, record: SyncRecord): Boolean {
        return when (record.entityType) {
            SyncEntityType.CHURCH -> {
                val e = json.decodeFromString<ChurchEntity>(record.payload)
                if (e.id != churchId || e.id != record.entityId) return false
                churchDao.upsert(e)
                true
            }
            SyncEntityType.USER -> {
                val payload = json.decodeFromString<UserSyncPayload>(record.payload)
                if (payload.user.id != record.entityId || payload.user.churchId != churchId) return false
                db.withTransaction {
                    authDao.upsertUser(payload.user)
                    permissionDao.clearForUser(payload.user.id)
                    val rows = payload.permissions.map { UserPermissionEntity(payload.user.id, it, true) }
                    if (rows.isNotEmpty()) permissionDao.insertAll(rows)
                }
                true
            }
            SyncEntityType.DEPARTMENT -> {
                val payload = json.decodeFromString<DepartmentSyncPayload>(record.payload)
                if (payload.department.id != record.entityId || payload.department.churchId != churchId) return false
                db.withTransaction {
                    departmentDao.upsert(payload.department)
                    memberDao.deleteByDepartment(payload.department.id)
                    payload.members.forEach { member -> memberDao.upsert(member) }
                }
                true
            }
            SyncEntityType.FUND -> {
                val e = json.decodeFromString<FundEntity>(record.payload)
                if (e.id != record.entityId || e.churchId != churchId) return false
                fundDao.upsert(e)
                true
            }
            SyncEntityType.CATEGORY -> {
                val e = json.decodeFromString<TransactionCategoryEntity>(record.payload)
                if (e.id != record.entityId || e.churchId != churchId) return false
                categoryDao.upsert(e)
                true
            }
            SyncEntityType.PERIOD -> {
                val e = json.decodeFromString<AccountingPeriodEntity>(record.payload)
                if (e.id != record.entityId || e.churchId != churchId) return false
                periodDao.upsert(e)
                true
            }
            SyncEntityType.TRANSACTION -> {
                val e = json.decodeFromString<TransactionEntity>(record.payload)
                if (e.id != record.entityId || e.churchId != churchId) return false
                transactionDao.upsert(e)
                true
            }
            SyncEntityType.RECEIPT -> {
                val payload = json.decodeFromString<ReceiptSyncPayload>(record.payload)
                val meta = payload.receipt
                if (meta.id != record.entityId || meta.churchId != churchId) return false
                val bytes = Base64.getDecoder().decode(payload.contentBase64)
                if (bytes.isEmpty() || bytes.size > Constants.MAX_RECEIPT_BYTES) return false
                val saved = receiptStorage.save(
                    receiptId = meta.id,
                    churchId = meta.churchId,
                    transactionId = meta.transactionId,
                    draft = ReceiptDraft(meta.fileName, meta.mimeType, bytes),
                    now = meta.createdAt
                )
                try {
                    val entity = meta.copy(
                        storedPath = saved.storedPath,
                        sizeBytes = saved.sizeBytes,
                        sha256 = saved.sha256
                    )
                    receiptDao.upsert(entity)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    runCatching { receiptStorage.delete(saved) }
                    throw t
                }
            }
            SyncEntityType.AUDIT_LOG -> {
                val e = json.decodeFromString<AuditLogEntity>(record.payload)
                if (e.id != record.entityId || e.churchId != churchId) return false
                auditDao.upsert(e)
                true
            }
            else -> false
        }
    }

    /**
     * Resuelve un conflicto pendiente.
     *  - useRemote = true: aplica el contenido remoto y fija el hash sincronizado.
     *  - useRemote = false: conserva el contenido local y fija lastSyncedHash = hash(remoto)
     *    para que el siguiente intercambio propague la decisión como cambio local.
     */
    suspend fun resolveConflict(conflictId: String, useRemote: Boolean, resolvedByUserId: String?, resolvedByName: String?) {
        val conflict = syncDao.getConflict(conflictId) ?: throw AppException("El conflicto ya no existe.")
        if (conflict.status != SyncConflictStatus.PENDIENTE.name) {
            throw AppException("Este conflicto ya fue resuelto.")
        }
        val remoteHash = sha256Hex(conflict.remoteJson)
        val now = System.currentTimeMillis()
        if (useRemote) {
            val record = SyncRecord(
                entityType = conflict.entityType,
                entityId = conflict.entityId,
                updatedAt = conflict.remoteUpdatedAt,
                hash = remoteHash,
                payload = conflict.remoteJson
            )
            val applied = try {
                applyRemoteRecord(conflict.churchId, record)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw AppException("No se pudo aplicar la versión remota: ${e.message ?: "datos inconsistentes"}")
            }
            if (!applied) throw AppException("No se pudo aplicar la versión remota porque los datos están incompletos o dañados.")
        }
        db.withTransaction {
            syncDao.upsertState(
                SyncStateEntity(
                    churchId = conflict.churchId,
                    entityType = conflict.entityType,
                    entityId = conflict.entityId,
                    lastSyncedAt = now,
                    lastSyncedHash = remoteHash
                )
            )
            syncDao.updateConflict(
                conflict.copy(
                    status = if (useRemote) SyncConflictStatus.RESUELTO_REMOTO.name else SyncConflictStatus.RESUELTO_LOCAL.name,
                    resolvedAt = now,
                    resolvedBy = resolvedByUserId,
                    resolutionNote = if (useRemote) "Se aplicó la versión del otro dispositivo." else "Se conservó la versión local; se enviará en la próxima sincronización."
                )
            )
            auditDao.insert(
                AuditLogEntity(
                    id = UUID.randomUUID().toString(),
                    churchId = conflict.churchId,
                    userId = resolvedByUserId,
                    departmentId = null,
                    action = if (useRemote) "CONFLICTO_RESUELTO_REMOTO" else "CONFLICTO_RESUELTO_LOCAL",
                    entityType = conflict.entityType,
                    entityId = conflict.entityId,
                    beforeJson = null,
                    afterJson = conflict.remoteJson.take(8000),
                    reason = "Resolución de conflicto de sincronización${resolvedByName?.let { " por $it" }.orEmpty()}",
                    createdAt = now
                )
            )
        }
    }

    suspend fun recordSyncResult(
        churchId: String,
        deviceId: String,
        peerDeviceName: String,
        peerDeviceId: String,
        direction: SyncDirection,
        startedAt: Long,
        finishedAt: Long,
        status: SyncStatus,
        recordsSent: Int,
        recordsReceived: Int,
        conflicts: Int,
        errorMessage: String?
    ) {
        runCatching {
            syncDao.insertSyncRecord(
                SynchronizationRecordEntity(
                    id = UUID.randomUUID().toString(),
                    churchId = churchId,
                    deviceId = deviceId,
                    peerDeviceName = peerDeviceName.ifBlank { "Desconocido" },
                    peerDeviceId = peerDeviceId,
                    direction = direction.name,
                    startedAt = startedAt,
                    finishedAt = finishedAt,
                    status = status.name,
                    recordsSent = recordsSent,
                    recordsReceived = recordsReceived,
                    conflicts = conflicts,
                    errorMessage = errorMessage
                )
            )
        }
    }

    fun observeConflicts(churchId: String): Flow<List<com.finanzasiglesia.domain.model.SyncConflict>> =
        syncDao.observeConflicts(churchId).map { list -> list.map { it.toDomain() } }

    fun observeHistory(churchId: String): Flow<List<com.finanzasiglesia.domain.model.SyncRecord>> =
        syncDao.observeSyncRecords(churchId).map { list -> list.map { it.toDomain() } }

    private fun ReceiptEntity.toDomainEntity(): com.finanzasiglesia.domain.model.Receipt =
        com.finanzasiglesia.domain.model.Receipt(
            id = id, churchId = churchId, transactionId = transactionId, fileName = fileName,
            mimeType = mimeType, storedPath = storedPath, sizeBytes = sizeBytes, sha256 = sha256,
            createdAt = createdAt
        )
}
