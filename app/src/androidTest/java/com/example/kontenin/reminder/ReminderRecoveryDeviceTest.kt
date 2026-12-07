package com.example.kontenin.reminder

import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.contract.*
import com.example.kontenin.data.RoomJobGateway
import com.example.kontenin.data.local.KonteninDatabase
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.model.JobDraft
import com.example.kontenin.util.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class ReminderRecoveryDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val action = "com.example.kontenin.BE17_TEST"
    private fun adapter() = AlarmManagerAdapter(context, action, Dispatchers.IO) { false }
    private fun draft() = JobDraft("BE17", "Recovery", LocalDate.now(ZoneId.of("Asia/Jakarta")).plusDays(15).toEpochDay(),
        600, 120, "Akad", "", "", "Test", 1000, 0, "")

    private suspend fun reserveTestIds(db: KonteninDatabase) {
        // Keep notification identities separate from the user's real jobs.
        val id = 8_000_000_000L
        db.jobDao().insert(com.example.kontenin.data.local.JobEntity(id, "BE17", "Test", 21000, 600, 120,
            "Akad", "", "", "Test", 1000, 0, "", 0, 0))
        db.jobDao().delete(id)
    }

    @Test fun roomMutationReplacesAlarmsAndDeleteCancelsNotifications() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, KonteninDatabase::class.java).build()
        reserveTestIds(db)
        val port = adapter()
        try {
            val jobs = RoomJobGateway(db.jobDao(), SystemClock())
            val scheduler = ReminderSchedulerImpl(port, ReminderTimeCalculator(SystemClock())) { jobs }
            val coordinator = JobMutationCoordinator(jobs, scheduler)
            val saved = coordinator.saveJobWithReminderResult(draft())
            val job = (saved.result as JobResult.Success).job
            assertEquals(4, saved.reminderSync!!.scheduled)
            val keys = ReminderKind.entries.map { ReminderKey(job.id, it) }.toSet()
            assertEquals(keys, port.registeredKeys())
            val changed = coordinator.updateJobWithReminderResult(job.id, draft().copy(tanggal = job.tanggal + 2))
            assertFalse(changed.needsRecovery)
            assertEquals(keys, adapter().registeredKeys()) // New adapter reads persisted OS identities.
            coordinator.recover(RecoveryReason.BOOT)
            coordinator.recover(RecoveryReason.PACKAGE_REPLACED)
            assertEquals(keys, port.registeredKeys())

            val manager = context.getSystemService(NotificationManager::class.java)
            val key = keys.first()
            manager.notify(ReminderIdentity.toNotificationTag(key), job.id.toInt(), JobNotificationFactory(context).build(key, job))
            kotlinx.coroutines.withTimeout(5_000) {
                while (manager.activeNotifications.none { it.tag == ReminderIdentity.toNotificationTag(key) }) kotlinx.coroutines.delay(50)
            }
            assertEquals(DeleteResult.Success, coordinator.deleteJobWithReminderResult(job.id).result)
            assertTrue(port.registeredKeys().isEmpty())
            kotlinx.coroutines.withTimeout(5_000) {
                while (manager.activeNotifications.any { it.tag == ReminderIdentity.toNotificationTag(key) }) kotlinx.coroutines.delay(50)
            }
            assertTrue(jobs.observeAllJobs().first().isEmpty())
        } finally {
            port.registeredKeys().forEach { port.cancel(it) }
            db.close()
        }
    }

    @Test fun recoveryAfterAdapterRecreationCancelsOrphanAndRetriesFailedSaveOnce() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, KonteninDatabase::class.java).build()
        reserveTestIds(db)
        val real = adapter()
        try {
            var fail = true
            val port = object : ReminderAlarmPort by real {
                override suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult =
                    if (fail) AlarmResult.Failed else real.schedule(alarm, precision)
            }
            val jobs = RoomJobGateway(db.jobDao(), SystemClock())
            val scheduler = ReminderSchedulerImpl(port, ReminderTimeCalculator(SystemClock())) { jobs }
            val coordinator = JobMutationCoordinator(jobs, scheduler)
            val outcome = coordinator.saveJobWithReminderResult(draft())
            assertTrue(outcome.result is JobResult.Success)
            assertTrue(coordinator.needsRecovery.value)
            assertEquals(1, jobs.observeAllJobs().first().size)
            fail = false
            assertFalse(coordinator.recover(RecoveryReason.RETRY).needsRecovery)
            assertFalse(coordinator.needsRecovery.value)
            assertEquals(1, jobs.observeAllJobs().first().size)
            val job = (outcome.result as JobResult.Success).job
            // Simulate death after the database commit but before OS cancellation.
            jobs.deleteJob(job.id)
            val restarted = ReminderSchedulerImpl(adapter(), ReminderTimeCalculator(SystemClock())) { jobs }
            restarted.recover(RecoveryReason.STARTUP)
            assertTrue(adapter().registeredKeys().isEmpty())
        } finally {
            real.registeredKeys().forEach { real.cancel(it) }
            db.close()
        }
    }
    @Test fun backupRecoveryAndMutationUseSameLockOrder() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, KonteninDatabase::class.java).build()
        try {
            val base = com.example.kontenin.demo.DemoAppFactory.create()
            val jobs = RoomJobGateway(db.jobDao(), SystemClock())
            val scheduler = object : ReminderScheduler, ReminderRecovery {
                override suspend fun schedule(job: com.example.kontenin.model.Job) = ReminderSyncResult(4, 0, false)
                override suspend fun cancel(jobId: Long) = ReminderSyncResult(4, 0, false)
                override suspend fun recover(reason: RecoveryReason): ReminderSyncResult {
                    jobs.observeAllJobs().first()
                    return ReminderSyncResult(4, 0, false)
                }
            }
            val coordinator = JobMutationCoordinator(jobs, scheduler)
            val graph = com.example.kontenin.AppContainer(jobs, base.reminderGateway, base.backupGateway,
                base.externalActionGateway, base.clock, db, base.catalogGateway,
                scheduler, coordinator, coordinator, base.reminderTimeCalculator)
            kotlinx.coroutines.withTimeout(5_000) {
                val retry = async { graph.backupEngine!!.retryReminderRecovery() }
                val save = async { coordinator.saveJobWithReminderResult(draft()) }
                assertFalse(retry.await().needsRecovery)
                assertTrue(save.await().result is JobResult.Success)
            }
        } finally { db.close() }
    }

}
