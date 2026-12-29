package com.finanzasiglesia.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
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
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.defaultPermissionsFor

@Database(
    entities = [
        ChurchEntity::class,
        RoleEntity::class,
        PermissionEntity::class,
        RolePermissionEntity::class,
        UserEntity::class,
        UserPermissionEntity::class,
        DepartmentEntity::class,
        DepartmentMemberEntity::class,
        FundEntity::class,
        TransactionCategoryEntity::class,
        AccountingPeriodEntity::class,
        TransactionEntity::class,
        ReceiptEntity::class,
        AuditLogEntity::class,
        BackupEntity::class,
        SynchronizationRecordEntity::class,
        SyncConflictEntity::class,
        SyncStateEntity::class,
        MovementCounterEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun churchDao(): ChurchDao
    abstract fun authDao(): AuthDao
    abstract fun permissionDao(): PermissionDao
    abstract fun departmentDao(): DepartmentDao
    abstract fun departmentMemberDao(): DepartmentMemberDao
    abstract fun fundDao(): FundDao
    abstract fun categoryDao(): CategoryDao
    abstract fun periodDao(): PeriodDao
    abstract fun transactionDao(): TransactionDao
    abstract fun receiptDao(): ReceiptDao
    abstract fun auditDao(): AuditDao
    abstract fun syncDao(): SyncDao
    abstract fun backupDao(): BackupDao

    companion object {
        /** Tablas de datos de usuario que se vacían y restauran en un respaldo completo. */
        val DATA_TABLES_IN_DELETE_ORDER = listOf(
            "receipts",
            "audit_logs",
            "transactions",
            "movement_counters",
            "accounting_periods",
            "funds",
            "department_members",
            "departments",
            "user_permissions",
            "users",
            "transaction_categories",
            "churches",
            "sync_conflicts",
            "sync_state",
            "synchronization_records",
            "backups"
        )

        val callback: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedStatics(db)
            }
        }

        /** Roles, permisos y plantillas de permisos por rol. Son catálogos del sistema. */
        fun seedStatics(db: SupportSQLiteDatabase) {
            UserRole.entries.forEach { role ->
                db.execSQL(
                    "INSERT OR REPLACE INTO roles (id, name, description) VALUES (?, ?, ?)",
                    arrayOf(role.name, role.label, role.description)
                )
            }
            PermissionCode.entries.forEach { permission ->
                db.execSQL(
                    "INSERT OR REPLACE INTO permissions (code, name, description, category) VALUES (?, ?, ?, ?)",
                    arrayOf(permission.name, permission.label, permission.description, permission.group)
                )
            }
            UserRole.entries.forEach { role ->
                db.execSQL("DELETE FROM role_permissions WHERE roleId = ?", arrayOf(role.name))
                defaultPermissionsFor(role).forEach { permission ->
                    db.execSQL(
                        "INSERT OR IGNORE INTO role_permissions (roleId, permissionCode) VALUES (?, ?)",
                        arrayOf(role.name, permission.name)
                    )
                }
            }
        }
    }
}
