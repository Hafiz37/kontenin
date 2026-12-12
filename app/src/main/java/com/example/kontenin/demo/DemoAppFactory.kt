package com.example.kontenin.demo

import android.app.AlarmManager
import android.content.Context
import com.example.kontenin.AppContainer
import com.example.kontenin.BuildConfig
import com.example.kontenin.contract.CatalogGateway
import com.example.kontenin.contract.ReminderRecovery
import com.example.kontenin.contract.ReminderScheduler
import com.example.kontenin.contract.ReminderSyncResult
import com.example.kontenin.contract.RecoveryReason
import com.example.kontenin.data.remote.HttpCatalogGateway
import com.example.kontenin.data.remote.RemoteBackupGateway
import com.example.kontenin.data.remote.RemoteJobGateway
import com.example.kontenin.data.RoomBackupGateway
import com.example.kontenin.data.RoomJobGateway
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.reminder.AlarmManagerAdapter
import com.example.kontenin.reminder.AndroidReminderGateway
import com.example.kontenin.reminder.ReminderTimeCalculator
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock
import kotlinx.coroutines.Dispatchers

/** Transitional graph: Room/HTTP are real; device adapters are now wired for BE-15. */
object DemoAppFactory {
    fun create(
        clock: AppClock = SystemClock(),
        scenario: DemoScenario = DemoScenario.SUCCESS,
        database: com.example.kontenin.data.local.KonteninDatabase? = null,
        catalogGateway: CatalogGateway = HttpCatalogGateway.create(BuildConfig.CATALOG_BASE_URL),
        context: android.content.Context? = null
    ): AppContainer {
        val timeCalculator = ReminderTimeCalculator(clock)
        val externalActionGateway = if (context != null) {
            com.example.kontenin.platform.AndroidExternalActionGateway(context.applicationContext)
        } else {
            DemoExternalActionGateway(scenario)
        }

        return if (database != null) {
            val jobs = RemoteJobGateway.create(BuildConfig.CATALOG_BASE_URL)

            val alarmPort = AlarmManagerAdapter(
                context = context!!.applicationContext,
                receiverAction = "com.example.kontenin.REMINDER_ALARM",
                dispatcher = Dispatchers.IO,
                exactAlarmPermissionChecker = {
                    val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        am.canScheduleExactAlarms()
                    } else {
                        true
                    }
                }
            )

            val scheduler = com.example.kontenin.reminder.ReminderSchedulerImpl(alarmPort, timeCalculator) { jobs }
            val coordinator = JobMutationCoordinator(jobs, scheduler)
            
            val backupGateway = RemoteBackupGateway(context.applicationContext, jobs, scheduler, coordinator, clock)

            val reminderGateway = AndroidReminderGateway(
                context = context.applicationContext,
                alarmPort = alarmPort,
                scheduler = scheduler
            )

            AppContainer(jobs, reminderGateway,
                backupGateway, externalActionGateway, clock, database, catalogGateway,
                scheduler, coordinator, coordinator, timeCalculator)
        } else {
            val reminderGateway = DemoReminderGateway(clock, scenario)
            val jobs = DemoJobGateway(clock, scenario)
            val backupGateway = DemoBackupGateway(jobs, scenario, clock)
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
            AppContainer(jobs, reminderGateway,
                backupGateway, externalActionGateway, clock, database, catalogGateway,
                fakeScheduler, fakeScheduler, JobMutationCoordinator(jobs, fakeScheduler), timeCalculator)
        }
    }
}
