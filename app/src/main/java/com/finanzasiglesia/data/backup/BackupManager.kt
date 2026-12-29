package com.finanzasiglesia.data.backup

import androidx.room.withTransaction
import com.finanzasiglesia.BuildConfig
import com.finanzasiglesia.data.dao.AuditDao
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.BackupDao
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
import com.finanzasiglesia.data.entities.BackupEntity
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.FundEntity
import com.finanzasiglesia.data.entities.MovementCounterEntity
import com.finanzasiglesia.data.entities.ReceiptEntity
import com.finanzasiglesia.data.entities.SyncConflictEntity
import com.finanzasiglesia.data.entities.SyncStateEntity
import com.finanzasiglesia.data.entities.SynchronizationRecordEntity
import com.finanzasiglesia.data.entities.TransactionCategoryEntity
import com.finanzasiglesia.data.entities.TransactionEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.data.entities.UserPermissionEntity
import com.finanzasiglesia.data.repositories.toDomain
import com.finanzasiglesia.data.security.BackupCipher
import com.finanzasiglesia.data.synchronization.sha256Hex
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.BackupRecord
import com.finanzasiglesia.domain.model.BackupType
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.security.ReceiptStorage
import com.finanzasiglesia.util.DateUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupReceipt(
    val metadata: ReceiptEntity,
    val contentBase64: String
)

@Serializable
data class BackupSnapshot(
    val formatVersion: Int = 1,
    val exportedAt: Long,
    val appVersion: String,
    val churches: List<ChurchEntity>,
    val users: List<UserEntity>,
    val userPermissions: List<UserPermissionEntity>,
    val departments: List<DepartmentEntity>,
    val departmentMembers: List<DepartmentMemberEntity>,
    val funds: List<FundEntity>,
    val categories: List<TransactionCategoryEntity>,
    val periods: List<AccountingPeriodEntity>,
    val transactions: List<TransactionEntity>,
    val receipts: List<BackupReceipt>,
    val auditLogs: List<AuditLogEntity>,
    val backups: List<BackupEntity>,
    val syncRecords: List<SynchronizationRecordEntity>,
    val syncConflicts: List<SyncConflictEntity>,
    val syncStates: List<SyncStateEntity>,
    val counters: List<MovementCounterEntity>
)

data class CreatedBackup(
    val fileName: String,
    val bytes: ByteArray,
    val sha256: String,
    val sizeBytes: Long,
    val exportedAt: Long,
    val churchCount: Int,
    val userCount: Int,
    val transactionCount: Int,
    val receiptCount: Int
)

data class BackupRestoreSummary(
    val churches: Int,
    val users: Int,
    val departments: Int,
    val funds: Int,
    val transactions: Int,
    val receipts: Int
)

/**
 * Respaldo completo y cifrado de todas las iglesias del dispositivo.
 * Flujo: snapshot JSON → GZIP → AES-256-GCM (clave derivada por PBKDF2 de la frase del usuario).
 * Restauración: valida y descifra → re-cifra comprobantes con la clave local → reemplaza datos en una transacción.
 */
