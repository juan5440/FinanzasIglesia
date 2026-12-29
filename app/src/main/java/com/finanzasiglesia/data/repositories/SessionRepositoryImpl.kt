package com.finanzasiglesia.data.repositories

import com.finanzasiglesia.data.dao.AuthDao
import com.finanzasiglesia.data.dao.ChurchDao
import com.finanzasiglesia.data.dao.DepartmentDao
import com.finanzasiglesia.data.dao.DepartmentMemberDao
import com.finanzasiglesia.data.dao.PermissionDao
import com.finanzasiglesia.data.security.AppPreferences
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.UserContext
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.util.Constants
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SessionRepositoryImpl @Inject constructor(
    private val prefs: AppPreferences,
    private val builder: SessionBuilder,
    private val authDao: AuthDao,
    private val churchDao: ChurchDao,
    private val permissionDao: PermissionDao,
    private val departmentDao: DepartmentDao,
    private val memberDao: DepartmentMemberDao
) : SessionRepository {

    override val session: Flow<UserSession?> = prefs.sessionUserId
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId == null) {
                flowOf(null)
            } else {
                authDao.observeUserById(userId).flatMapLatest { user ->
                    if (user == null || user.status != AccountStatus.ACTIVO.name) {
                        flowOf(null)
                    } else {
                        combine(
                            churchDao.observeById(user.churchId),
                            permissionDao.observeCodesForUser(userId),
                            memberDao.observeDepartmentIdsByUser(userId),
                            departmentDao.observeByChurch(user.churchId)
                        ) { church, codes, memberDeptIds, departments ->
                            if (church == null || church.status != ChurchStatus.ACTIVA.name) null
                            else builder.assembleSession(
                                user = user,
                                church = church,
                                permissionCodes = codes,
                                memberDeptIds = memberDeptIds,
                                allDeptIds = departments.map { it.department.id }
                            )
                        }
                    }
                }
            }
        }
        .distinctUntilChanged()

    override suspend fun currentSession(): UserSession? {
        val userId = prefs.getSessionUserId() ?: return null
        return builder.buildSession(userId)
    }

    override suspend fun currentContext(): UserContext? {
        val userId = prefs.getSessionUserId() ?: return null
        return builder.buildContext(userId)
    }

    override suspend fun requireSession(): UserSession =
        currentSession() ?: throw AppException("La sesión no está iniciada o expiró. Inicie sesión nuevamente.")

    override suspend fun requireContext(): UserContext =
        currentContext() ?: throw AppException("La sesión no está iniciada o expiró. Inicie sesión nuevamente.")

    override suspend fun start(userId: String) {
        prefs.setSession(userId, System.currentTimeMillis())
    }

    override suspend fun clear() {
        prefs.clearSession()
    }

    override suspend fun checkInactivity() {
        val userId = prefs.getSessionUserId() ?: return
        val last = prefs.getLastActivity()
        val now = System.currentTimeMillis()
        if (last > 0 && now - last > Constants.SESSION_TIMEOUT_MILLIS) {
            prefs.clearSession()
        } else if (last <= 0) {
            prefs.setLastActivity(now)
        }
    }

    override suspend fun markBackground() {
        prefs.setLastActivity(System.currentTimeMillis())
    }
}
