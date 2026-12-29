package com.finanzasiglesia.data.repositories

import androidx.room.withTransaction
import com.finanzasiglesia.data.dao.AuditDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.repository.AuditRepository
import com.finanzasiglesia.domain.repository.ChurchRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChurchRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val churchDao: ChurchDao,
    private val auditDao: AuditDao,
    private val auditWriter: AuditWriter,
    private val json: Json
) : ChurchRepository {
    override fun observeChurches(): Flow<List<Church>> = churchDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getById(id: String): Church? = churchDao.getById(id)?.toDomain()

    override suspend fun updateChurch(
        actor: UserContext,
        churchId: String,
        name: String,
        address: String,
        municipality: String,
        department: String,
        contactPhone: String,
        contactEmail: String,
        pastorName: String,
        active: Boolean
    ): Church {
        if (!actor.isAdmin) throw AppException("Solo el administrador general puede modificar los datos de la iglesia.")
        if (churchId != actor.churchId) throw AppException("No puede modificar otra iglesia.")
        val current = churchDao.getById(churchId) ?: throw AppException("Iglesia no encontrada.")
        val cleanName = name.trim()
        if (cleanName.length < 3) throw AppException("El nombre de la iglesia debe tener al menos 3 caracteres.")
        if (address.trim().isBlank()) throw AppException("La dirección es obligatoria.")
        if (municipality.trim().isBlank()) throw AppException("El municipio es obligatorio.")
        if (department.trim().isBlank()) throw AppException("El departamento es obligatorio.")
        val now = System.currentTimeMillis()
        val updated = current.copy(
            name = cleanName, address = address.trim(), municipality = municipality.trim(),
            department = department.trim(), contactPhone = contactPhone.trim(),
            contactEmail = contactEmail.trim(), pastorName = pastorName.trim(),
            status = if (active) ChurchStatus.ACTIVA.name else ChurchStatus.INACTIVA.name,
            updatedAt = now
        )
        db.withTransaction {
            churchDao.update(updated)
            auditWriter.log(
                churchId = churchId, userId = actor.userId, departmentId = null,
                action = "ACTUALIZAR_IGLESIA", entityType = "IGLESIA", entityId = churchId,
                beforeJson = json.encodeAudit(current), afterJson = json.encodeAudit(updated), now = now
            )
        }
        return updated.toDomain()
    }
}

@Singleton
class AuditRepositoryImpl @Inject constructor(
    private val auditDao: AuditDao
) : AuditRepository {
    override fun observeAuditLogs(churchId: String, limit: Int): Flow<List<com.finanzasiglesia.domain.model.AuditLog>> =
        auditDao.observeByChurch(churchId, limit).map { rows -> rows.map { it.toDomain() } }
}