@Singleton
class BackupManager @Inject constructor(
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
    private val backupDao: BackupDao,
    private val syncDao: SyncDao,
    private val receiptStorage: ReceiptStorage,
    private val session: SessionRepository,
    private val json: Json
) {
    fun observeBackups(): Flow<List<BackupRecord>> =
        backupDao.observeBackups().map { list -> list.map { it.toDomain() } }

    suspend fun createBackup(passphrase: CharArray, actor: UserContext): CreatedBackup {
        if (passphrase.size < 8) throw AppException("La frase de respaldo debe tener al menos 8 caracteres.")
        val now = System.currentTimeMillis()
        val receiptEntities = receiptDao.getAll()
        val backupReceipts = receiptEntities.map { entity ->
            val bytes = receiptStorage.readBytes(entity.toDomain())
                ?: throw AppException(
                    "No se pudo leer el comprobante \"${entity.fileName}\" para incluirlo en el respaldo. " +
                        "El respaldo no se generó para evitar una copia incompleta."
                )
            BackupReceipt(entity, Base64.getEncoder().encodeToString(bytes))
        }
        val snapshot = BackupSnapshot(
            exportedAt = now,
            appVersion = BuildConfig.VERSION_NAME,
            churches = churchDao.getAll(),
            users = authDao.getAllUsers(),
            userPermissions = permissionDao.getAllPermissions(),
            departments = departmentDao.getAllRows().map { it.department },
            departmentMembers = memberDao.getAll(),
            funds = fundDao.getAll(),
            categories = categoryDao.getAll(),
            periods = periodDao.getAll(),
            transactions = transactionDao.getAll(),
            receipts = backupReceipts,
            auditLogs = auditDao.getAll(),
            backups = backupDao.getBackups(),
            syncRecords = syncDao.getAllSyncRecords(),
            syncConflicts = syncDao.getAllConflicts(),
            syncStates = syncDao.getAllStates(),
            counters = transactionDao.getAllCounters()
        )
        val plainJson = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        val compressed = gzip(plainJson)
        val encrypted = BackupCipher.encrypt(compressed, passphrase)
        val stamp = DateUtils.localDateTimeNow().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val fileName = "finanzas_iglesia_respaldo_$stamp.fibk"
        return CreatedBackup(
            fileName = fileName,
            bytes = encrypted,
            sha256 = sha256Hex(encrypted),
            sizeBytes = encrypted.size.toLong(),
            exportedAt = now,
            churchCount = snapshot.churches.size,
            userCount = snapshot.users.size,
            transactionCount = snapshot.transactions.size,
            receiptCount = snapshot.receipts.size
        )
    }

    /** Registra en el historial un respaldo que ya fue escrito por la interfaz en el destino elegido. */
    suspend fun recordExportedBackup(created: CreatedBackup, actor: UserContext): BackupRecord {
        val entity = BackupEntity(
            id = UUID.randomUUID().toString(),
            churchId = actor.churchId,
            fileName = created.fileName,
            createdAt = created.exportedAt,
            createdBy = actor.userId,
            sizeBytes = created.sizeBytes,
            sha256 = created.sha256,
            encrypted = true,
            type = BackupType.EXPORTACION.name,
            status = "COMPLETADO"
        )
        backupDao.insertBackup(entity)
        return entity.toDomain()
    }

    suspend fun restoreBackup(
        encryptedBytes: ByteArray,
        passphrase: CharArray,
        restoredByUserId: String?
    ): BackupRestoreSummary {
        if (encryptedBytes.isEmpty()) throw AppException("El archivo seleccionado está vacío.")
        val compressed = BackupCipher.decrypt(encryptedBytes, passphrase)
        val plainJson = try {
            gunzip(compressed).toString(Charsets.UTF_8)
        } catch (e: Exception) {
            throw AppException("El archivo de respaldo está dañado y no se pudo descomprimir.")
        }
        val snapshot = try {
            json.decodeFromString<BackupSnapshot>(plainJson)
        } catch (e: Exception) {
            throw AppException("El contenido del respaldo no tiene el formato esperado o fue creado por una versión incompatible.")
        }
        if (snapshot.formatVersion != BACKUP_FORMAT_VERSION) {
            throw AppException("La versión del formato de respaldo (${snapshot.formatVersion}) no es compatible con esta aplicación.")
        }
        validateSnapshot(snapshot)

        // 1. Descifrar/verificar comprobantes y volver a cifrarlos con la clave del dispositivo.
        //    Los archivos con el mismo id se sobrescriben con el mismo contenido verificado, por lo que
        //    un fallo posterior en la base no deja archivos huérfanos peligrosos.
        val restoredIds = HashSet<String>()
        val receiptRows = ArrayList<ReceiptEntity>(snapshot.receipts.size)
        try {
            snapshot.receipts.forEach { backupReceipt ->
                val meta = backupReceipt.metadata
                val bytes = try {
                    Base64.getDecoder().decode(backupReceipt.contentBase64)
                } catch (e: Exception) {
                    throw AppException("El comprobante \"${meta.fileName}\" está dañado dentro del respaldo.")
                }
                val actualSha = sha256Hex(bytes)
                if (bytes.isEmpty() || bytes.size > com.finanzasiglesia.util.Constants.MAX_RECEIPT_BYTES || actualSha != meta.sha256) {
                    throw AppException("El comprobante \"${meta.fileName}\" no superó la verificación de integridad (SHA-256).")
                }
                val saved = receiptStorage.save(
                    receiptId = meta.id,
                    churchId = meta.churchId,
                    transactionId = meta.transactionId,
                    draft = ReceiptDraft(meta.fileName, meta.mimeType, bytes),
                    now = meta.createdAt
                )
                restoredIds += meta.id
                receiptRows += meta.copy(storedPath = saved.storedPath, sizeBytes = saved.sizeBytes, sha256 = saved.sha256)
            }

            // 2. Reemplazar todos los datos en una única transacción.
            val now = System.currentTimeMillis()
            db.withTransaction {
                val sqlDb = db.openHelper.writableDatabase
                AppDatabase.DATA_TABLES_IN_DELETE_ORDER.forEach { table ->
                    sqlDb.execSQL("DELETE FROM $table")
                }
                AppDatabase.seedStatics(sqlDb)

                snapshot.churches.forEach { churchDao.upsert(it) }
                snapshot.users.forEach { authDao.upsertUser(it) }
                if (snapshot.userPermissions.isNotEmpty()) permissionDao.insertAll(snapshot.userPermissions)
                snapshot.departments.forEach { departmentDao.upsert(it) }
                snapshot.departmentMembers.forEach { memberDao.upsert(it) }
                snapshot.categories.forEach { categoryDao.upsert(it) }
                snapshot.funds.forEach { fundDao.upsert(it) }
                snapshot.periods.forEach { periodDao.upsert(it) }
                snapshot.transactions.forEach { transactionDao.upsert(it) }
                receiptRows.forEach { receiptDao.upsert(it) }
                snapshot.auditLogs.forEach { auditDao.upsert(it) }
                snapshot.backups.forEach { backupDao.upsertBackup(it) }
                snapshot.syncRecords.forEach { syncDao.insertSyncRecord(it) }
                snapshot.syncConflicts.forEach { syncDao.insertConflict(it) }
                snapshot.syncStates.forEach { syncDao.upsertState(it) }
                if (snapshot.counters.isNotEmpty()) transactionDao.upsertCounters(snapshot.counters)
            }

            // 3. Limpiar archivos de comprobantes antiguos que no forman parte del respaldo restaurado.
            runCatching { receiptStorage.deleteOrphans(restoredIds) }

            // 4. Registrar la restauración y cerrar la sesión.
            runCatching {
                backupDao.insertBackup(
                    BackupEntity(
                        id = UUID.randomUUID().toString(),
                        churchId = null,
                        fileName = "Restauración de respaldo",
                        createdAt = now,
                        createdBy = restoredByUserId,
                        sizeBytes = encryptedBytes.size.toLong(),
                        sha256 = sha256Hex(encryptedBytes),
                        encrypted = true,
                        type = BackupType.RESTAURACION.name,
                        status = "COMPLETADO"
                    )
                )
            }
            session.clear()
            return BackupRestoreSummary(
                churches = snapshot.churches.size,
                users = snapshot.users.size,
                departments = snapshot.departments.size,
                funds = snapshot.funds.size,
                transactions = snapshot.transactions.size,
                receipts = snapshot.receipts.size
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppException) {
            throw e
        } catch (e: Exception) {
            throw AppException("No se pudo restaurar el respaldo: ${e.message ?: "los datos son inconsistentes"}. No se modificó la información.")
        }
    }

    private fun validateSnapshot(snapshot: BackupSnapshot) {
        val churchIds = snapshot.churches.map { it.id }.toSet()
        if (churchIds.isEmpty() && snapshot.users.isNotEmpty()) {
            throw AppException("El respaldo está inconsistente: contiene usuarios sin iglesias.")
        }
        val userIds = snapshot.users.map { it.id }.toSet()
        val deptIds = snapshot.departments.map { it.id }.toSet()
        val fundIds = snapshot.funds.map { it.id }.toSet()
        val categoryIds = snapshot.categories.map { it.id }.toSet()
        val txIds = snapshot.transactions.map { it.id }.toSet()
        fun fail(detail: String): Nothing = throw AppException("El respaldo está inconsistente: $detail")

        if (snapshot.users.any { it.churchId !in churchIds }) fail("hay usuarios que referencian iglesias inexistentes.")
        if (snapshot.departments.any { it.churchId !in churchIds }) fail("hay departamentos que referencian iglesias inexistentes.")
        if (snapshot.departments.any { (it.secretaryUserId != null && it.secretaryUserId !in userIds) || (it.treasurerUserId != null && it.treasurerUserId !in userIds) }) fail("hay departamentos con encargados inexistentes.")
        if (snapshot.funds.any { it.churchId !in churchIds || it.departmentId !in deptIds }) fail("hay fondos con referencias inválidas.")
        if (snapshot.transactions.any { it.churchId !in churchIds || it.departmentId !in deptIds || it.fundId !in fundIds || it.responsibleUserId !in userIds || (it.categoryId != null && it.categoryId !in categoryIds) }) fail("hay movimientos con referencias inválidas.")
        if (snapshot.receipts.any { it.metadata.transactionId !in txIds || it.metadata.churchId !in churchIds }) fail("hay comprobantes que referencian movimientos inexistentes.")
        if (snapshot.departmentMembers.any { it.departmentId !in deptIds || it.userId !in userIds || it.churchId !in churchIds }) fail("hay miembros de departamento con referencias inválidas.")
        if (snapshot.userPermissions.any { it.userId !in userIds }) fail("hay permisos que referencian usuarios inexistentes.")
        if (snapshot.periods.any { it.churchId !in churchIds }) fail("hay períodos que referencian iglesias inexistentes.")
        if (snapshot.auditLogs.any { it.churchId !in churchIds }) fail("hay registros de auditoría que referencian iglesias inexistentes.")
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gunzip(data: ByteArray): ByteArray =
        GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes() }

    companion object {
        const val BACKUP_FORMAT_VERSION = 1
    }
}
