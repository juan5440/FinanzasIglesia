package com.finanzasiglesia.domain.security

import com.finanzasiglesia.domain.model.ALL_PERMISSIONS
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.defaultPermissionsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialPolicyTest {

    @Test
    fun `politica de contrasenas`() {
        assertNull(CredentialPolicy.validatePassword("abc12345"))
        assertNull(CredentialPolicy.validatePassword("ClaveSegura2026"))
        assertNotNull(CredentialPolicy.validatePassword("Ab1"))
        assertNotNull(CredentialPolicy.validatePassword("abcdefgh"))
        assertNotNull(CredentialPolicy.validatePassword("12345678"))
        assertNotNull(CredentialPolicy.validatePassword(""))
        val custom = CredentialPolicy.validatePassword("corta", label = "La nueva contraseña")
        assertTrue(custom!!.startsWith("La nueva contraseña debe tener"))
    }

    @Test
    fun `politica de PIN`() {
        assertNull(CredentialPolicy.validatePin("246813"))
        assertNotNull(CredentialPolicy.validatePin("12345"))
        assertNotNull(CredentialPolicy.validatePin("1234567"))
        assertNotNull(CredentialPolicy.validatePin("12345a"))
        assertNotNull(CredentialPolicy.validatePin("111111"))
        assertNotNull(CredentialPolicy.validatePin("123456"))
        assertNotNull(CredentialPolicy.validatePin("654321"))
    }

    @Test
    fun `politica de usuario`() {
        assertNull(CredentialPolicy.validateUsername("juan.perez"))
        assertNull(CredentialPolicy.validateUsername("tesorero_1"))
        assertNull(CredentialPolicy.validateUsername("  ana-2025  "))
        assertNotNull(CredentialPolicy.validateUsername("abc"))
        assertNotNull(CredentialPolicy.validateUsername("Juan Perez"))
        assertNotNull(CredentialPolicy.validateUsername("juan@iglesia"))
        assertNotNull(CredentialPolicy.validateUsername(""))
    }

    @Test
    fun `permisos por defecto por rol`() {
        assertEquals(ALL_PERMISSIONS, defaultPermissionsFor(UserRole.ADMIN_GENERAL))

        val tesorero = defaultPermissionsFor(UserRole.TESORERO)
        assertTrue(PermissionCode.REGISTRAR_INGRESOS in tesorero)
        assertTrue(PermissionCode.REGISTRAR_EGRESOS in tesorero)
        assertTrue(PermissionCode.ADMINISTRAR_FONDOS in tesorero)
        assertFalse(PermissionCode.ADMINISTRAR_USUARIOS in tesorero)
        assertFalse(PermissionCode.AUTORIZAR_SOBREGIRO in tesorero)
        assertFalse(PermissionCode.CORREGIR_MOVIMIENTOS in tesorero)

        val secretario = defaultPermissionsFor(UserRole.SECRETARIO)
        assertTrue(PermissionCode.REGISTRAR_INGRESOS in secretario)
        assertTrue(PermissionCode.REVISAR_OPERACIONES in secretario)
        assertFalse(PermissionCode.REGISTRAR_EGRESOS in secretario)
        assertFalse(PermissionCode.ADMINISTRAR_FONDOS in secretario)
        assertFalse(PermissionCode.ADMINISTRAR_RESPALDOS in secretario)
    }

    @Test
    fun `el administrador siempre tiene todos los permisos y acceso a departamentos`() {
        val admin = UserContext(
            userId = "u1",
            churchId = "c1",
            fullName = "Admin",
            username = "admin",
            role = UserRole.ADMIN_GENERAL,
            permissions = emptySet(),
            departmentIds = emptySet(),
            churchName = "Iglesia"
        )
        assertTrue(admin.isAdmin)
        assertTrue(admin.can(PermissionCode.ADMINISTRAR_RESPALDOS))
        assertTrue(admin.canAccessDepartment("cualquiera"))

        val secretario = admin.copy(
            role = UserRole.SECRETARIO,
            permissions = setOf(PermissionCode.VER_MOVIMIENTOS),
            departmentIds = setOf("d1")
        )
        assertFalse(secretario.isAdmin)
        assertTrue(secretario.can(PermissionCode.VER_MOVIMIENTOS))
        assertFalse(secretario.can(PermissionCode.ANULAR_MOVIMIENTOS))
        assertTrue(secretario.canAccessDepartment("d1"))
        assertFalse(secretario.canAccessDepartment("d2"))
    }
}
