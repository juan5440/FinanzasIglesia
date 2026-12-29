package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.data.dao.DepartmentRow
import com.finanzasiglesia.data.entities.ChurchEntity
import com.finanzasiglesia.data.entities.DepartmentEntity
import com.finanzasiglesia.data.entities.DepartmentMemberEntity
import com.finanzasiglesia.data.entities.UserEntity
import com.finanzasiglesia.data.repositories.SessionBuilder
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.MemberRole
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.RegisterDepartmentDraft
import com.finanzasiglesia.domain.model.RegisterRequest
import com.finanzasiglesia.domain.model.SetupRequest
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.model.defaultPermissionsFor
import com.finanzasiglesia.domain.repository.AuthRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationAndDepartmentIsolationTest {

    private class RecordingAuthRepository : AuthRepository {
        var lastRegisterRequest: RegisterRequest? = null

        override suspend fun login(username: String, credential: String): UserSession = error("No usado")
        override suspend fun registerUser(request: RegisterRequest, switchSession: Boolean): UserSession {
            lastRegisterRequest = request
            return UserSession(
                userId = "u1",
                churchId = "c1",
                fullName = request.fullName,
                username = request.username,
                position = request.position,
                photoPath = null,
                role = request.role,
                permissions = defaultPermissionsFor(request.role),
                accessibleDepartmentIds = setOf("d1"),
                churchName = request.churchName
            )
        }
        override suspend fun logout() {}
        override suspend fun setupChurch(request: SetupRequest, switchSession: Boolean): UserSession = error("No usado")
        override suspend fun updateOwnProfile(fullName: String, position: String, photoPath: String?, newPin: String?, removePin: Boolean): UserSession = error("No usado")
        override suspend fun changeOwnPassword(currentPassword: String, newPassword: String) {}
    }

    @Test
    fun `registro unico valida campos y permite multiples departamentos con distintos cargos`() = runTest {
        val repo = RecordingAuthRepository()
        val useCase = RegisterUserUseCase(repo)

        val noDepts = useCase(
            RegisterRequest(
                fullName = "Juan Pérez",
                username = "juan.perez",
                password = "Clave1234",
                pin = null,
                churchId = null,
                churchName = "Iglesia Central",
                pastorName = "Pastor Mateo",
                role = UserRole.TESORERO,
                position = "",
                departments = emptyList()
            )
        )
        assertTrue(noDepts.isFailure)

        val dupDepts = useCase(
            RegisterRequest(
                fullName = "Juan Pérez",
                username = "juan.perez",
                password = "Clave1234",
                pin = null,
                churchId = null,
                churchName = "Iglesia Central",
                pastorName = "Pastor Mateo",
                role = UserRole.TESORERO,
                position = "",
                departments = listOf(
                    RegisterDepartmentDraft(name = "Jóvenes", role = MemberRole.TESORERO),
                    RegisterDepartmentDraft(name = "jóvenes", role = MemberRole.SECRETARIO)
                )
            )
        )
        assertTrue(dupDepts.isFailure)

        val missingPastor = useCase(
            RegisterRequest(
                fullName = "Juan Pérez",
                username = "juan.perez",
                password = "Clave1234",
                pin = null,
                churchId = null,
                churchName = "Iglesia Central",
                pastorName = "",
                role = UserRole.TESORERO,
                position = "",
                departments = listOf(RegisterDepartmentDraft(name = "Jóvenes", role = MemberRole.TESORERO))
            )
        )
        assertTrue(missingPastor.isFailure)

        val valid = useCase(
            RegisterRequest(
                fullName = "  Juan Pérez  ",
                username = "  Juan.Perez ",
                password = "Clave1234",
                pin = "246813",
                churchId = null,
                churchName = " Iglesia Central ",
                pastorName = " Pastor Mateo ",
                role = UserRole.TESORERO,
                position = "",
                departments = listOf(
                    RegisterDepartmentDraft(name = "Jóvenes", role = MemberRole.TESORERO),
                    RegisterDepartmentDraft(name = "Damas", role = MemberRole.SECRETARIO)
                )
            )
        )
        assertTrue(valid.isSuccess)
        val saved = repo.lastRegisterRequest!!
        assertEquals("juan.perez", saved.username)
        assertEquals("Iglesia Central", saved.churchName)
        assertEquals("Pastor Mateo", saved.pastorName)
        assertEquals("Tesorero/a", saved.position)
        assertEquals(2, saved.departments.size)
        assertEquals(MemberRole.TESORERO, saved.departments[0].role)
        assertEquals(MemberRole.SECRETARIO, saved.departments[1].role)
    }

    @Test
    fun `sesion multidepartamento separa permisos por departamento y exige seleccion al iniciar`() {
        val church = ChurchEntity(
            id = "c1", name = "Iglesia Central", address = "", municipality = "", department = "",
            contactPhone = "", contactEmail = "", pastorName = "Pastor Mateo",
            status = ChurchStatus.ACTIVA.name, createdAt = 1L, updatedAt = 1L
        )
        val user = UserEntity(
            id = "u1", churchId = "c1", fullName = "María López", photoPath = null,
            position = "Líder", username = "maria.lopez", passwordHash = "hash", pinHash = null,
            roleId = UserRole.SECRETARIO.name, status = AccountStatus.ACTIVO.name,
            failedAttempts = 0, lockedUntil = 0L, lastAccessAt = 0L, createdAt = 1L, updatedAt = 1L
        )
        val d1 = DepartmentRow(
            department = DepartmentEntity(
                id = "d1", churchId = "c1", name = "Jóvenes", description = "",
                secretaryUserId = "u1", treasurerUserId = null, status = DepartmentStatus.ACTIVO.name,
                createdAt = 1L, updatedAt = 1L, updatedBy = "u1"
            ),
            secretaryName = "María López",
            treasurerName = null
        )
        val d2 = DepartmentRow(
            department = DepartmentEntity(
                id = "d2", churchId = "c1", name = "Damas", description = "",
                secretaryUserId = null, treasurerUserId = "u1", status = DepartmentStatus.ACTIVO.name,
                createdAt = 1L, updatedAt = 1L, updatedBy = "u1"
            ),
            secretaryName = null,
            treasurerName = "María López"
        )
        val memberships = listOf(
            DepartmentMemberEntity("m1", "c1", "d1", "u1", MemberRole.SECRETARIO.name, 1L, 1L),
            DepartmentMemberEntity("m2", "c1", "d2", "u1", MemberRole.TESORERO.name, 1L, 1L)
        )
        val secCodes = defaultPermissionsFor(UserRole.SECRETARIO).map { it.name }

        // Sin departamento activo: requiere selección cuando tiene 2+ departamentos.
        val pendingSelection = SessionBuilder.assembleSession(
            user = user, church = church, permissionCodes = secCodes,
            memberships = memberships, departments = listOf(d1, d2),
            preferredActiveDepartmentId = null
        )
        assertNull(pendingSelection.activeDepartmentId)
        assertEquals(2, pendingSelection.accessibleDepartments.size)

        // Al elegir Jóvenes (Secretario/a): puede registrar entradas y salidas, pero no administrar fondos.
        val inJovenes = SessionBuilder.assembleSession(
            user = user, church = church, permissionCodes = secCodes,
            memberships = memberships, departments = listOf(d1, d2),
            preferredActiveDepartmentId = "d1"
        )
        assertEquals("d1", inJovenes.activeDepartmentId)
        assertEquals(UserRole.SECRETARIO, inJovenes.effectiveRole)
        assertTrue(inJovenes.can(PermissionCode.REGISTRAR_EGRESOS))
        assertFalse(inJovenes.can(PermissionCode.ADMINISTRAR_FONDOS))
        assertEquals(setOf("d1"), inJovenes.scopedDepartmentIds)

        // Al elegir Damas (Tesorero/a): recibe permisos de tesorero/a en Damas.
        val inDamas = SessionBuilder.assembleSession(
            user = user, church = church, permissionCodes = secCodes,
            memberships = memberships, departments = listOf(d1, d2),
            preferredActiveDepartmentId = "d2"
        )
        assertEquals("d2", inDamas.activeDepartmentId)
        assertEquals(UserRole.TESORERO, inDamas.effectiveRole)
        assertTrue(inDamas.can(PermissionCode.REGISTRAR_EGRESOS))
        assertTrue(inDamas.can(PermissionCode.ADMINISTRAR_FONDOS))
        assertEquals(setOf("d2"), inDamas.scopedDepartmentIds)

        // Con 1 solo departamento se auto-selecciona.
        val singleDept = SessionBuilder.assembleSession(
            user = user, church = church, permissionCodes = secCodes,
            memberships = listOf(memberships.first()), departments = listOf(d1),
            preferredActiveDepartmentId = null
        )
        assertEquals("d1", singleDept.activeDepartmentId)
    }

    @Test
    fun `requireActiveDepartment impide operar en otro departamento distinto al activo`() {
        val ctx = UserContext(
            userId = "u1",
            churchId = "c1",
            fullName = "María",
            username = "maria",
            role = UserRole.TESORERO,
            permissions = defaultPermissionsFor(UserRole.TESORERO),
            departmentIds = setOf("d1", "d2"),
            churchName = "Iglesia",
            activeDepartmentId = "d1"
        )
        ctx.requireActiveDepartment("d1")
        assertThrows(AppException::class.java) {
            ctx.requireActiveDepartment("d2")
        }
    }
}
