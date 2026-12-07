package com.example.kontenin

import androidx.lifecycle.SavedStateHandle
import com.example.kontenin.contract.*
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.presentation.home.HomeViewModel
import com.example.kontenin.presentation.jobform.JobFormViewModel
import com.example.kontenin.presentation.catalog.CatalogViewModel
import com.example.kontenin.contract.ReminderRecovery
import com.example.kontenin.contract.ReminderScheduler
import com.example.kontenin.reminder.ReminderTimeCalculator
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock

/**
 * AppContainer untuk Kontenin - DI manual.
 * 
 * Menyediakan instance gateway bersama dan factory ViewModel.
 * Diupdate di FE-08 untuk menambahkan JobFormViewModel factory dengan SavedStateHandle.
 * Diupdate di BE-07 untuk menambahkan ReminderScheduler, ReminderRecovery, JobMutationCoordinator.
 */
class AppContainer(
    val jobGateway: JobGateway,
    val reminderGateway: ReminderGateway,
    val backupGateway: BackupGateway,
    val externalActionGateway: ExternalActionGateway,
    val clock: AppClock = SystemClock(),
    val database: com.example.kontenin.data.local.KonteninDatabase? = null,
    val catalogGateway: CatalogGateway,
    val reminderScheduler: ReminderScheduler,
    val reminderRecovery: ReminderRecovery,
    val jobMutationCoordinator: JobMutationCoordinator,
    val reminderTimeCalculator: ReminderTimeCalculator
) {
    /** Core stream service; URI/picker integration remains BE-18. */
    val backupEngine = database?.let {
        // Always acquire the coordinator gate before the DAO gate. Recovery
        // inside import already holds it, so it must not acquire it a second time.
        val lockedRecovery = object : ReminderRecovery {
            override suspend fun recover(reason: RecoveryReason) = jobMutationCoordinator.recoverWhileLocked(reason)
        }
        val engine = com.example.kontenin.backup.BackupEngine(it.jobDao(), reminderScheduler, lockedRecovery, clock)
        object : com.example.kontenin.contract.BackupEngine by engine {
            override suspend fun commit(token: ImportSnapshotToken) =
                jobMutationCoordinator.withReminderLock { engine.commit(token) }
            override suspend fun retryReminderRecovery() =
                jobMutationCoordinator.withReminderLock { engine.retryReminderRecovery() }
        }
    }

    fun attachExternalActionHost(host: com.example.kontenin.platform.ExternalActionHost) {
        (externalActionGateway as? com.example.kontenin.platform.AndroidExternalActionGateway)?.attachHost(host)
    }

    fun detachExternalActionHost(host: com.example.kontenin.platform.ExternalActionHost) {
        (externalActionGateway as? com.example.kontenin.platform.AndroidExternalActionGateway)?.detachHost(host)
    }

    // ViewModel Factories (FE-07+)
    
    fun createHomeViewModel(): HomeViewModel {
        return HomeViewModel(
            jobGateway = jobGateway,
            clock = clock
        )
    }
    
    // FE-08, FE-16: JobFormViewModel factory dengan SavedStateHandle & ReminderGateway
    fun createJobFormViewModel(
        savedStateHandle: SavedStateHandle,
        jobId: Long,
        mode: String
    ): JobFormViewModel {
        return JobFormViewModel(
            jobGateway = jobGateway,
            savedStateHandle = savedStateHandle,
            jobId = jobId,
            mode = mode,
            reminderGateway = reminderGateway,
            jobMutationCoordinator = jobMutationCoordinator
        )
    }

    // FE-13: JobDetailViewModel factory
    fun createJobDetailViewModel(jobId: Long): com.example.kontenin.presentation.jobdetail.JobDetailViewModel {
        return com.example.kontenin.presentation.jobdetail.JobDetailViewModel(
            jobGateway = jobGateway,
            externalActionGateway = externalActionGateway,
            jobMutationCoordinator = jobMutationCoordinator,
            jobId = jobId
        )
    }

    // FE-15: RecapViewModel factory
    fun createRecapViewModel(): com.example.kontenin.presentation.recap.RecapViewModel {
        return com.example.kontenin.presentation.recap.RecapViewModel(
            jobGateway = jobGateway,
            clock = clock
        )
    }

    // FE-16, FE-17: SettingsViewModel factory
    fun createSettingsViewModel(): com.example.kontenin.presentation.settings.SettingsViewModel {
        return com.example.kontenin.presentation.settings.SettingsViewModel(
            reminderGateway = reminderGateway,
            externalActionGateway = externalActionGateway,
            backupGateway = backupGateway,
            clock = clock
        )
    }

    // BE-14: CatalogViewModel factory
    fun createCatalogViewModel(): CatalogViewModel {
        return CatalogViewModel(catalogGateway = catalogGateway)
    }
}
