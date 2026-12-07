package com.example.kontenin.data

import android.content.Context
import com.example.kontenin.contract.*
import com.example.kontenin.data.local.KonteninDatabase
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.util.AppClock

/** Real SAF implementation BE-18: delegates to AndroidBackupGateway. */
class RoomBackupGateway(
    context: Context,
    database: KonteninDatabase,
    scheduler: ReminderScheduler,
    coordinator: JobMutationCoordinator,
    clock: AppClock
) : BackupGateway {
    private val backupEngine: com.example.kontenin.contract.BackupEngine = run {
        val lockedRecovery = object : ReminderRecovery {
            override suspend fun recover(reason: RecoveryReason) = coordinator.recoverWhileLocked(reason)
        }
        val engine = com.example.kontenin.backup.BackupEngine(database.jobDao(), scheduler, lockedRecovery, clock)
        object : com.example.kontenin.contract.BackupEngine by engine {
            override suspend fun commit(token: ImportSnapshotToken) =
                coordinator.withReminderLock { engine.commit(token) }
            override suspend fun retryReminderRecovery() =
                coordinator.withReminderLock { engine.retryReminderRecovery() }
        }
    }
    
    private val delegate = com.example.kontenin.backup.AndroidBackupGateway(context, backupEngine)
    
    override suspend fun exportToJson(destination: DocumentUri): ExportResult =
        delegate.exportToJson(destination)
    
    override suspend fun validateImport(source: DocumentUri): ImportValidationResult =
        delegate.validateImport(source)
    
    override suspend fun confirmImport(token: ImportSnapshotToken): ImportResult =
        delegate.confirmImport(token)
    
    override fun discardImport(token: ImportSnapshotToken) =
        delegate.discardImport(token)
}
