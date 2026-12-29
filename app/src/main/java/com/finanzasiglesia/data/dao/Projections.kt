package com.finanzasiglesia.data.dao

import androidx.room.Embedded
import com.finanzasiglesia.data.entities.AccountingPeriodEntity
import com.finanzasiglesia.data.entities.AuditLogEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.FundEntity
import com.finanzasiglesia.data.entities.TransactionEntity

data class DepartmentRow(
    @Embedded val department: DepartmentEntity,
    val secretaryName: String?,
    val treasurerName: String?
)

data class FundBalanceRow(
    @Embedded val fund: FundEntity,
    val departmentName: String,
    val totalIncomeCents: Long,
    val totalExpenseCents: Long,
    val transferInCents: Long,
    val transferOutCents: Long,
    val netMovementCents: Long
) {
    val balanceCents: Long get() = fund.initialBalanceCents + netMovementCents
}

data class TransactionRow(
    @Embedded val transaction: TransactionEntity,
    val fundName: String,
    val departmentName: String,
    val categoryName: String?,
    val responsibleName: String,
    val receiptCount: Int
)

data class AuditLogRow(
    @Embedded val log: AuditLogEntity,
    val userName: String?
)

object Sql {
    const val TX_DETAIL_SELECT = """
        SELECT t.*, f.name AS fundName, d.name AS departmentName, c.name AS categoryName,
               u.fullName AS responsibleName,
               (SELECT COUNT(*) FROM receipts r WHERE r.transactionId = t.id) AS receiptCount
        FROM transactions t
        INNER JOIN funds f ON f.id = t.fundId
        INNER JOIN departments d ON d.id = t.departmentId
        LEFT JOIN transaction_categories c ON c.id = t.categoryId
        INNER JOIN users u ON u.id = t.responsibleUserId
    """

    const val FUND_BALANCE_SELECT = """
        SELECT f.*, d.name AS departmentName,
               COALESCE((SELECT SUM(CASE
                   WHEN t.type IN ('INGRESO', 'TRANSFERENCIA_ENTRADA') THEN t.amountCents
                   WHEN t.type IN ('EGRESO', 'TRANSFERENCIA_SALIDA') THEN -t.amountCents
                   ELSE 0 END)
                   FROM transactions t WHERE t.fundId = f.id AND t.status = 'CONFIRMADO'), 0) AS netMovementCents,
               COALESCE((SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.fundId = f.id AND t.status = 'CONFIRMADO' AND t.type = 'INGRESO'), 0) AS totalIncomeCents,
               COALESCE((SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.fundId = f.id AND t.status = 'CONFIRMADO' AND t.type = 'EGRESO'), 0) AS totalExpenseCents,
               COALESCE((SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.fundId = f.id AND t.status = 'CONFIRMADO' AND t.type = 'TRANSFERENCIA_ENTRADA'), 0) AS transferInCents,
               COALESCE((SELECT SUM(t.amountCents) FROM transactions t
                   WHERE t.fundId = f.id AND t.status = 'CONFIRMADO' AND t.type = 'TRANSFERENCIA_SALIDA'), 0) AS transferOutCents
        FROM funds f
        INNER JOIN departments d ON d.id = f.departmentId
    """
}
