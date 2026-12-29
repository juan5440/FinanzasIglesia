package com.finanzasiglesia.data.repositories

import androidx.room.withTransaction
import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.database.AppDatabase
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.data.entities.UserPermissionEntity
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserDraft
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.defaultPermissionsFor
import com.finanzasiglesia.domain.repository.UserRepository
import com.finanzasiglesia.util.normalizedUsername
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val authDao: AuthDao,
    private val permissionDao: PermissionDao,
    private val departmentDao: DepartmentDao,
    private val auditWriter: AuditWriter,
    private val json: Json
) : UserRepository {

    override fun observeUsers(churchId: String): Flow<List<User>> = combine(
        authDao.observeUsersByChurch(churchId),
        permissionDao.observeAllForChurch(churchId)
    ) { users, permissions ->
        val grouped = permissions.groupBy({ it.userId }, { it.permissionCode })
        users.map { it.toDomainWith(grouped[it.id].orEmpty()) }
    }

    override suspend fun getUser(id: String): User? {
        val entity = authDao.getUserById(id) ?: return null
        val permissions = permissionDao.getCodesForUser(id)
        return entity.toDomainWith(permissions)
    }

    override suspend fun createUser(
        actor: UserContext,
        draft: UserDraft,
        passwordHash: String,
        pinHash: String?
    ): User {
        actor.require(PermissionCode.ADMINISTRAR_USUARIOS)
        val username = draft.username.normalizedUsername()
        val fullName = draft.fullName.trim()
        if (fullName.length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        if (username.isBlank()) throw AppException("El nombre de usuario es obligatorio.")
        val role = draft.role
        val permissions = effectivePermissions(role, draft.permissions)
        val now = System.currentTimeMillis()
        val entity = UserEntity(
            id = UUID.randomUUID().toString(),
            churchId = actor.churchId,
            fullName = fullName,
            photoPath = null,
            position = draft.position.trim().ifBlank { role.label },
            username = username,
            passwordHash = passwordHash,
            pinHash = pinHash,
            roleId = role.name,
            status = draft.status.name,
            failedAttempts = 0,
            lockedUntil = 0L,
            lastAccessAt = 0L,
            createdAt = now,
            updatedAt = now
        )
        db.withTransaction {
            if (authDao.countByUsernameExcluding(username, "") > 0) {
                throw AppException("El usuario \"$username\" ya existe. Elija otro nombre de usuario.")
            }
            authDao.insertUser(entity)
            permissionDao.insertAll(permissions.map { UserPermissionEntity(entity.id, it.name, true) })
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = null,
                action = "CREAR_USUARIO", entityType = "USUARIO", entityId = entity.id,
                afterJson = auditJson(entity, permissions), now = now
            )
        }
        return entity.toDomainWith(permissions.map { it.name })
    }

    override suspend fun updateUser(
        actor: UserContext,
        userId: String,
        draft: UserDraft,
        newPasswordHash: String?,
        newPinHash: String?,
        removePin: Boolean
    ): User {
        actor.require(PermissionCode.ADMINISTRAR_USUARIOS)
        val current = authDao.getUserById(userId) ?: throw AppException("Usuario no encontrado.")
        if (current.churchId != actor.churchId) throw AppException("El usuario no pertenece a su iglesia.")
        val username = draft.username.normalizedUsername()
        val fullName = draft.fullName.trim()
        if (fullName.length < 3) throw AppException("El nombre completo debe tener al menos 3 caracteres.")
        if (username.isBlank()) throw AppException("El nombre de usuario es obligatorio.")
        val newRole = draft.role
        val newStatus = draft.status
        val currentRole = UserRole.from(current.roleId)
        val newPermissions = effectivePermissions(newRole, draft.permissions)
        val roleChanged = newRole != currentRole
        val now = System.currentTimeMillis()

        if (current.id == actor.userId && (newRole != UserRole.ADMIN_GENERAL || newStatus != AccountStatus.ACTIVO)) {
            throw AppException("No puede desactivar su propia cuenta ni cambiar su rol de administrador.")
        }
        val updated = current.copy(
            fullName = fullName,
            position = draft.position.trim().ifBlank { newRole.label },
            username = username,
            roleId = newRole.name,
            status = newStatus.name,
            passwordHash = newPasswordHash ?: current.passwordHash,
            pinHash = if (removePin) null else (newPinHash ?: current.pinHash),
            failedAttempts = if (newPasswordHash != null) 0 else current.failedAttempts,
            lockedUntil = if (newPasswordHash != null) 0L else current.lockedUntil,
            updatedAt = now
        )
        val beforePermissions = permissionDao.getCodesForUser(userId).mapNotNull { PermissionCode.from(it) }.toSet()

        db.withTransaction {
            if (authDao.countByUsernameExcluding(username, userId) > 0) {
                throw AppException("El usuario \"$username\" ya existe. Elija otro nombre de usuario.")
            }
            val removesActiveAdmin = currentRole == UserRole.ADMIN_GENERAL &&
                current.status == AccountStatus.ACTIVO.name &&
                (newRole != UserRole.ADMIN_GENERAL || newStatus != AccountStatus.ACTIVO)
            if (removesActiveAdmin && authDao.countOtherActiveAdmins(current.churchId, current.id) == 0) {
                throw AppException("Debe existir al menos un administrador general activo en la iglesia.")
            }
            if ((roleChanged || newStatus != AccountStatus.ACTIVO) && departmentDao.countLeaderAssignments(userId) > 0) {
                throw AppException("El usuario es secretario/a o tesorero/a de un departamento. Reasígnelo antes de cambiar su rol o inactivarlo.")
            }
            authDao.updateUser(updated)
            permissionDao.clearForUser(userId)
            permissionDao.insertAll(newPermissions.map { UserPermissionEntity(userId, it.name, true) })
            auditWriter.log(
                churchId = actor.churchId, userId = actor.userId, departmentId = null,
                action = "ACTUALIZAR_USUARIO", entityType = "USUARIO", entityId = userId,
                beforeJson = auditJson(current, beforePermissions),
                afterJson = auditJson(updated, newPermissions),
                reason = if (newPasswordHash != null) "Actualización de datos y restablecimiento de contraseña" else "Actualización de datos",
                now = now
            )
        }
        return updated.toDomainWith(newPermissions.map { it.name })
    }

    private fun effectivePermissions(role: UserRole, requested: Set<PermissionCode>?): Set<PermissionCode> =
        if (role == UserRole.ADMIN_GENERAL) PermissionCode.entries.toSet()
        else (requested ?: defaultPermissionsFor(role)).toSet()

    private fun UserEntity.toDomainWith(permissionCodes: List<String>): User =
        toDomain(permissionCodes.mapNotNull { PermissionCode.from(it) }.toSet())

    private fun auditJson(user: UserEntity, permissions: Set<PermissionCode>): String {
        val permissionsArray: JsonArray = buildJsonArray { permissions.sortedBy { it.name }.forEach { add(JsonPrimitive(it.name)) } }
        return buildJsonObject {
            put("id", user.id)
            put("fullName", user.fullName)
            put("username", user.username)
            put("position", user.position)
            put("role", user.roleId)
            put("status", user.status)
            put("hasPin", user.pinHash != null)
            put("permissions", permissionsArray)
        }.toString()
    }
}
