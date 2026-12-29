package com.finanzasiglesia.domain.repository

import com.finanzasiglesia.domain.model.AccountingPeriod
import com.finanzasiglesia.domain.model.AuditLog
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentDraft
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.FundUpdateDraft
import com.finanzasiglesia.domain.model.PeriodDraft
import com.finanzasiglesia.domain.model.TransactionCategory
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserContext
import kotlinx.coroutines.flow.Flow

interface DepartmentRepository {
    fun observeDepartments(churchId: String): Flow<List<Department>>
    suspend fun getDepartments(churchId: String): List<Department>
    suspend fun getById(id: String): Department?
    suspend fun saveDepartment(actor: UserContext, draft: DepartmentDraft): Department
}

interface FundRepository {
    fun observeFunds(churchId: String): Flow<List<Fund>>
    suspend fun getFunds(churchId: String): List<Fund>
    fun observeFund(id: String): Flow<Fund?>
    suspend fun getFund(id: String): Fund?
    suspend fun createFund(actor: UserContext, departmentId: String, draft: FundDraft, initialBalanceCents: Long): Fund
    suspend fun updateFund(actor: UserContext, fundId: String, draft: FundUpdateDraft): Fund
}

interface CategoryRepository {
    fun observeCategories(churchId: String): Flow<List<TransactionCategory>>
    suspend fun createCategory(actor: UserContext, name: String, type: TransactionType): TransactionCategory
    suspend fun setCategoryActive(actor: UserContext, categoryId: String, active: Boolean): TransactionCategory
}

interface PeriodRepository {
    fun observePeriods(churchId: String): Flow<List<AccountingPeriod>>
    suspend fun getById(id: String): AccountingPeriod?
    suspend fun createPeriod(actor: UserContext, draft: PeriodDraft): AccountingPeriod
    suspend fun setPeriodStatus(actor: UserContext, periodId: String, closed: Boolean, reason: String?): AccountingPeriod
}

interface AuditRepository {
    fun observeAuditLogs(churchId: String, limit: Int = 500): Flow<List<AuditLog>>
}
