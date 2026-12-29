package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.ReportPeriodPreset
import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.report.ReportBuilder
import com.finanzasiglesia.domain.report.ReportData
import com.finanzasiglesia.domain.report.ReportRequest
import com.finanzasiglesia.domain.repository.ChurchRepository
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.appRunCatching
import java.time.LocalDate
import javax.inject.Inject

class GenerateReportUseCase @Inject constructor(
    private val session: SessionRepository,
    private val churchRepository: ChurchRepository,
    private val departmentRepository: DepartmentRepository,
    private val fundRepository: FundRepository,
    private val transactionRepository: TransactionRepository
) {
    suspend operator fun invoke(
        scope: ReportScope,
        departmentId: String?,
        responsibleUserId: String?,
        startDate: LocalDate,
        endDate: LocalDate,
        preset: ReportPeriodPreset
    ): Result<ReportData> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.GENERAR_REPORTES)
        if (startDate > endDate) throw AppException("La fecha de inicio no puede ser posterior a la fecha de fin.")
        if (endDate.isAfter(startDate.plusYears(10))) throw AppException("El rango del reporte es demasiado amplio (máximo 10 años).")
        val church = churchRepository.getById(actor.churchId) ?: throw AppException("No se encontró la iglesia de la sesión.")
        val departments = departmentRepository.getDepartments(actor.churchId)
        val funds = fundRepository.getFunds(actor.churchId)
        val start = DateUtils.startOfDayUtc(startDate)
        val end = DateUtils.endOfDayUtc(endDate)
        val rangeTransactions = transactionRepository.getTransactionsBetween(actor.churchId, start, end)
        val priorTransactions = if (scope == ReportScope.ENCARGADO) {
            emptyList()
        } else {
            transactionRepository.getTransactionsBetween(actor.churchId, 0L, start - 1)
        }
        ReportBuilder.build(
            church = church,
            actor = actor,
            request = ReportRequest(
                scope = scope,
                departmentId = departmentId,
                responsibleUserId = responsibleUserId,
                startDate = start,
                endDate = end,
                preset = preset
            ),
            rangeTransactions = rangeTransactions,
            priorTransactions = priorTransactions,
            funds = funds,
            departments = departments,
            generatedAt = System.currentTimeMillis()
        )
    }
}
