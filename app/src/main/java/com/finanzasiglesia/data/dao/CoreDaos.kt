package com.finanzasiglesia.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.finanzasiglesia.data.entities.AccountingPeriodEntity
import com.finanzasiglesia.data.entities.AuditLogEntity
import com.finanzasiglesia.data.entities.BackupEntity
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.FundEntity
import com.finanzasiglesia.data.entities.MovementCounterEntity
import com.finanzasiglesia.data.entities.PermissionEntity
import com.finanzasiglesia.data.entities.ReceiptEntity
import com.finanzasiglesia.data.entities.RoleEntity
import com.finanzasiglesia.data.entities.RolePermissionEntity
import com.finanzasiglesia.data.entities.SyncConflictEntity
import com.finanzasiglesia.data.entities.SyncStateEntity
import com.finanzasiglesia.data.entities.SynchronizationRecordEntity
import com.finanzasiglesia.data.entities.TransactionCategoryEntity
import com.finanzasiglesia.data.entities.TransactionEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.data.entities.UserPermissionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChurchDao {
    @Query("SELECT * FROM churches ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ChurchEntity>>

    @Query("SELECT * FROM churches ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<ChurchEntity>

    @Query("SELECT * FROM churches WHERE id = :id")
    suspend fun getById(id: String): ChurchEntity?

    @Query("SELECT * FROM churches WHERE id = :id")
    fun observeById(id: String): Flow<ChurchEntity?>

    @Query("SELECT COUNT(*) FROM churches")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM churches")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(church: ChurchEntity)

    @Update
    suspend fun update(church: ChurchEntity)

    @Upsert
    suspend fun upsert(church: ChurchEntity)
}

@Dao
interface AuthDao {
    @Query("SELECT * FROM users WHERE username = :username COLLATE NOCASE LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id")
    fun observeUserById(id: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE churchId = :churchId ORDER BY fullName COLLATE NOCASE")
    fun observeUsersByChurch(churchId: String): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE churchId = :churchId ORDER BY fullName COLLATE NOCASE")
    suspend fun getUsersByChurch(churchId: String): List<UserEntity>

    @Query("SELECT * FROM users ORDER BY churchId, createdAt")
    suspend fun getAllUsers(): List<UserEntity>

    @Query("SELECT COUNT(*) FROM users WHERE username = :username COLLATE NOCASE AND id != :excludeId")
    suspend fun countByUsernameExcluding(username: String, excludeId: String): Int

    @Query("SELECT COUNT(*) FROM users WHERE churchId = :churchId AND roleId = 'ADMIN_GENERAL' AND status = 'ACTIVO' AND id != :excludeId")
    suspend fun countOtherActiveAdmins(churchId: String, excludeId: String): Int

    @Query("SELECT COUNT(*) FROM users WHERE churchId = :churchId AND roleId = :roleId AND status = 'ACTIVO' AND id != :excludeId")
    suspend fun countOtherActiveByRole(churchId: String, roleId: String, excludeId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Upsert
    suspend fun upsertUser(user: UserEntity)
}

@Dao
interface PermissionDao {
    @Query("SELECT permissionCode FROM user_permissions WHERE userId = :userId AND granted = 1")
    suspend fun getCodesForUser(userId: String): List<String>

    @Query("SELECT permissionCode FROM user_permissions WHERE userId = :userId AND granted = 1")
    fun observeCodesForUser(userId: String): Flow<List<String>>

    @Query(
        "SELECT up.* FROM user_permissions up INNER JOIN users u ON u.id = up.userId " +
            "WHERE u.churchId = :churchId AND up.granted = 1"
    )
    fun observeAllForChurch(churchId: String): Flow<List<UserPermissionEntity>>

    @Query("SELECT * FROM user_permissions WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<UserPermissionEntity>

    @Query("SELECT * FROM user_permissions ORDER BY userId, permissionCode")
    suspend fun getAllPermissions(): List<UserPermissionEntity>

    @Query("SELECT permissionCode FROM role_permissions WHERE roleId = :roleId")
    suspend fun getRoleDefaults(roleId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(permissions: List<UserPermissionEntity>)

    @Upsert
    suspend fun upsert(permission: UserPermissionEntity)

    @Query("DELETE FROM user_permissions WHERE userId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("SELECT * FROM permissions ORDER BY category, name")
    suspend fun getPermissions(): List<PermissionEntity>

    @Query("SELECT * FROM roles ORDER BY name")
    suspend fun getRoles(): List<RoleEntity>
}

@Dao
interface DepartmentDao {
    @Query(
        "SELECT d.*, s.fullName AS secretaryName, t.fullName AS treasurerName FROM departments d " +
            "LEFT JOIN users s ON s.id = d.secretaryUserId " +
            "LEFT JOIN users t ON t.id = d.treasurerUserId " +
            "WHERE d.churchId = :churchId ORDER BY d.name COLLATE NOCASE"
    )
    fun observeByChurch(churchId: String): Flow<List<DepartmentRow>>

    @Query(
        "SELECT d.*, s.fullName AS secretaryName, t.fullName AS treasurerName FROM departments d " +
            "LEFT JOIN users s ON s.id = d.secretaryUserId " +
            "LEFT JOIN users t ON t.id = d.treasurerUserId " +
            "WHERE d.churchId = :churchId ORDER BY d.name COLLATE NOCASE"
    )
    suspend fun getRowsByChurch(churchId: String): List<DepartmentRow>

    @Query(
        "SELECT d.*, s.fullName AS secretaryName, t.fullName AS treasurerName FROM departments d " +
            "LEFT JOIN users s ON s.id = d.secretaryUserId " +
            "LEFT JOIN users t ON t.id = d.treasurerUserId " +
            "WHERE d.id = :id"
    )
    suspend fun getRowById(id: String): DepartmentRow?

    @Query(
        "SELECT d.*, s.fullName AS secretaryName, t.fullName AS treasurerName FROM departments d " +
            "LEFT JOIN users s ON s.id = d.secretaryUserId " +
            "LEFT JOIN users t ON t.id = d.treasurerUserId " +
            "ORDER BY d.churchId, d.name COLLATE NOCASE"
    )
    suspend fun getAllRows(): List<DepartmentRow>

    @Query("SELECT * FROM departments WHERE id = :id")
    suspend fun getById(id: String): DepartmentEntity?

    @Query("SELECT COUNT(*) FROM departments WHERE secretaryUserId = :userId OR treasurerUserId = :userId")
    suspend fun countLeaderAssignments(userId: String): Int

    @Query(
        "SELECT COUNT(*) FROM departments WHERE churchId = :churchId " +
            "AND name = :name COLLATE NOCASE AND id != :excludeId"
    )
    suspend fun countByName(churchId: String, name: String, excludeId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(department: DepartmentEntity)

    @Update
    suspend fun update(department: DepartmentEntity)

    @Upsert
    suspend fun upsert(department: DepartmentEntity)
}

@Dao
interface DepartmentMemberDao {
    @Query("SELECT departmentId FROM department_members WHERE userId = :userId AND churchId = :churchId")
    suspend fun getDepartmentIdsForUser(userId: String, churchId: String): List<String>

    @Query("SELECT departmentId FROM department_members WHERE userId = :userId")
    fun observeDepartmentIdsByUser(userId: String): Flow<List<String>>

    @Query("SELECT departmentId FROM department_members WHERE userId = :userId")
    suspend fun getDepartmentIdsByUser(userId: String): List<String>

    @Query("SELECT * FROM department_members WHERE userId = :userId")
    fun observeByUser(userId: String): Flow<List<DepartmentMemberEntity>>

    @Query("SELECT * FROM department_members WHERE userId = :userId")
    suspend fun getByUser(userId: String): List<DepartmentMemberEntity>

    @Query("SELECT * FROM department_members WHERE churchId = :churchId")
    fun observeByChurch(churchId: String): Flow<List<DepartmentMemberEntity>>

    @Query("SELECT * FROM department_members WHERE departmentId = :departmentId AND userId = :userId LIMIT 1")
    suspend fun getMembership(departmentId: String, userId: String): DepartmentMemberEntity?

    @Query("SELECT * FROM department_members WHERE departmentId = :departmentId")
    suspend fun getByDepartment(departmentId: String): List<DepartmentMemberEntity>

    @Query("SELECT * FROM department_members ORDER BY churchId, departmentId, userId")
    suspend fun getAll(): List<DepartmentMemberEntity>

    @Query("DELETE FROM department_members WHERE departmentId = :departmentId")
    suspend fun deleteByDepartment(departmentId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(member: DepartmentMemberEntity)

    @Update
    suspend fun update(member: DepartmentMemberEntity)

    @Upsert
    suspend fun upsert(member: DepartmentMemberEntity)

    @Query("DELETE FROM department_members WHERE departmentId = :departmentId AND userId = :userId")
    suspend fun delete(departmentId: String, userId: String)

    @Query("DELETE FROM department_members WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}

@Dao
interface FundDao {
    @Query("${Sql.FUND_BALANCE_SELECT} WHERE f.churchId = :churchId ORDER BY d.name COLLATE NOCASE, f.name COLLATE NOCASE")
    fun observeByChurch(churchId: String): Flow<List<FundBalanceRow>>

    @Query("${Sql.FUND_BALANCE_SELECT} WHERE f.churchId = :churchId ORDER BY d.name COLLATE NOCASE, f.name COLLATE NOCASE")
    suspend fun getByChurch(churchId: String): List<FundBalanceRow>

    @Query("${Sql.FUND_BALANCE_SELECT} WHERE f.id = :id")
    suspend fun getBalanceById(id: String): FundBalanceRow?

    @Query("${Sql.FUND_BALANCE_SELECT} WHERE f.id = :id")
    fun observeBalanceById(id: String): Flow<FundBalanceRow?>

    @Query("SELECT * FROM funds WHERE id = :id")
    suspend fun getById(id: String): FundEntity?

    @Query("SELECT * FROM funds WHERE churchId = :churchId ORDER BY name COLLATE NOCASE")
    suspend fun getEntitiesByChurch(churchId: String): List<FundEntity>

    @Query("SELECT * FROM funds ORDER BY churchId, departmentId, name COLLATE NOCASE")
    suspend fun getAll(): List<FundEntity>

    @Query(
        "SELECT COUNT(*) FROM funds WHERE departmentId = :departmentId " +
            "AND name = :name COLLATE NOCASE AND id != :excludeId"
    )
    suspend fun countByName(departmentId: String, name: String, excludeId: String): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE fundId = :fundId")
    suspend fun countTransactions(fundId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(fund: FundEntity)

    @Update
    suspend fun update(fund: FundEntity)

    @Upsert
    suspend fun upsert(fund: FundEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM transaction_categories WHERE churchId = :churchId ORDER BY type, name COLLATE NOCASE")
    fun observeByChurch(churchId: String): Flow<List<TransactionCategoryEntity>>

    @Query("SELECT * FROM transaction_categories WHERE churchId = :churchId ORDER BY type, name COLLATE NOCASE")
    suspend fun getByChurch(churchId: String): List<TransactionCategoryEntity>

    @Query("SELECT * FROM transaction_categories WHERE churchId = :churchId AND active = 1 AND type = :type ORDER BY name COLLATE NOCASE")
    suspend fun getActiveByType(churchId: String, type: String): List<TransactionCategoryEntity>

    @Query("SELECT * FROM transaction_categories ORDER BY churchId, type, name COLLATE NOCASE")
    suspend fun getAll(): List<TransactionCategoryEntity>

    @Query("SELECT * FROM transaction_categories WHERE id = :id")
    suspend fun getById(id: String): TransactionCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: TransactionCategoryEntity)

    @Update
    suspend fun update(category: TransactionCategoryEntity)

    @Upsert
    suspend fun upsert(category: TransactionCategoryEntity)
}

@Dao
interface PeriodDao {
    @Query("SELECT * FROM accounting_periods WHERE churchId = :churchId ORDER BY startDate DESC")
    fun observeByChurch(churchId: String): Flow<List<AccountingPeriodEntity>>

    @Query("SELECT * FROM accounting_periods WHERE churchId = :churchId ORDER BY startDate DESC")
    suspend fun getByChurch(churchId: String): List<AccountingPeriodEntity>

    @Query("SELECT * FROM accounting_periods ORDER BY churchId, startDate DESC")
    suspend fun getAll(): List<AccountingPeriodEntity>

    @Query("SELECT * FROM accounting_periods WHERE id = :id")
    suspend fun getById(id: String): AccountingPeriodEntity?

    @Query(
        "SELECT * FROM accounting_periods WHERE churchId = :churchId AND status = 'ABIERTO' " +
            "AND startDate <= :date AND endDate >= :date ORDER BY startDate DESC LIMIT 1"
    )
    suspend fun getOpenPeriodForDate(churchId: String, date: Long): AccountingPeriodEntity?

    @Query(
        "SELECT * FROM accounting_periods WHERE churchId = :churchId " +
            "AND startDate <= :endDate AND endDate >= :startDate AND id != :excludeId"
    )
    suspend fun getOverlapping(churchId: String, startDate: Long, endDate: Long, excludeId: String): List<AccountingPeriodEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(period: AccountingPeriodEntity)

    @Update
    suspend fun update(period: AccountingPeriodEntity)

    @Upsert
    suspend fun upsert(period: AccountingPeriodEntity)
}

@Dao
interface TransactionDao {
    @Query("${Sql.TX_DETAIL_SELECT} WHERE t.churchId = :churchId ORDER BY t.date DESC, t.createdAt DESC")
    fun observeByChurch(churchId: String): Flow<List<TransactionRow>>

    @Query(
        "${Sql.TX_DETAIL_SELECT} WHERE t.churchId = :churchId AND t.date >= :startDate AND t.date <= :endDate " +
            "ORDER BY t.date ASC, t.createdAt ASC"
    )
    suspend fun getRowsBetween(churchId: String, startDate: Long, endDate: Long): List<TransactionRow>

    @Query(
        "${Sql.TX_DETAIL_SELECT} WHERE t.churchId = :churchId AND t.date >= :startDate AND t.date <= :endDate " +
            "ORDER BY t.date DESC, t.createdAt DESC"
    )
    fun observeBetween(churchId: String, startDate: Long, endDate: Long): Flow<List<TransactionRow>>

    @Query("${Sql.TX_DETAIL_SELECT} WHERE t.id = :id")
    suspend fun getRowById(id: String): TransactionRow?

    @Query("${Sql.TX_DETAIL_SELECT} WHERE t.id = :id")
    fun observeRowById(id: String): Flow<TransactionRow?>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getEntityById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE transferGroupId = :groupId ORDER BY type ASC")
    suspend fun getByTransferGroup(groupId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE churchId = :churchId ORDER BY date ASC, createdAt ASC")
    suspend fun getAllByChurch(churchId: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY churchId, date ASC, createdAt ASC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM movement_counters ORDER BY churchId, year, docType")
    suspend fun getAllCounters(): List<MovementCounterEntity>

    @Upsert
    suspend fun upsertCounters(counters: List<MovementCounterEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Update
    suspend fun updateAll(transactions: List<TransactionEntity>)

    @Upsert
    suspend fun upsert(transaction: TransactionEntity)

    @Query("SELECT COUNT(*) FROM transactions WHERE churchId = :churchId AND movementNumber LIKE :originalNumber || '-C%'")
    suspend fun countCorrections(churchId: String, originalNumber: String): Int

    @Query("SELECT * FROM movement_counters WHERE churchId = :churchId AND year = :year AND docType = :docType")
    suspend fun getCounter(churchId: String, year: Int, docType: String): MovementCounterEntity?

    @Upsert
    suspend fun upsertCounter(counter: MovementCounterEntity)
}

@Dao
interface ReceiptDao {
    @Query("SELECT * FROM receipts WHERE transactionId = :transactionId ORDER BY createdAt ASC")
    suspend fun getByTransaction(transactionId: String): List<ReceiptEntity>

    @Query("SELECT * FROM receipts WHERE transactionId = :transactionId ORDER BY createdAt ASC")
    fun observeByTransaction(transactionId: String): Flow<List<ReceiptEntity>>

    @Query("SELECT * FROM receipts WHERE id = :id")
    suspend fun getById(id: String): ReceiptEntity?

    @Query("SELECT * FROM receipts WHERE churchId = :churchId")
    suspend fun getByChurch(churchId: String): List<ReceiptEntity>

    @Query("SELECT * FROM receipts ORDER BY createdAt ASC")
    suspend fun getAll(): List<ReceiptEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(receipt: ReceiptEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(receipts: List<ReceiptEntity>)

    @Upsert
    suspend fun upsert(receipt: ReceiptEntity)

    @Query("UPDATE receipts SET transactionId = :newTransactionId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun reassign(id: String, newTransactionId: String, updatedAt: Long)
}

@Dao
interface AuditDao {
    @Query(
        "SELECT a.*, u.fullName AS userName FROM audit_logs a LEFT JOIN users u ON u.id = a.userId " +
            "WHERE a.churchId = :churchId ORDER BY a.createdAt DESC LIMIT :limit"
    )
    fun observeByChurch(churchId: String, limit: Int = 500): Flow<List<AuditLogRow>>

    @Query("SELECT * FROM audit_logs WHERE churchId = :churchId ORDER BY createdAt ASC")
    suspend fun getByChurch(churchId: String): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs ORDER BY createdAt ASC")
    suspend fun getAll(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(logs: List<AuditLogEntity>)

    @Upsert
    suspend fun upsert(log: AuditLogEntity)
}

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_conflicts WHERE churchId = :churchId ORDER BY createdAt DESC")
    fun observeConflicts(churchId: String): Flow<List<SyncConflictEntity>>

    @Query("SELECT * FROM sync_conflicts WHERE churchId = :churchId ORDER BY createdAt DESC")
    suspend fun getConflicts(churchId: String): List<SyncConflictEntity>

    @Query("SELECT * FROM sync_conflicts ORDER BY churchId, createdAt DESC")
    suspend fun getAllConflicts(): List<SyncConflictEntity>

    @Query("SELECT * FROM sync_state ORDER BY churchId, entityType, entityId")
    suspend fun getAllStates(): List<SyncStateEntity>

    @Query("SELECT * FROM sync_conflicts WHERE id = :id")
    suspend fun getConflict(id: String): SyncConflictEntity?

    @Query("SELECT * FROM sync_conflicts WHERE id = :id")
    suspend fun getConflictById(id: String): SyncConflictEntity?

    @Query(
        "SELECT * FROM sync_conflicts WHERE churchId = :churchId AND entityType = :entityType " +
            "AND entityId = :entityId AND status = 'PENDIENTE' LIMIT 1"
    )
    suspend fun findOpenConflict(churchId: String, entityType: String, entityId: String): SyncConflictEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConflict(conflict: SyncConflictEntity)

    @Update
    suspend fun updateConflict(conflict: SyncConflictEntity)

    @Query("SELECT * FROM sync_state WHERE churchId = :churchId AND entityType = :entityType AND entityId = :entityId")
    suspend fun getState(churchId: String, entityType: String, entityId: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE churchId = :churchId")
    suspend fun getStatesForChurch(churchId: String): List<SyncStateEntity>

    @Upsert
    suspend fun upsertState(state: SyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSyncRecord(record: SynchronizationRecordEntity)

    @Update
    suspend fun updateSyncRecord(record: SynchronizationRecordEntity)

    @Query("SELECT * FROM synchronization_records WHERE churchId = :churchId ORDER BY startedAt DESC LIMIT 50")
    fun observeSyncRecords(churchId: String): Flow<List<SynchronizationRecordEntity>>

    @Query("SELECT * FROM synchronization_records ORDER BY startedAt ASC")
    suspend fun getAllSyncRecords(): List<SynchronizationRecordEntity>
}

@Dao
interface BackupDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBackup(backup: BackupEntity)

    @Query("SELECT * FROM backups ORDER BY createdAt DESC LIMIT 50")
    fun observeBackups(): Flow<List<BackupEntity>>

    @Query("SELECT * FROM backups ORDER BY createdAt DESC")
    suspend fun getBackups(): List<BackupEntity>

    @Upsert
    suspend fun upsertBackup(backup: BackupEntity)
}
