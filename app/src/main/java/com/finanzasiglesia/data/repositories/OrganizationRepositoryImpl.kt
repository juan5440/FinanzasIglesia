package com.finanzasiglesia.data.repositories

import androidx.room.withTransaction
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.CategoryDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.FundDao
import com.finanzasiglesia.data.dao.PeriodDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.entities.AccountingPeriodEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.FundEntity
import com.finanzasiglesia.data.entities.TransactionCategoryEntity
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.AccountingPeriod
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentDraft
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.FundUpdateDraft
import com.finanzasiglesia.domain.model.MemberRole
import com.finanzasiglesia.domain.model.PeriodDraft
import com.finanzasiglesia.domain.model.PeriodStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.TransactionCategory
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.repository.CategoryRepository
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DepartmentRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val departmentDao: DepartmentDao,
    private val memberDao: DepartmentMemberDao,
    private val authDao: AuthDao,
    private val auditWriter: AuditWriter,
    private val json: Json
) : DepartmentRepository {

    override fun observeDepartments(churchId: String): Flow<List<Department>> =
        departmentDao.observeByChurch(churchId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getDepartments(churchId: String): List<Department> =
        departmentDao.getRowsByChurch(churchId).map { it.toDomain() }

    override suspend fun getById(id: String): Department? = departmentDao.getRowById(id)?.toDomain()

    override suspend fun saveDepartment(actor: UserContext, draft: DepartmentDraft): Department {
        actor.require(PermissionCode.ADMINISTRAR_DEPARTAMENTOS)
        val name = draft.name.trim()
        if (name.length < 3) throw AppException("El nombre del departamento debe tener al menos 3 caracteres.")
        if (draft.secretaryUserId != null && draft.secretaryUserId == draft.treasurerUserId) {
            throw AppException("El secretario/a y el tesorero/a deben ser personas diferentes.")
        }
        val secretary = draft.secretaryUserId?.let { uid ->
            val user = authDao.getUserById(uid) ?: throw AppException("El secretario/a seleccionado no existe.")
            if (user.churchId != actor.churchId) throw AppException("El secretario/a debe pertenecer a la misma iglesia.")
            if (user.status != AccountStatus.ACTIVO.name) throw AppException("El secretario/a seleccionado está inactivo.")
            if (user.roleId != UserRole.SECRETARIO.name) throw AppException("El secretario/a debe tener el rol Secretario/a.")
            user
        }
        val treasurer = draft.treasurerUserId?.let { uid ->
            val user = authDao.getUserById(uid) ?: throw AppException("El tesorero/a seleccionado no existe.")
            if (user.churchId != actor.churchId) throw AppException("El tesorero/a debe pertenecer a la misma iglesia.")
            if (user.status != AccountStatus.ACTIVO.name) throw AppException("El tesorero/a seleccionado está inactivo.")
            if (user.roleId != UserRole.TESORERO.name) throw AppException("El tesorero/a debe tener el rol Tesorero/a.")
            user
        }
        val now = System.currentTimeMillis()

        if (draft.id == null) {
            if (departmentDao.countByName(actor.churchId, name, "") > 0) {
                throw AppException("Ya existe un departamento con ese nombre en la iglesia.")
            }
            val entity = DepartmentEntity(
                id = UUID.randomUUID().toString(), churchId = actor.churchId, name = name,
                description = draft.description.trim(),
                secretaryUserId = secretary?.id, treasurerUserId = treasurer?.id,
                status = draft.status.name, createdAt = now, updatedAt = now, updatedBy = actor.userId
            )
            db.withTransaction {
                departmentDao.insert(entity)
                syncLeaders(actor.churchId, entity.id, previous = emptySet(), secretary?.id, treasurer?.id, now)
                auditWriter.log(
                    churchId = actor.churchId, userId = actor.userId, departmentId = entity.id,
                    action = "CREAR_DEPARTAMENTO", entityType = "DEPARTAMENTO", entityId = entity.id,
                    afterJson = json.encodeAudit(entity), now = now
                )
            }
            return departmentDao.getRowById(entity.id)!!.toDomain()
        }

        val current = departmentDao.getById(draft.id) ?: throw AppException("Departamento no encontrado.")
        if (current.churchId != actor.churchId) throw AppException("No puede modificar un departamento de otra iglesia.")
        actor.requireDepartment(current.id)
        if (departmentDao.countByName(actor.churchId, name, current.id) > 0) {
            throw AppException("Ya existe otro departamento con ese nombre en la iglesia.")
        }
        val updated = current.copy(
            name = name, description = draft.description.trim(),
            secretaryUserId = secretary?.id, treasurerUserId = treasurer?.id,
            status = draft.status.name, updatedAt = now, updatedBy = actor.userId
        )
        db.withTransaction {
            departmentDao.update(updated)
            val previous = setOfNotNull(current.secretaryUserId, current.treasurerUserId)
            syncLeaders(actor.churchId, current.id, previous, secretary?.id, treasurer?.id, now)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = current.id,
                action = "ACTUALIZAR_DEPARTAMENTO", entityType = "DEPARTAMENTO", entityId = current.id,
                beforeJson = json.encodeAudit(current), afterJson = json.encodeAudit(updated), now = now
            )
        }
        return departmentDao.getRowById(current.id)!!.toDomain()
    }

    private suspend fun syncLeaders(
        churchId: String,
        departmentId: String,
        previous: Set<String>,
        secretaryId: String?,
        treasurerId: String?,
        now: Long
    ) {
        val targets = linkedMapOf<String, MemberRole>()
        secretaryId?.let { targets[it] = MemberRole.SECRETARIO }
        treasurerId?.let { targets[it] = MemberRole.TESORERO }
        (previous - targets.keys).forEach { oldUserId ->
            memberDao.delete(departmentId, oldUserId)
        }
        targets.forEach { (userId, role) ->
            val existing = memberDao.getMembership(departmentId, userId)
            if (existing == null) {
                memberDao.insert(
                    DepartmentMemberEntity(
                        id = UUID.randomUUID().toString(), churchId = churchId, departmentId = departmentId,
                        userId = userId, role = role.name, joinedAt = now, updatedAt = now
                    )
                )
            } else if (existing.role != role.name) {
                memberDao.update(existing.copy(role = role.name, updatedAt = now))
            }
        }
    }
}

