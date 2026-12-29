package com.finanzasiglesia.domain.model

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.util.Constants

data class Church(
    val id: String,
    val name: String,
    val address: String,
    val municipality: String,
    val department: String,
    val contactPhone: String,
    val contactEmail: String,
    val pastorName: String,
    val status: ChurchStatus,
    val createdAt: Long,
    val updatedAt: Long
)

data class DepartmentAssignmentDraft(
    val departmentId: String,
    val role: MemberRole
)

data class DepartmentAccess(
    val departmentId: String,
    val departmentName: String,
    val description: String = "",
    val role: MemberRole? = null
)

data class User(
    val id: String,
    val churchId: String,
    val fullName: String,
    val photoPath: String?,
    val position: String,
    val username: String,
    val role: UserRole,
    val status: AccountStatus,
    val permissions: Set<PermissionCode>,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessAt: Long,
    val lockedUntil: Long,
    val departmentAssignments: List<DepartmentAssignmentDraft> = emptyList()
) {
    val isLocked: Boolean get() = lockedUntil > System.currentTimeMillis()
}

data class Department(
    val id: String,
    val churchId: String,
    val name: String,
    val description: String,
    val secretaryUserId: String?,
    val treasurerUserId: String?,
    val secretaryName: String?,
    val treasurerName: String?,
    val status: DepartmentStatus,
    val createdAt: Long,
    val updatedAt: Long
)

data class Fund(
    val id: String,
    val churchId: String,
    val departmentId: String,
    val departmentName: String,
    val name: String,
    val description: String,
    val initialBalanceCents: Long,
    val status: FundStatus,
    val createdAt: Long,
    val updatedAt: Long,
    val totalIncomeCents: Long,
    val totalExpenseCents: Long,
    val transferInCents: Long,
    val transferOutCents: Long,
    val netMovementCents: Long
) {
    /** Saldo actual calculado, nunca almacenado de forma independiente. */
    val balanceCents: Long get() = initialBalanceCents + netMovementCents
}

data class TransactionCategory(
    val id: String,
    val churchId: String,
    val name: String,
    val type: TransactionType,
    val isDefault: Boolean,
    val active: Boolean
)

data class Receipt(
    val id: String,
    val churchId: String,
    val transactionId: String,
    val fileName: String,
    val mimeType: String,
    val storedPath: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: Long
)

data class Transaction(
    val id: String,
    val churchId: String,
    val departmentId: String,
    val departmentName: String,
    val fundId: String,
    val fundName: String,
    val categoryId: String?,
    val categoryName: String?,
    val movementNumber: String,
    val type: TransactionType,
    val status: TransactionStatus,
    val date: Long,
    val description: String,
    val amountCents: Long,
    val beneficiary: String?,
    val responsibleUserId: String,
    val responsibleName: String,
    val receiptNumber: String?,
    val observations: String?,
    val overspendAuthorizedBy: String?,
    val overspendJustification: String?,
    val transferGroupId: String?,
    val replacesTransactionId: String?,
    val supersededByTransactionId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String,
    val receiptCount: Int = 0,
    val receipts: List<Receipt> = emptyList()
) {
    val isActive: Boolean get() = status == TransactionStatus.CONFIRMADO
    val signedAmountCents: Long get() = if (type.isIncome) amountCents else -amountCents
}

data class AuditLog(
    val id: String,
    val churchId: String,
    val userId: String?,
    val userName: String?,
    val departmentId: String?,
    val action: String,
    val entityType: String,
    val entityId: String,
    val beforeJson: String?,
    val afterJson: String?,
    val reason: String?,
    val createdAt: Long
)

data class AccountingPeriod(
    val id: String,
    val churchId: String,
    val name: String,
    val startDate: Long,
    val endDate: Long,
    val status: PeriodStatus,
    val createdAt: Long,
    val updatedAt: Long
)

data class BackupRecord(
    val id: String,
    val churchId: String?,
    val fileName: String,
    val createdAt: Long,
    val createdBy: String?,
    val sizeBytes: Long,
    val sha256: String,
    val encrypted: Boolean,
    val type: BackupType,
    val status: String
)

data class SyncRecord(
    val id: String,
    val churchId: String,
    val deviceId: String,
    val peerDeviceName: String,
    val peerDeviceId: String,
    val direction: SyncDirection,
    val startedAt: Long,
    val finishedAt: Long?,
    val status: SyncStatus,
    val recordsSent: Int,
    val recordsReceived: Int,
    val conflicts: Int,
    val errorMessage: String?
)

