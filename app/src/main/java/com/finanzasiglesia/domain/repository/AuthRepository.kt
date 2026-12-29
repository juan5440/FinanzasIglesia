package com.finanzasiglesia.domain.repository

import com.finanzasiglesia.domain.model.RegisterRequest
import com.finanzasiglesia.domain.model.SetupRequest
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserDraft
import com.finanzasiglesia.domain.model.UserSession
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    /** Inicia sesión y guarda la sesión activa. Lanza AppException con mensaje para el usuario. */
    suspend fun login(username: String, credential: String): UserSession

    /** Registra un único usuario con su iglesia, pastor, cargo y departamento(s). */
    suspend fun registerUser(request: RegisterRequest, switchSession: Boolean = true): UserSession

    suspend fun logout()

    /**
     * Configura una iglesia completa (iglesia, admin, departamento, secretario, tesorero,
     * fondos iniciales, período, categorías) en una sola transacción.
     * @param switchSession si es true, inicia sesión con el administrador recién creado.
     */
    suspend fun setupChurch(request: SetupRequest, switchSession: Boolean = true): UserSession

    suspend fun updateOwnProfile(
        fullName: String,
        position: String,
        photoPath: String?,
        newPin: String?,
        removePin: Boolean
    ): UserSession

    suspend fun changeOwnPassword(currentPassword: String, newPassword: String)
}

interface UserRepository {
    fun observeUsers(churchId: String): Flow<List<User>>
    suspend fun getUser(id: String): User?
    suspend fun createUser(actor: UserContext, draft: UserDraft, passwordHash: String, pinHash: String?): User
    suspend fun updateUser(
        actor: UserContext,
        userId: String,
        draft: UserDraft,
        newPasswordHash: String?,
        newPinHash: String?,
        removePin: Boolean
    ): User
}

interface ChurchRepository {
    fun observeChurches(): Flow<List<com.finanzasiglesia.domain.model.Church>>
    suspend fun getById(id: String): com.finanzasiglesia.domain.model.Church?
    suspend fun updateChurch(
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
    ): com.finanzasiglesia.domain.model.Church
}