@Singleton
class FundRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val fundDao: FundDao,
    private val departmentDao: DepartmentDao,
    private val auditWriter: AuditWriter,
    private val json: Json
) : FundRepository {

    override fun observeFunds(churchId: String): Flow<List<Fund>> =
        fundDao.observeByChurch(churchId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getFunds(churchId: String): List<Fund> =
        fundDao.getByChurch(churchId).map { it.toDomain() }

    override fun observeFund(id: String): Flow<Fund?> =
        fundDao.observeBalanceById(id).map { it?.toDomain() }

    override suspend fun getFund(id: String): Fund? = fundDao.getBalanceById(id)?.toDomain()

    override suspend fun createFund(actor: UserContext, departmentId: String, draft: FundDraft, initialBalanceCents: Long): Fund {
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        actor.requireDepartment(departmentId)
        if (initialBalanceCents < 0) throw AppException("El saldo inicial no puede ser negativo.")
        val department = departmentDao.getById(departmentId) ?: throw AppException("Departamento no encontrado.")
        if (department.churchId != actor.churchId) throw AppException("El departamento no pertenece a su iglesia.")
        if (department.status != DepartmentStatus.ACTIVO.name) throw AppException("No se pueden crear fondos en un departamento inactivo.")
        val name = draft.name.trim()
        if (name.length < 3) throw AppException("El nombre del fondo debe tener al menos 3 caracteres.")
        if (fundDao.countByName(departmentId, name, "") > 0) {
            throw AppException("Ya existe un fondo con ese nombre en el departamento.")
        }
        val now = System.currentTimeMillis()
        val entity = FundEntity(
            id = UUID.randomUUID().toString(), churchId = actor.churchId, departmentId = departmentId,
            name = name, description = draft.description.trim(), initialBalanceCents = initialBalanceCents,
            status = FundStatus.ACTIVO.name, createdAt = now, updatedAt = now, updatedBy = actor.userId
        )
        db.withTransaction {
            fundDao.insert(entity)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = departmentId,
                action = "CREAR_FONDO", entityType = "FONDO", entityId = entity.id,
                afterJson = json.encodeAudit(entity), now = now
            )
        }
        return fundDao.getBalanceById(entity.id)?.toDomain() ?: throw AppException("No se pudo cargar el fondo creado.")
    }

    override suspend fun updateFund(actor: UserContext, fundId: String, draft: FundUpdateDraft): Fund {
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        val current = fundDao.getById(fundId) ?: throw AppException("Fondo no encontrado.")
        if (current.churchId != actor.churchId) throw AppException("No puede modificar un fondo de otra iglesia.")
        actor.requireDepartment(current.departmentId)
        val name = draft.name.trim()
        if (name.length < 3) throw AppException("El nombre del fondo debe tener al menos 3 caracteres.")
        if (fundDao.countByName(current.departmentId, name, fundId) > 0) {
            throw AppException("Ya existe otro fondo con ese nombre en el departamento.")
        }
        val now = System.currentTimeMillis()
        val updated = current.copy(
            name = name, description = draft.description.trim(), status = draft.status.name,
            updatedAt = now, updatedBy = actor.userId
        )
        db.withTransaction {
            fundDao.update(updated)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = current.departmentId,
                action = "ACTUALIZAR_FONDO", entityType = "FONDO", entityId = fundId,
                beforeJson = json.encodeAudit(current), afterJson = json.encodeAudit(updated), now = now
            )
        }
        return fundDao.getBalanceById(fundId)?.toDomain() ?: throw AppException("No se pudo cargar el fondo actualizado.")
    }
}

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val categoryDao: CategoryDao,
    private val auditWriter: AuditWriter,
    private val json: Json
) : CategoryRepository {
    override fun observeCategories(churchId: String): Flow<List<TransactionCategory>> =
        categoryDao.observeByChurch(churchId).map { list -> list.map { it.toDomain() } }

    override suspend fun createCategory(actor: UserContext, name: String, type: TransactionType): TransactionCategory {
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        if (type == TransactionType.TRANSFERENCIA_ENTRADA || type == TransactionType.TRANSFERENCIA_SALIDA) {
            throw AppException("Las transferencias no usan categorías.")
        }
        val clean = name.trim()
        if (clean.length < 3) throw AppException("El nombre de la categoría debe tener al menos 3 caracteres.")
        val existing = categoryDao.getByChurch(actor.churchId)
        if (existing.any { it.type == type.name && it.name.equals(clean, ignoreCase = true) }) {
            throw AppException("Ya existe una categoría de ${type.label.lowercase()} con ese nombre.")
        }
        val now = System.currentTimeMillis()
        val entity = TransactionCategoryEntity(
            id = UUID.randomUUID().toString(), churchId = actor.churchId, name = clean,
            type = type.name, isDefault = false, active = true, createdAt = now, updatedAt = now
        )
        db.withTransaction {
            categoryDao.insert(entity)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = null,
                action = "CREAR_CATEGORIA", entityType = "CATEGORIA", entityId = entity.id,
                afterJson = json.encodeAudit(entity), now = now
            )
        }
        return entity.toDomain()
    }

    override suspend fun setCategoryActive(actor: UserContext, categoryId: String, active: Boolean): TransactionCategory {
        actor.require(PermissionCode.ADMINISTRAR_FONDOS)
        val current = categoryDao.getById(categoryId) ?: throw AppException("Categoría no encontrada.")
        if (current.churchId != actor.churchId) throw AppException("No puede modificar una categoría de otra iglesia.")
        if (current.active == active) return current.toDomain()
        val now = System.currentTimeMillis()
        val updated = current.copy(active = active, updatedAt = now)
        db.withTransaction {
            categoryDao.update(updated)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = null,
                action = if (active) "ACTIVAR_CATEGORIA" else "DESACTIVAR_CATEGORIA",
                entityType = "CATEGORIA", entityId = categoryId,
                beforeJson = json.encodeAudit(current), afterJson = json.encodeAudit(updated), now = now
            )
        }
        return updated.toDomain()
    }
}

