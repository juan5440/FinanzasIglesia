package com.finanzasiglesia.domain.repository

import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserSession
import kotlinx.coroutines.flow.Flow

interface SessionRepository {
    val session: Flow<UserSession?>

    suspend fun currentSession(): UserSession?
    suspend fun currentContext(): UserContext?
    suspend fun requireSession(): UserSession
    suspend fun requireContext(): UserContext
    suspend fun start(userId: String)
    suspend fun selectDepartment(departmentId: String)
    suspend fun clearActiveDepartment()
    suspend fun clear()
    suspend fun checkInactivity()
    suspend fun markBackground()
}
