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

/** Transitional graph: Room/HTTP are real; device adapters remain demo until their tasks. */
object DemoAppFactory {
    fun create(
        clock: AppClock = SystemClock(),
        scenario: DemoScenario = DemoScenario.SUCCESS,
        database: com.example.kontenin.data.local.KonteninDatabase? = null,
        catalogGateway: CatalogGateway = HttpCatalogGateway.create(BuildConfig.CATALOG_BASE_URL),
        alarmPort: com.example.kontenin.contract.ReminderAlarmPort = com.example.kontenin.reminder.UnavailableAlarmPort(),
        context: android.content.Context? = null
    ): AppContainer {
        val reminderGateway = DemoReminderGateway(clock, scenario)
        val timeCalculator = ReminderTimeCalculator(clock)
        val externalActionGateway = if (context != null) {
            com.example.kontenin.platform.AndroidExternalActionGateway(context.applicationContext)
        } else {
            DemoExternalActionGateway(scenario)
        }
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
        // An explicit demo/preview call has no database. Application always supplies Room.
        return if (database != null) {
            val jobs = RoomJobGateway(database.jobDao(), clock)
            val backupGateway = RoomBackupGateway(database.jobDao())
            val scheduler = com.example.kontenin.reminder.ReminderSchedulerImpl(alarmPort, timeCalculator) { jobs }
            AppContainer(jobs, reminderGateway,
                backupGateway, externalActionGateway, clock, database, catalogGateway,
                scheduler, scheduler, JobMutationCoordinator(jobs, scheduler), timeCalculator)
        } else {
            val jobs = DemoJobGateway(clock, scenario)
            val backupGateway = DemoBackupGateway(jobs, scenario, clock)
            AppContainer(jobs, reminderGateway,
                backupGateway, externalActionGateway, clock, database, catalogGateway,
                fakeScheduler, fakeScheduler, JobMutationCoordinator(jobs, fakeScheduler), timeCalculator)
        }
    }
}
