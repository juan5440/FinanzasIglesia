package com.finanzasiglesia.data.repositories

import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import javax.inject.Inject
import javax.inject.Singleton

/** Construye la sesión y el contexto de autorización a partir de la base local. */
@Singleton
class SessionBuilder @Inject constructor(
    private val churchDao: ChurchDao,
    private val authDao: AuthDao,
    private val permissionDao: PermissionDao,
    private val departmentDao: DepartmentDao,
    private val memberDao: DepartmentMemberDao
) {
    suspend fun buildSession(userId: String): UserSession? {
        val user = authDao.getUserById(userId) ?: return null
        if (user.status != AccountStatus.ACTIVO.name) return null
        val church = churchDao.getById(user.churchId) ?: return null
        if (church.status != ChurchStatus.ACTIVA.name) return null
        val codes = permissionDao.getCodesForUser(userId)
        val memberDeptIds = memberDao.getDepartmentIdsByUser(userId)
        val allDeptIds = departmentDao.getRowsByChurch(user.churchId).map { it.department.id }
        return assembleSession(user, church, codes, memberDeptIds, allDeptIds)
    }

    suspend fun buildContext(userId: String): UserContext? {
        val user = authDao.getUserById(userId) ?: return null
        if (user.status != AccountStatus.ACTIVO.name) return null
        val church = churchDao.getById(user.churchId) ?: return null
        if (church.status != ChurchStatus.ACTIVA.name) return null
        val codes = permissionDao.getCodesForUser(userId)
        val memberDeptIds = memberDao.getDepartmentIdsByUser(userId)
        val allDeptIds = departmentDao.getRowsByChurch(user.churchId).map { it.department.id }
        val role = UserRole.from(user.roleId)
        val permissions = permissionsFor(role, codes)
        return UserContext(
            userId = user.id,
            churchId = user.churchId,
            fullName = user.fullName,
            username = user.username,
            role = role,
            permissions = permissions,
            departmentIds = if (role == UserRole.ADMIN_GENERAL) allDeptIds.toSet() else memberDeptIds.toSet(),
            churchName = church.name
        )
    }

    fun assembleSession(
        user: UserEntity,
        church: ChurchEntity,
        permissionCodes: List<String>,
        memberDeptIds: List<String>,
        allDeptIds: List<String>
    ): UserSession {
        val role = UserRole.from(user.roleId)
        return UserSession(
            userId = user.id,
            churchId = user.churchId,
            fullName = user.fullName,
            username = user.username,
            position = user.position,
            photoPath = user.photoPath,
            role = role,
            permissions = permissionsFor(role, permissionCodes),
            accessibleDepartmentIds = if (role == UserRole.ADMIN_GENERAL) allDeptIds.toSet() else memberDeptIds.toSet(),
            churchName = church.name
        )
    }

    fun permissionsFor(role: UserRole, codes: List<String>): Set<PermissionCode> =
        if (role == UserRole.ADMIN_GENERAL) PermissionCode.entries.toSet()
        else codes.mapNotNull { PermissionCode.from(it) }.toSet()

    @Suppress("unused")
    private fun unusedDepartmentReference(department: DepartmentEntity) = department.id
}
