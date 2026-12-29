package com.finanzasiglesia.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "churches", indices = [Index("status")])
data class ChurchEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val municipality: String,
    val department: String,
    val contactPhone: String,
    val contactEmail: String,
    val pastorName: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(tableName = "roles")
data class RoleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String
)

@Serializable
@Entity(tableName = "permissions")
data class PermissionEntity(
    @PrimaryKey val code: String,
    val name: String,
    val description: String,
    val category: String
)

@Serializable
@Entity(
    tableName = "role_permissions",
    primaryKeys = ["roleId", "permissionCode"],
    foreignKeys = [
        ForeignKey(RoleEntity::class, ["id"], ["roleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(PermissionEntity::class, ["code"], ["permissionCode"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("permissionCode")]
)
data class RolePermissionEntity(
    val roleId: String,
    val permissionCode: String
)

@Serializable
@Entity(
    tableName = "users",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(RoleEntity::class, ["id"], ["roleId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index(value = ["username"], unique = true), Index("churchId"), Index("roleId")]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val fullName: String,
    val photoPath: String?,
    val position: String,
    val username: String,
    val passwordHash: String,
    val pinHash: String?,
    val roleId: String,
    val status: String,
    val failedAttempts: Int,
    val lockedUntil: Long,
    val lastAccessAt: Long,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "user_permissions",
    primaryKeys = ["userId", "permissionCode"],
    foreignKeys = [
        ForeignKey(UserEntity::class, ["id"], ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(PermissionEntity::class, ["code"], ["permissionCode"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("permissionCode")]
)
data class UserPermissionEntity(
    val userId: String,
    val permissionCode: String,
    val granted: Boolean = true
)

@Serializable
@Entity(
    tableName = "departments",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(UserEntity::class, ["id"], ["secretaryUserId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(UserEntity::class, ["id"], ["treasurerUserId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index(value = ["churchId", "name"], unique = true),
        Index("secretaryUserId"),
        Index("treasurerUserId")
    ]
)
data class DepartmentEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val name: String,
    val description: String,
    val secretaryUserId: String?,
    val treasurerUserId: String?,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String
)

@Serializable
@Entity(
    tableName = "department_members",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(DepartmentEntity::class, ["id"], ["departmentId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(UserEntity::class, ["id"], ["userId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [
        Index(value = ["departmentId", "userId"], unique = true),
        Index("churchId"),
        Index("userId")
    ]
)
data class DepartmentMemberEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val departmentId: String,
    val userId: String,
    val role: String,
    val joinedAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "funds",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(DepartmentEntity::class, ["id"], ["departmentId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["departmentId", "name"], unique = true),
        Index("churchId"),
        Index("departmentId")
    ]
)
data class FundEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val departmentId: String,
    val name: String,
    val description: String,
    val initialBalanceCents: Long,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String
)

@Serializable
@Entity(
    tableName = "transaction_categories",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["churchId", "type", "name"], unique = true),
        Index("churchId")
    ]
)
data class TransactionCategoryEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val name: String,
    val type: String,
    val isDefault: Boolean,
    val active: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "accounting_periods",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("churchId"), Index("churchId", "status")]
)
data class AccountingPeriodEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val name: String,
    val startDate: Long,
    val endDate: Long,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String
)

@Serializable
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(DepartmentEntity::class, ["id"], ["departmentId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(FundEntity::class, ["id"], ["fundId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TransactionCategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(UserEntity::class, ["id"], ["responsibleUserId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["churchId", "movementNumber"], unique = true),
        Index("churchId", "date"),
        Index("departmentId", "date"),
        Index("fundId", "status"),
        Index("categoryId"),
        Index("responsibleUserId"),
        Index("transferGroupId"),
        Index("churchId", "status")
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val departmentId: String,
    val fundId: String,
    val categoryId: String?,
    val movementNumber: String,
    val type: String,
    val status: String,
    val date: Long,
    val description: String,
    val amountCents: Long,
    val beneficiary: String?,
    val responsibleUserId: String,
    val receiptNumber: String?,
    val observations: String?,
    val overspendAuthorizedBy: String?,
    val overspendJustification: String?,
    val transferGroupId: String?,
    val replacesTransactionId: String?,
    val supersededByTransactionId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String
)

@Serializable
@Entity(
    tableName = "receipts",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("transactionId"), Index("churchId")]
)
data class ReceiptEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val transactionId: String,
    val fileName: String,
    val mimeType: String,
    val storedPath: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(ChurchEntity::class, ["id"], ["churchId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("churchId", "createdAt"), Index("entityId")]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val userId: String?,
    val departmentId: String?,
    val action: String,
    val entityType: String,
    val entityId: String,
    val beforeJson: String?,
    val afterJson: String?,
    val reason: String?,
    val createdAt: Long
)

@Serializable
@Entity(tableName = "backups", indices = [Index("createdAt"), Index("churchId")])
data class BackupEntity(
    @PrimaryKey val id: String,
    val churchId: String?,
    val fileName: String,
    val createdAt: Long,
    val createdBy: String?,
    val sizeBytes: Long,
    val sha256: String,
    val encrypted: Boolean,
    val type: String,
    val status: String
)

@Serializable
@Entity(tableName = "synchronization_records", indices = [Index("churchId"), Index("startedAt")])
data class SynchronizationRecordEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val deviceId: String,
    val peerDeviceName: String,
    val peerDeviceId: String,
    val direction: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val status: String,
    val recordsSent: Int,
    val recordsReceived: Int,
    val conflicts: Int,
    val errorMessage: String?
)

@Serializable
@Entity(tableName = "sync_conflicts", indices = [Index("churchId", "status"), Index("entityType", "entityId")])
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val churchId: String,
    val entityType: String,
    val entityId: String,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long,
    val localJson: String,
    val remoteJson: String,
    val status: String,
    val createdAt: Long,
    val resolvedAt: Long?,
    val resolvedBy: String?,
    val resolutionNote: String?
)

@Serializable
@Entity(tableName = "sync_state", primaryKeys = ["churchId", "entityType", "entityId"])
data class SyncStateEntity(
    val churchId: String,
    val entityType: String,
    val entityId: String,
    val lastSyncedAt: Long,
    val lastSyncedHash: String
)

@Serializable
@Entity(tableName = "movement_counters", primaryKeys = ["churchId", "year", "docType"])
data class MovementCounterEntity(
    val churchId: String,
    val year: Int,
    val docType: String,
    val lastValue: Int
)
