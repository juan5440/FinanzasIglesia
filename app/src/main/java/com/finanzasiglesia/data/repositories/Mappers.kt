package com.finanzasiglesia.data.repositories

import com.finanzasiglesia.data.dao.AuditLogRow
import com.finanzasiglesia.data.dao.DepartmentRow
import com.finanzasiglesia.data.dao.FundBalanceRow
import com.finanzasiglesia.data.dao.TransactionRow
import com.finanzasiglesia.data.entities.AccountingPeriodEntity
import com.finanzasiglesia.data.entities.BackupEntity
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.ReceiptEntity
import com.finanzasiglesia.data.entities.SyncConflictEntity
import com.finanzasiglesia.data.entities.SynchronizationRecordEntity
import com.finanzasiglesia.data.entities.TransactionCategoryEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.AccountingPeriod
import com.finanzasiglesia.domain.model.AuditLog
import com.finanzasiglesia.domain.model.BackupRecord
import com.finanzasiglesia.domain.model.BackupType
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.PeriodStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.model.SyncConflict
import com.finanzasiglesia.domain.model.SyncConflictStatus
import com.finanzasiglesia.domain.model.SyncDirection
import com.finanzasiglesia.domain.model.SyncRecord
import com.finanzasiglesia.domain.model.SyncStatus
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionCategory
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserRole

fun ChurchEntity.toDomain(): Church = Church(
    id = id, name = name, address = address, municipality = municipality, department = department,
    contactPhone = contactPhone, contactEmail = contactEmail, pastorName = pastorName,
    status = runCatching { ChurchStatus.valueOf(status) }.getOrDefault(ChurchStatus.ACTIVA),
    createdAt = createdAt, updatedAt = updatedAt
)

fun UserEntity.toDomain(permissions: Set<PermissionCode>): User {
    val role = UserRole.from(roleId)
    return User(
        id = id, churchId = churchId, fullName = fullName, photoPath = photoPath, position = position,
        username = username, role = role,
        status = runCatching { AccountStatus.valueOf(status) }.getOrDefault(AccountStatus.ACTIVO),
        permissions = if (role == UserRole.ADMIN_GENERAL) PermissionCode.entries.toSet() else permissions,
        createdAt = createdAt, updatedAt = updatedAt, lastAccessAt = lastAccessAt, lockedUntil = lockedUntil
    )
}

fun DepartmentRow.toDomain(): Department = Department(
    id = department.id, churchId = department.churchId, name = department.name,
    description = department.description, secretaryUserId = department.secretaryUserId,
    treasurerUserId = department.treasurerUserId, secretaryName = secretaryName,
    treasurerName = treasurerName,
    status = runCatching { DepartmentStatus.valueOf(department.status) }.getOrDefault(DepartmentStatus.ACTIVO),
    createdAt = department.createdAt, updatedAt = department.updatedAt
)

fun FundBalanceRow.toDomain(): Fund = Fund(
    id = fund.id, churchId = fund.churchId, departmentId = fund.departmentId,
    departmentName = departmentName, name = fund.name, description = fund.description,
    initialBalanceCents = fund.initialBalanceCents,
    status = runCatching { FundStatus.valueOf(fund.status) }.getOrDefault(FundStatus.ACTIVO),
    createdAt = fund.createdAt, updatedAt = fund.updatedAt,
    totalIncomeCents = totalIncomeCents, totalExpenseCents = totalExpenseCents,
    transferInCents = transferInCents, transferOutCents = transferOutCents,
    netMovementCents = netMovementCents
)

fun TransactionCategoryEntity.toDomain(): TransactionCategory = TransactionCategory(
    id = id, churchId = churchId, name = name, type = TransactionType.from(type),
    isDefault = isDefault, active = active
)

fun ReceiptEntity.toDomain(): Receipt = Receipt(
    id = id, churchId = churchId, transactionId = transactionId, fileName = fileName,
    mimeType = mimeType, storedPath = storedPath, sizeBytes = sizeBytes, sha256 = sha256,
    createdAt = createdAt
)

fun TransactionRow.toDomain(receipts: List<Receipt> = emptyList()): Transaction = Transaction(
    id = transaction.id, churchId = transaction.churchId, departmentId = transaction.departmentId,
    departmentName = departmentName, fundId = transaction.fundId, fundName = fundName,
    categoryId = transaction.categoryId, categoryName = categoryName,
    movementNumber = transaction.movementNumber,
    type = TransactionType.from(transaction.type),
    status = TransactionStatus.from(transaction.status),
    date = transaction.date, description = transaction.description,
    amountCents = transaction.amountCents, beneficiary = transaction.beneficiary,
    responsibleUserId = transaction.responsibleUserId, responsibleName = responsibleName,
    receiptNumber = transaction.receiptNumber, observations = transaction.observations,
    overspendAuthorizedBy = transaction.overspendAuthorizedBy,
    overspendJustification = transaction.overspendJustification,
    transferGroupId = transaction.transferGroupId,
    replacesTransactionId = transaction.replacesTransactionId,
    supersededByTransactionId = transaction.supersededByTransactionId,
    createdAt = transaction.createdAt, updatedAt = transaction.updatedAt,
    updatedBy = transaction.updatedBy, receiptCount = receiptCount, receipts = receipts
)

fun AuditLogRow.toDomain(): AuditLog = AuditLog(
    id = log.id, churchId = log.churchId, userId = log.userId, userName = userName,
    departmentId = log.departmentId, action = log.action, entityType = log.entityType,
    entityId = log.entityId, beforeJson = log.beforeJson, afterJson = log.afterJson,
    reason = log.reason, createdAt = log.createdAt
)

fun AccountingPeriodEntity.toDomain(): AccountingPeriod = AccountingPeriod(
    id = id, churchId = churchId, name = name, startDate = startDate, endDate = endDate,
    status = runCatching { PeriodStatus.valueOf(status) }.getOrDefault(PeriodStatus.ABIERTO),
    createdAt = createdAt, updatedAt = updatedAt
)

fun BackupEntity.toDomain(): BackupRecord = BackupRecord(
    id = id, churchId = churchId, fileName = fileName, createdAt = createdAt,
    createdBy = createdBy, sizeBytes = sizeBytes, sha256 = sha256, encrypted = encrypted,
    type = runCatching { BackupType.valueOf(type) }.getOrDefault(BackupType.EXPORTACION),
    status = status
)

fun SyncConflictEntity.toDomain(): SyncConflict = SyncConflict(
    id = id, churchId = churchId, entityType = entityType, entityId = entityId,
    localUpdatedAt = localUpdatedAt, remoteUpdatedAt = remoteUpdatedAt,
    localJson = localJson, remoteJson = remoteJson,
    status = runCatching { SyncConflictStatus.valueOf(status) }.getOrDefault(SyncConflictStatus.PENDIENTE),
    createdAt = createdAt, resolvedAt = resolvedAt, resolvedBy = resolvedBy, resolutionNote = resolutionNote
)

fun SynchronizationRecordEntity.toDomain(): SyncRecord = SyncRecord(
    id = id, churchId = churchId, deviceId = deviceId, peerDeviceName = peerDeviceName,
    peerDeviceId = peerDeviceId,
    direction = runCatching { SyncDirection.valueOf(direction) }.getOrDefault(SyncDirection.INTERCAMBIO),
    startedAt = startedAt, finishedAt = finishedAt,
    status = runCatching { SyncStatus.valueOf(status) }.getOrDefault(SyncStatus.EXITOSO),
    recordsSent = recordsSent, recordsReceived = recordsReceived, conflicts = conflicts,
    errorMessage = errorMessage
)
