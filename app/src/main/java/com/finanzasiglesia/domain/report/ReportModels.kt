package com.finanzasiglesia.domain.report

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.ReportPeriodPreset
import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.util.DateUtils

data class ReportRequest(
    val scope: ReportScope,
    val departmentId: String? = null,
    val responsibleUserId: String? = null,
    val startDate: Long,
    val endDate: Long,
    val preset: ReportPeriodPreset = ReportPeriodPreset.PERSONALIZADO
)

data class ReportSummary(
    val openingCents: Long?,
    val incomeCents: Long,
    val expenseCents: Long,
    val transferInCents: Long,
    val transferOutCents: Long,
    val netCents: Long?,
    val closingCents: Long?,
    val confirmedCount: Int,
    val correctedCount: Int,
    val annulledCount: Int
)

data class ReportCategoryTotal(
    val type: TransactionType,
    val name: String,
    val totalCents: Long,
    val count: Int
)

data class ReportFundTotal(
    val fundId: String,
    val fundName: String,
    val departmentName: String,
    val incomeCents: Long,
    val expenseCents: Long,
    val transferInCents: Long,
    val transferOutCents: Long,
    val netCents: Long
)

data class ReportData(
    val church: Church,
    val title: String,
    val scope: ReportScope,
    val scopeLabel: String,
    val periodLabel: String,
    val presetLabel: String,
    val startDate: Long,
    val endDate: Long,
    val generatedAt: Long,
    val generatedByName: String,
    val generatedByRole: String,
    val transactions: List<Transaction>,
    val summary: ReportSummary,
    val categoryTotals: List<ReportCategoryTotal>,
    val fundTotals: List<ReportFundTotal>,
    val elaboratedBy: String,
    val reviewedBy: String?,
    val authorizedBy: String?,
    val legalNote: String,
    val partialScopeNotice: String?
)

object ReportBuilder {
    const val LEGAL_NOTE =
        "Documento de control financiero interno. No constituye un libro contable legalizado ni sustituye la " +
            "contabilidad formal, los comprobantes tributarios (CCF/DTE) u otras obligaciones establecidas por la " +
            "legislación salvadoreña. Los montos están expresados en dólares de los Estados Unidos (USD). " +
            "La información debe ser revisada y validada por el contador o asesor fiscal de la iglesia."