@Singleton
class PeriodRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val periodDao: PeriodDao,
    private val auditWriter: AuditWriter,
    private val json: Json
) : PeriodRepository {

    override fun observePeriods(churchId: String): Flow<List<AccountingPeriod>> =
        periodDao.observeByChurch(churchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getById(id: String): AccountingPeriod? = periodDao.getById(id)?.toDomain()

    override suspend fun createPeriod(actor: UserContext, draft: PeriodDraft): AccountingPeriod {
        requireAdmin(actor)
        val name = draft.name.trim()
        if (name.length < 3) throw AppException("El nombre del período debe tener al menos 3 caracteres.")
        if (draft.startDate > draft.endDate) throw AppException("La fecha de inicio no puede ser posterior a la fecha de fin.")
        val overlap = periodDao.getOverlapping(actor.churchId, draft.startDate, draft.endDate, "")
        if (overlap.isNotEmpty()) {
            throw AppException("El período se superpone con \"${overlap.first().name}\". Los períodos no pueden solaparse.")
        }
        val now = System.currentTimeMillis()
        val entity = AccountingPeriodEntity(
            id = UUID.randomUUID().toString(), churchId = actor.churchId, name = name,
            startDate = draft.startDate, endDate = draft.endDate, status = PeriodStatus.ABIERTO.name,
            createdAt = now, updatedAt = now, updatedBy = actor.userId
        )
        db.withTransaction {
            periodDao.insert(entity)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = null,
                action = "CREAR_PERIODO", entityType = "PERIODO", entityId = entity.id,
                afterJson = json.encodeAudit(entity), now = now
            )
        }
        return entity.toDomain()
    }

    override suspend fun setPeriodStatus(actor: UserContext, periodId: String, closed: Boolean, reason: String?): AccountingPeriod {
        requireAdmin(actor)
        val current = periodDao.getById(periodId) ?: throw AppException("Período no encontrado.")
        if (current.churchId != actor.churchId) throw AppException("No puede modificar un período de otra iglesia.")
        val targetStatus = if (closed) PeriodStatus.CERRADO else PeriodStatus.ABIERTO
        if (current.status == targetStatus.name) return current.toDomain()
        val cleanReason = reason?.trim().orEmpty()
        if (!closed && cleanReason.length < 5) {
            throw AppException("Para reabrir un período debe indicar el motivo (mínimo 5 caracteres).")
        }
        if (!closed) {
            val overlap = periodDao.getOverlapping(actor.churchId, current.startDate, current.endDate, current.id)
                .filter { it.status == PeriodStatus.ABIERTO.name }
            if (overlap.isNotEmpty()) {
                throw AppException("No se puede reabrir: se superpone con el período abierto \"${overlap.first().name}\".")
            }
        }
        val now = System.currentTimeMillis()
        val updated = current.copy(status = targetStatus.name, updatedAt = now, updatedBy = actor.userId)
        db.withTransaction {
            periodDao.update(updated)
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = null,
                action = if (closed) "CERRAR_PERIODO" else "REABRIR_PERIODO",
                entityType = "PERIODO", entityId = periodId,
                beforeJson = json.encodeAudit(current), afterJson = json.encodeAudit(updated),
                reason = cleanReason.ifBlank { if (closed) "Cierre de período financiero" else "Reapertura de período" },
                now = now
            )
        }
        return updated.toDomain()
    }

    private fun requireAdmin(actor: UserContext) {
        if (!actor.isAdmin) throw AppException("Solo el administrador general puede administrar los períodos financieros.")
    }
}
