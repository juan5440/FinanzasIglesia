package com.finanzasiglesia.domain.usecase

import com.finanzasiglesia.data.backup.BackupManager
import com.finanzasiglesia.data.backup.BackupRestoreSummary
import com.finanzasiglesia.data.backup.CreatedBackup
import com.finanzasiglesia.domain.AppException
import com.finanzasiglesia.domain.model.BackupRecord
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.util.appRunCatching
import javax.inject.Inject

class CreateBackupUseCase @Inject constructor(
    private val session: SessionRepository,
    private val backupManager: BackupManager
) {
    suspend operator fun invoke(passphrase: String): Result<CreatedBackup> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_RESPALDOS)
        if (passphrase.length < MIN_LENGTH) throw AppException("La frase de respaldo debe tener al menos $MIN_LENGTH caracteres.")
        backupManager.createBackup(passphrase.toCharArray(), actor)
    }

    companion object {
        const val MIN_LENGTH = 8
    }
}

class RecordExportedBackupUseCase @Inject constructor(
    private val session: SessionRepository,
    private val backupManager: BackupManager
) {
    suspend operator fun invoke(created: CreatedBackup): Result<BackupRecord> = appRunCatching {
        val actor = session.requireContext()
        actor.require(PermissionCode.ADMINISTRAR_RESPALDOS)
        backupManager.recordExportedBackup(created, actor)
    }
}

class RestoreBackupUseCase @Inject constructor(
    private val session: SessionRepository,
    private val backupManager: BackupManager
) {
    suspend operator fun invoke(fileBytes: ByteArray, passphrase: String): Result<BackupRestoreSummary> = appRunCatching {
        if (passphrase.length < CreateBackupUseCase.MIN_LENGTH) {
            throw AppException("La frase de respaldo debe tener al menos ${CreateBackupUseCase.MIN_LENGTH} caracteres.")
        }
        val userId = session.currentSession()?.userId
        backupManager.restoreBackup(fileBytes, passphrase.toCharArray(), userId)
    }
}
