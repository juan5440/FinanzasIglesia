package com.finanzasiglesia.data.repositories

import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.DepartmentRow
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.DepartmentAccess
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.MemberRole
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.model.defaultPermissionsFor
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
    suspend fun buildSession(userId: String, activeDepartmentId: String? = null): UserSession? {
        val user = authDao.getUserById(userId) ?: return null
        if (user.status != AccountStatus.ACTIVO.name) return null
        val church = churchDao.getById(user.churchId) ?: return null
        if (church.status != ChurchStatus.ACTIVA.name) return null
        val codes = permissionDao.getCodesForUser(userId)
        val memberships = memberDao.getByUser(userId)
        val departments = departmentDao.getRowsByChurch(user.churchId)
        return assembleSession(user, church, codes, memberships, departments, activeDepartmentId)
    }

    suspend fun buildContext(userId: String, activeDepartmentId: String? = null): UserContext? {
        val session = buildSession(userId, activeDepartmentId) ?: return null
        val scopedIds = if (session.isAdmin) {
            session.accessibleDepartmentIds
        } else {
            session.activeDepartmentId?.let(::setOf) ?: session.accessibleDepartmentIds
        }
        return UserContext(
            userId = session.userId,
            churchId = session.churchId,
            fullName = session.fullName,
            username = session.username,
            role = session.effectiveRole,
            permissions = session.permissions,
            departmentIds = scopedIds,
            churchName = session.churchName,
            activeDepartmentId = session.activeDepartmentId
        )
    }

    fun assembleSession(
        user: UserEntity,
        church: ChurchEntity,
        permissionCodes: List<String>,
        memberships: List<DepartmentMemberEntity>,
        departments: List<DepartmentRow>,
        preferredActiveDepartmentId: String? = null
    ): UserSession = Companion.assembleSession(
        user, church, permissionCodes, memberships, departments, preferredActiveDepartmentId
    )

    companion object {
        fun assembleSession(
            user: UserEntity,
            church: ChurchEntity,
            permissionCodes: List<String>,
            memberships: List<DepartmentMemberEntity>,
            departments: List<DepartmentRow>,
            preferredActiveDepartmentId: String? = null
        ): UserSession {
            val baseRole = UserRole.from(user.roleId)
            val accessible = resolveAccessibleDepartments(user.id, baseRole, memberships, departments)
            val resolvedActiveId = when {
                preferredActiveDepartmentId != null && accessible.any { it.departmentId == preferredActiveDepartmentId } ->
                    preferredActiveDepartmentId
                accessible.size == 1 -> accessible.first().departmentId
                else -> null
            }
            val activeAccess = accessible.firstOrNull { it.departmentId == resolvedActiveId }
            val effectiveRole = resolveEffectiveRole(baseRole, activeAccess?.role)
            val effectivePermissions = resolveEffectivePermissions(baseRole, permissionCodes, activeAccess?.role)

            return UserSession(
                userId = user.id,
                churchId = user.churchId,
                fullName = user.fullName,
                username = user.username,
                position = user.position,
                photoPath = user.photoPath,
                role = baseRole,
                permissions = effectivePermissions,
                accessibleDepartmentIds = accessible.map { it.departmentId }.toSet(),
                churchName = church.name,
                activeDepartmentId = activeAccess?.departmentId,
                activeDepartmentName = activeAccess?.departmentName,
                activeDepartmentRole = activeAccess?.role,
                effectiveRole = effectiveRole,
                accessibleDepartments = accessible
            )
        }

        fun resolveAccessibleDepartments(
            userId: String,
            baseRole: UserRole,
            memberships: List<DepartmentMemberEntity>,
            departments: List<DepartmentRow>
        ): List<DepartmentAccess> {
            val activeDepts = departments
                .map { it.department }
                .filter { it.status == DepartmentStatus.ACTIVO.name }
                .sortedBy { it.name.lowercase() }
            val membershipByDept = memberships.associateBy { it.departmentId }

            if (baseRole == UserRole.ADMIN_GENERAL) {
                return activeDepts.map { dept ->
                    val memberRole = membershipByDept[dept.id]?.let { MemberRole.from(it.role) }
                        ?: when (userId) {
                            dept.treasurerUserId -> MemberRole.TESORERO
                            dept.secretaryUserId -> MemberRole.SECRETARIO
                            else -> null
                        }
                    DepartmentAccess(
                        departmentId = dept.id,
                        departmentName = dept.name,
                        description = dept.description,
                        role = memberRole
                    )
                }
            }

            return activeDepts.mapNotNull { dept ->
                val explicitRole = membershipByDept[dept.id]?.let { MemberRole.from(it.role) }
                val leaderRole = when (userId) {
                    dept.treasurerUserId -> MemberRole.TESORERO
                    dept.secretaryUserId -> MemberRole.SECRETARIO
                    else -> null
                }
                val role = explicitRole ?: leaderRole ?: return@mapNotNull null
                DepartmentAccess(
                    departmentId = dept.id,
                    departmentName = dept.name,
                    description = dept.description,
                    role = role
                )
            }
        }

        fun resolveEffectiveRole(baseRole: UserRole, departmentRole: MemberRole?): UserRole {
            if (baseRole == UserRole.ADMIN_GENERAL) return UserRole.ADMIN_GENERAL
            return when (departmentRole) {
                MemberRole.TESORERO -> UserRole.TESORERO
                MemberRole.SECRETARIO -> UserRole.SECRETARIO
                MemberRole.MIEMBRO, null -> baseRole
            }
        }

        fun resolveEffectivePermissions(
            baseRole: UserRole,
            codes: List<String>,
            departmentRole: MemberRole?
        ): Set<PermissionCode> {
            if (baseRole == UserRole.ADMIN_GENERAL) return PermissionCode.entries.toSet()
            val configured = codes.mapNotNull { PermissionCode.from(it) }.toSet()
            if (departmentRole == null) return configured
            if (departmentRole == MemberRole.MIEMBRO) {
                return setOf(PermissionCode.VER_MOVIMIENTOS, PermissionCode.GENERAR_REPORTES)
            }
            val targetRole = departmentRole.toUserRole()
            if (targetRole == baseRole) return configured
            val extraGranted = configured - defaultPermissionsFor(baseRole)
            return defaultPermissionsFor(targetRole) + extraGranted
        }
    }
}
