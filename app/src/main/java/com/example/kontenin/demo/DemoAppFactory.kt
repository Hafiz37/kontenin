package com.example.kontenin.demo

import com.example.kontenin.AppContainer
import com.example.kontenin.BuildConfig
import com.example.kontenin.contract.CatalogGateway
import com.example.kontenin.contract.ReminderRecovery
import com.example.kontenin.contract.ReminderScheduler
import com.example.kontenin.contract.ReminderSyncResult
import com.example.kontenin.contract.RecoveryReason
import com.example.kontenin.data.remote.HttpCatalogGateway
import com.example.kontenin.data.RoomBackupGateway
import com.example.kontenin.data.RoomJobGateway
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.reminder.ReminderTimeCalculator
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/** Transitional graph: Room/HTTP are real; device adapters remain demo until their tasks. */
object DemoAppFactory {
    fun create(
        clock: AppClock = SystemClock(),
        scenario: DemoScenario = DemoScenario.SUCCESS,
        database: com.example.kontenin.data.local.KonteninDatabase? = null,
        catalogGateway: CatalogGateway = HttpCatalogGateway.create(BuildConfig.CATALOG_BASE_URL),
        alarmPort: com.example.kontenin.contract.ReminderAlarmPort = com.example.kontenin.reminder.UnavailableAlarmPort()
    ): AppContainer {
        val reminderGateway = DemoReminderGateway(clock, scenario)
        val timeCalculator = ReminderTimeCalculator(clock)
        val fakeScheduler = object : ReminderScheduler, ReminderRecovery {
            override suspend fun schedule(job: com.example.kontenin.model.Job): ReminderSyncResult {
                return ReminderSyncResult(0, 0, false)
            }
            override suspend fun cancel(jobId: Long): ReminderSyncResult {
                return ReminderSyncResult(0, 0, false)
            }
            override suspend fun recover(reason: RecoveryReason): ReminderSyncResult {
                return ReminderSyncResult(0, 0, false)
            }
        }
        val mutationCoordinator = JobMutationCoordinator(
            jobGateway = object : com.example.kontenin.contract.JobGateway {
                override fun observeAllJobs() = kotlinx.coroutines.flow.flowOf(emptyList<com.example.kontenin.model.Job>())
                override fun observeJob(id: Long) = kotlinx.coroutines.flow.flowOf(null as com.example.kontenin.model.Job?)
                override suspend fun saveJob(draft: com.example.kontenin.model.JobDraft) = com.example.kontenin.contract.JobResult.Success(com.example.kontenin.model.Job(0, "", "", 0, 0, 0, "", "", "", "", 0, 0, "", 0, 0))
                override suspend fun updateJob(id: Long, draft: com.example.kontenin.model.JobDraft) = com.example.kontenin.contract.JobResult.Success(com.example.kontenin.model.Job(0, "", "", 0, 0, 0, "", "", "", "", 0, 0, "", 0, 0))
                override suspend fun deleteJob(id: Long) = com.example.kontenin.contract.DeleteResult.Success
                override suspend fun updatePayment(id: Long, dibayar: Long) = com.example.kontenin.contract.PaymentUpdateResult.Success(com.example.kontenin.model.Job(0, "", "", 0, 0, 0, "", "", "", "", 0, 0, "", 0, 0))
                override suspend fun checkConflict(tanggal: Long, jamMulaiMenit: Int, durasiMenit: Int, excludeId: Long?) = com.example.kontenin.contract.ConflictCheckResult.NoConflict
            },
            reminderScheduler = fakeScheduler
        )
        
        return when (scenario) {
            DemoScenario.SUCCESS, DemoScenario.EMPTY_DATA, DemoScenario.LARGE_DATASET -> {
                val db = database ?: throw IllegalStateException("Database required for production gateway")
                val jobs = RoomJobGateway(db.jobDao(), clock)
                val backupGateway = RoomBackupGateway(db.jobDao())
                val scheduler = com.example.kontenin.reminder.ReminderSchedulerImpl(alarmPort, timeCalculator) { jobs }
                AppContainer(jobs, reminderGateway,
                    backupGateway, DemoExternalActionGateway(scenario), clock, database, catalogGateway,
                    scheduler, scheduler, JobMutationCoordinator(jobs, scheduler), timeCalculator)
            }
            else -> {
                val jobs = DemoJobGateway(clock, scenario)
                val backupGateway = DemoBackupGateway(jobs, scenario, clock)
                AppContainer(jobs, reminderGateway,
                    backupGateway, DemoExternalActionGateway(scenario), clock, database, catalogGateway,
                    fakeScheduler, fakeScheduler, mutationCoordinator, timeCalculator)
            }
        }
    }
}