    fun build(
        church: Church,
        actor: UserContext,
        request: ReportRequest,
        rangeTransactions: List<Transaction>,
        priorTransactions: List<Transaction>,
        funds: List<Fund>,
        departments: List<Department>,
        generatedAt: Long
    ): ReportData {
        if (request.startDate > request.endDate) {
            throw AppException("La fecha de inicio no puede ser posterior a la fecha de fin.")
        }
        val accessibleDeptIds: Set<String> =
            if (actor.isAdmin) departments.map { it.id }.toSet() else actor.departmentIds

        var scopeLabel: String
        var title: String
        var reviewedBy: String? = null
        var partialNotice: String? = null
        val scoped: List<Transaction>
        val includedFunds: List<Fund>

        when (request.scope) {
            ReportScope.DEPARTAMENTO -> {
                val deptId = request.departmentId ?: throw AppException("Seleccione el departamento del reporte.")
                if (!actor.isAdmin && deptId !in actor.departmentIds) {
                    throw AppException("No tiene acceso al departamento seleccionado.")
                }
                val dept = departments.firstOrNull { it.id == deptId }
                    ?: throw AppException("El departamento seleccionado no existe en la iglesia.")
                scoped = rangeTransactions.filter { it.departmentId == deptId }
                includedFunds = funds.filter { it.departmentId == deptId }
                scopeLabel = dept.name
                title = "Reporte por departamento"
                reviewedBy = dept.treasurerName
            }
            ReportScope.GENERAL -> {
                scoped = rangeTransactions.filter { it.departmentId in accessibleDeptIds }
                includedFunds = funds.filter { it.departmentId in accessibleDeptIds }
                scopeLabel = "Toda la iglesia"
                title = "Reporte general de ingresos y egresos"
                if (!actor.isAdmin && accessibleDeptIds.size < departments.size) {
                    scopeLabel = "Departamentos autorizados"
                    partialNotice = "Este reporte incluye únicamente los departamentos a los que el usuario tiene acceso."
                }
            }
            ReportScope.ENCARGADO -> {
                val userId = request.responsibleUserId ?: throw AppException("Seleccione al encargado del reporte.")
                scoped = rangeTransactions.filter {
                    it.responsibleUserId == userId && it.departmentId in accessibleDeptIds
                }
                val names = scoped.map { it.responsibleName }.distinct()
                val fallbackName = scoped.firstOrNull()?.responsibleName ?: "Encargado"
                includedFunds = emptyList()
                scopeLabel = when {
                    names.size == 1 -> names.first()
                    names.isEmpty() -> fallbackName
                    else -> names.joinToString(", ")
                }
                title = "Reporte por encargado"
                if (!actor.isAdmin && accessibleDeptIds.size < departments.size) {
                    partialNotice = "Este reporte incluye únicamente movimientos de los departamentos a los que el usuario tiene acceso."
                }
            }
        }

        val scopedSorted = scoped.sortedWith(compareBy<Transaction> { it.date }.thenBy { it.createdAt })
        val includesBalances = request.scope != ReportScope.ENCARGADO

        val confirmedScoped = scopedSorted.filter { it.status == TransactionStatus.CONFIRMADO }
        val income = confirmedScoped.filter { it.type == TransactionType.INGRESO }.sumOf { it.amountCents }
        val expense = confirmedScoped.filter { it.type == TransactionType.EGRESO }.sumOf { it.amountCents }
        val transferIn = confirmedScoped.filter { it.type == TransactionType.TRANSFERENCIA_ENTRADA }.sumOf { it.amountCents }
        val transferOut = confirmedScoped.filter { it.type == TransactionType.TRANSFERENCIA_SALIDA }.sumOf { it.amountCents }
        val net = income - expense + transferIn - transferOut

        val opening: Long?
        val closing: Long?
        if (includesBalances) {
            val fundIds = includedFunds.map { it.id }.toSet()
            val priorSigned = HashMap<String, Long>()
            priorTransactions.forEach { tx ->
                if (tx.status == TransactionStatus.CONFIRMADO && tx.fundId in fundIds) {
                    priorSigned[tx.fundId] = (priorSigned[tx.fundId] ?: 0L) + tx.signedAmountCents
                }
            }
            opening = includedFunds.sumOf { it.initialBalanceCents + (priorSigned[it.id] ?: 0L) }
            closing = opening + net
        } else {
            opening = null
            closing = null
        }

        val summary = ReportSummary(
            openingCents = opening,
            incomeCents = income,
            expenseCents = expense,
            transferInCents = transferIn,
            transferOutCents = transferOut,
            netCents = if (includesBalances) net else null,
            closingCents = closing,
            confirmedCount = scopedSorted.count { it.status == TransactionStatus.CONFIRMADO },
            correctedCount = scopedSorted.count { it.status == TransactionStatus.CORREGIDO },
            annulledCount = scopedSorted.count { it.status == TransactionStatus.ANULADO }
        )

        val categoryTotals = confirmedScoped
            .filter { it.type == TransactionType.INGRESO || it.type == TransactionType.EGRESO }
            .groupBy { it.type to (it.categoryName ?: "Sin categoría") }
            .map { (key, list) ->
                ReportCategoryTotal(
                    type = key.first,
                    name = key.second,
                    totalCents = list.sumOf { it.amountCents },
                    count = list.size
                )
            }
            .sortedWith(compareBy<ReportCategoryTotal> { if (it.type == TransactionType.INGRESO) 0 else 1 }.thenByDescending { it.totalCents })

        val fundTotals: List<ReportFundTotal> = if (includesBalances) {
            includedFunds.map { fund ->
                val list = confirmedScoped.filter { it.fundId == fund.id }
                val fIncome = list.filter { it.type == TransactionType.INGRESO }.sumOf { it.amountCents }
                val fExpense = list.filter { it.type == TransactionType.EGRESO }.sumOf { it.amountCents }
                val fIn = list.filter { it.type == TransactionType.TRANSFERENCIA_ENTRADA }.sumOf { it.amountCents }
                val fOut = list.filter { it.type == TransactionType.TRANSFERENCIA_SALIDA }.sumOf { it.amountCents }
                ReportFundTotal(
                    fundId = fund.id,
                    fundName = fund.name,
                    departmentName = fund.departmentName,
                    incomeCents = fIncome,
                    expenseCents = fExpense,
                    transferInCents = fIn,
                    transferOutCents = fOut,
                    netCents = fIncome - fExpense + fIn - fOut
                )
            }.sortedWith(compareBy<ReportFundTotal> { it.departmentName }.thenBy { it.fundName })
        } else {
            confirmedScoped
                .filter { it.fundId.isNotBlank() }
                .groupBy { it.fundId }
                .map { (fundId, list) ->
                    val fIncome = list.filter { it.type == TransactionType.INGRESO }.sumOf { it.amountCents }
                    val fExpense = list.filter { it.type == TransactionType.EGRESO }.sumOf { it.amountCents }
                    val fIn = list.filter { it.type == TransactionType.TRANSFERENCIA_ENTRADA }.sumOf { it.amountCents }
                    val fOut = list.filter { it.type == TransactionType.TRANSFERENCIA_SALIDA }.sumOf { it.amountCents }
                    ReportFundTotal(
                        fundId = fundId,
                        fundName = list.first().fundName,
                        departmentName = list.first().departmentName,
                        incomeCents = fIncome,
                        expenseCents = fExpense,
                        transferInCents = fIn,
                        transferOutCents = fOut,
                        netCents = fIncome - fExpense + fIn - fOut
                    )
                }
                .sortedWith(compareBy<ReportFundTotal> { it.departmentName }.thenBy { it.fundName })
        }

        val periodLabel = DateUtils.formatPeriod(
            DateUtils.toLocalDate(request.startDate),
            DateUtils.toLocalDate(request.endDate)
        )

        return ReportData(
            church = church,
            title = title,
            scope = request.scope,
            scopeLabel = scopeLabel,
            periodLabel = periodLabel,
            presetLabel = request.preset.label,
            startDate = request.startDate,
            endDate = request.endDate,
            generatedAt = generatedAt,
            generatedByName = actor.fullName,
            generatedByRole = actor.role.label,
            transactions = scopedSorted,
            summary = summary,
            categoryTotals = categoryTotals,
            fundTotals = fundTotals,
            elaboratedBy = "${actor.fullName} (${actor.role.label})",
            reviewedBy = reviewedBy,
            authorizedBy = null,
            legalNote = LEGAL_NOTE,
            partialScopeNotice = partialNotice
        )
    }
}
