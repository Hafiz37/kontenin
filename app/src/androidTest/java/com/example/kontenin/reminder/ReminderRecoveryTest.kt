package com.example.kontenin.reminder

import com.example.kontenin.contract.*
import com.example.kontenin.model.Job
import com.example.kontenin.util.AppClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReminderRecoveryTest {

    private class TestClock(var nowMillis: Long) : AppClock by com.example.kontenin.util.SystemClock() {
        override fun nowEpochMillis(): Long = nowMillis
    }

    private class FakeAlarmPort : ReminderAlarmPort {
        val scheduled = mutableMapOf<ReminderKey, Long>()
        val cancelled = mutableSetOf<ReminderKey>()

        override suspend fun registeredKeys(): Set<ReminderKey> = scheduled.keys.toSet()

        override suspend fun capabilities(): ReminderCapabilities =
            ReminderCapabilities(notificationsAllowed = true, exactAlarmsAllowed = true)

        override suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult {
            scheduled[alarm.key] = alarm.triggerAtMillis
            return AlarmResult.Scheduled(precision)
        }

        override suspend fun cancel(key: ReminderKey): AlarmResult {
            scheduled.remove(key)
            cancelled.add(key)
            return AlarmResult.Cancelled
        }
    }

    private class FakeJobGateway : JobGateway {
        val jobs = mutableListOf<Job>()

        override fun observeAllJobs() = kotlinx.coroutines.flow.flowOf(jobs)
        override fun observeJob(id: Long) = kotlinx.coroutines.flow.flowOf(jobs.find { it.id == id })

        override suspend fun saveJob(draft: com.example.kontenin.model.JobDraft) =
            JobResult.Error("Not implemented")

        override suspend fun updateJob(id: Long, draft: com.example.kontenin.model.JobDraft) =
            JobResult.Error("Not implemented")

        override suspend fun deleteJob(id: Long) = DeleteResult.Error("Not implemented")

        override suspend fun updatePayment(id: Long, dibayar: Long) =
            PaymentUpdateResult.Error("Not implemented")

        override suspend fun checkConflict(
            tanggal: Long,
            jamMulaiMenit: Int,
            durasiMenit: Int,
            excludeId: Long?
        ) = ConflictCheckResult.NoConflict
    }

    @Test
    fun recover_emptyDatabase_cancelsAllStaleAlarms() = runBlocking {
        val now = System.currentTimeMillis()
        val clock = TestClock(now)
        val alarmPort = FakeAlarmPort()
        val jobGateway = FakeJobGateway()

        alarmPort.scheduled[ReminderKey(1L, ReminderKind.H7)] = now + 1000L
        alarmPort.scheduled[ReminderKey(2L, ReminderKind.H3)] = now + 2000L

        val calculator = ReminderTimeCalculator(clock)
        val scheduler = ReminderSchedulerImpl(alarmPort, calculator) { jobGateway }

        val result = scheduler.recover(RecoveryReason.STARTUP)

        assertTrue(alarmPort.scheduled.isEmpty())
        assertEquals(2, alarmPort.cancelled.size)
        assertEquals(0, result.scheduled)
    }

    @Test
    fun recover_jobExists_schedulesValidReminders() = runBlocking {
        val now = System.currentTimeMillis()
        val clock = TestClock(now)
        val alarmPort = FakeAlarmPort()
        val jobGateway = FakeJobGateway()

        val futureDate = LocalDate.now(ZoneId.of("Asia/Jakarta")).plusDays(10).toEpochDay()
        val job = Job(
            id = 1L,
            namaPengantin1 = "Test",
            namaPengantin2 = "Job",
            tanggal = futureDate,
            jamMulaiMenit = 600,
            durasiMenit = 240,
            acara = "Test",
            alamat = "",
            shareloc = "",
            sumberJob = "Test",
            fee = 1000000L,
            dibayar = 0L,
            catatan = "",
            createdAt = now,
            updatedAt = now
        )
        jobGateway.jobs.add(job)

        val calculator = ReminderTimeCalculator(clock)
        val scheduler = ReminderSchedulerImpl(alarmPort, calculator) { jobGateway }

        val result = scheduler.recover(RecoveryReason.BOOT)

        assertTrue(result.scheduled > 0)
        assertFalse(result.needsRecovery)
        assertTrue(alarmPort.scheduled.isNotEmpty())
    }

    @Test
    fun recover_idempotent_noDoubleScheduling() = runBlocking {
        val now = System.currentTimeMillis()
        val clock = TestClock(now)
        val alarmPort = FakeAlarmPort()
        val jobGateway = FakeJobGateway()

        val futureDate = LocalDate.now(ZoneId.of("Asia/Jakarta")).plusDays(10).toEpochDay()
        val job = Job(
            id = 1L,
            namaPengantin1 = "Test",
            namaPengantin2 = "Job",
            tanggal = futureDate,
            jamMulaiMenit = 600,
            durasiMenit = 240,
            acara = "Test",
            alamat = "",
            shareloc = "",
            sumberJob = "Test",
            fee = 1000000L,
            dibayar = 0L,
            catatan = "",
            createdAt = now,
            updatedAt = now
        )
        jobGateway.jobs.add(job)

        val calculator = ReminderTimeCalculator(clock)
        val scheduler = ReminderSchedulerImpl(alarmPort, calculator) { jobGateway }

        scheduler.recover(RecoveryReason.STARTUP)
        val firstCount = alarmPort.scheduled.size

        scheduler.recover(RecoveryReason.STARTUP)
        val secondCount = alarmPort.scheduled.size

        assertEquals(firstCount, secondCount)
    }
}