data class SyncConflict(
    val id: String,
    val churchId: String,
    val entityType: String,
    val entityId: String,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long,
    val localJson: String,
    val remoteJson: String,
    val status: SyncConflictStatus,
    val createdAt: Long,
    val resolvedAt: Long?,
    val resolvedBy: String?,
    val resolutionNote: String?
)

data class UserContext(
    val userId: String,
    val churchId: String,
    val fullName: String,
    val username: String,
    val role: UserRole,
    val permissions: Set<PermissionCode>,
    val departmentIds: Set<String>,
    val churchName: String,
    val activeDepartmentId: String? = null
) {
    val isAdmin: Boolean get() = role == UserRole.ADMIN_GENERAL

    fun can(permission: PermissionCode): Boolean = isAdmin || permission in permissions

    fun canAccessDepartment(departmentId: String): Boolean = isAdmin || departmentId in departmentIds

    fun require(permission: PermissionCode) {
        if (!can(permission)) throw AppException("No tiene permiso para: ${permission.label}. Solicite acceso al administrador.")
    }

    fun requireDepartment(departmentId: String) {
        if (!canAccessDepartment(departmentId)) {
            throw AppException("No tiene acceso al departamento seleccionado.")
        }
    }

    fun requireActiveDepartment(departmentId: String) {
        if (activeDepartmentId != null && departmentId != activeDepartmentId) {
            throw AppException("El movimiento o fondo pertenece a otro departamento. Cambie de departamento para operar allí.")
        }
        requireDepartment(departmentId)
    }
}

data class UserSession(
    val userId: String,
    val churchId: String,
    val fullName: String,
    val username: String,
    val position: String,
    val photoPath: String?,
    val role: UserRole,
    val permissions: Set<PermissionCode>,
    val accessibleDepartmentIds: Set<String>,
    val churchName: String,
    val activeDepartmentId: String? = null,
    val activeDepartmentName: String? = null,
    val activeDepartmentRole: MemberRole? = null,
    val effectiveRole: UserRole = role,
    val accessibleDepartments: List<DepartmentAccess> = emptyList()
) {
    val isAdmin: Boolean get() = role == UserRole.ADMIN_GENERAL
    val scopedDepartmentIds: Set<String> get() = activeDepartmentId?.let(::setOf) ?: accessibleDepartmentIds
    fun can(permission: PermissionCode): Boolean = isAdmin || permission in permissions
}

// ---------- Solicitudes de casos de uso ----------

data class UserDraft(
    val fullName: String,
    val username: String,
    val position: String,
    val role: UserRole,
    val password: String,
    val pin: String? = null,
    val status: AccountStatus = AccountStatus.ACTIVO,
    val permissions: Set<PermissionCode>? = null,
    val departmentAssignments: List<DepartmentAssignmentDraft>? = null
)

data class RegisterDepartmentDraft(
    val departmentId: String? = null,
    val name: String = "",
    val role: MemberRole = MemberRole.TESORERO
)

data class RegisterRequest(
    val fullName: String,
    val username: String,
    val password: String,
    val pin: String?,
    val churchId: String?,
    val churchName: String,
    val pastorName: String,
    val role: UserRole,
    val position: String,
    val departments: List<RegisterDepartmentDraft>
)

data class FundDraft(
    val name: String,
    val description: String,
    val initialBalanceInput: String
)

data class SetupRequest(
    val churchName: String,
    val address: String,
    val municipality: String,
    val department: String,
    val contactPhone: String,
    val contactEmail: String,
    val pastorName: String,
    val adminFullName: String,
    val adminUsername: String,
    val adminPassword: String,
    val adminPin: String?,
    val departmentName: String,
    val departmentDescription: String,
    val secretaryFullName: String,
    val secretaryUsername: String,
    val secretaryPassword: String,
    val secretaryPin: String?,
    val treasurerFullName: String,
    val treasurerUsername: String,
    val treasurerPassword: String,
    val treasurerPin: String?,
    val funds: List<FundDraft>,
    val periodName: String,
    val periodStart: Long,
    val periodEnd: Long
)

data class DepartmentDraft(
    val id: String? = null,
    val name: String,
    val description: String,
    val secretaryUserId: String?,
    val treasurerUserId: String?,
    val status: DepartmentStatus = DepartmentStatus.ACTIVO
)

data class FundUpdateDraft(
    val name: String,
    val description: String,
    val status: FundStatus
)

data class PeriodDraft(
    val name: String,
    val startDate: Long,
    val endDate: Long
)
