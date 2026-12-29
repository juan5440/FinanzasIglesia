package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.data.security.AppPreferences
import com.finanzasiglesia.data.synchronization.LocalSyncTransport
import com.finanzasiglesia.data.synchronization.SyncEngine
import com.finanzasiglesia.data.synchronization.SyncHostEvent
import com.finanzasiglesia.data.synchronization.SyncOutcome
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.SyncConflict
import com.finanzasiglesia.domain.model.SyncRecord
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.util.Constants
import com.finanzasiglesia.util.appRunCatching
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

private fun deviceName(): String = "Teléfono ${android.os.Build.MODEL ?: "Android"}".take(40)

class HostSyncUseCase @Inject constructor(
    private val session: SessionRepository,
    private val transport: LocalSyncTransport,
    private val prefs: AppPreferences
) {
    suspend operator fun invoke(code: String, onEvent: (SyncHostEvent) -> Unit): Result<SyncOutcome> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.SINCRONIZAR)
        val deviceId = prefs.getOrCreateDeviceId()
        transport.host(code, actor.churchId, deviceId, deviceName(), onEvent)
    }
}

class JoinSyncUseCase @Inject constructor(
    private val session: SessionRepository,
    private val transport: LocalSyncTransport,
    private val prefs: AppPreferences
) {
    suspend operator fun invoke(hostAddress: String, code: String): Result<SyncOutcome> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.SINCRONIZAR)
        if (hostAddress.isBlank()) throw AppException("Ingrese la dirección IP del dispositivo anfitrión.")
        val deviceId = prefs.getOrCreateDeviceId()
        transport.guest(hostAddress, Constants.SYNC_PORT, code, actor.churchId, deviceId, deviceName())
    }
}

class ResolveSyncConflictUseCase @Inject constructor(
    private val session: SessionRepository,
    private val engine: SyncEngine
) {
    suspend operator fun invoke(conflictId: String, useRemote: Boolean): Result<Unit> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.SINCRONIZAR)
        engine.resolveConflict(conflictId, useRemote, actor.userId, actor.fullName)
    }
}

class ObserveSyncConflictsUseCase @Inject constructor(
    private val session: SessionRepository,
    private val engine: SyncEngine
) {
    operator fun invoke(): Flow<List<SyncConflict>> = flow {
        val actor = session.currentContext()
        if (actor == null) emit(emptyList()) else emitAll(engine.observeConflicts(actor.churchId))
    }
}

class ObserveSyncHistoryUseCase @Inject constructor(
    private val session: SessionRepository,
    private val engine: SyncEngine
) {
    operator fun invoke(): Flow<List<SyncRecord>> = flow {
        val actor = session.currentContext()
        if (actor == null) emit(emptyList()) else emitAll(engine.observeHistory(actor.churchId))
    }
}
