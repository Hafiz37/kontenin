package com.example.kontenin.reminder

import com.example.kontenin.contract.AlarmPrecision
import com.example.kontenin.contract.AlarmResult
import com.example.kontenin.contract.ReminderAlarm
import com.example.kontenin.contract.ReminderAlarmPort
import com.example.kontenin.contract.ReminderCapabilities
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.contract.ReminderKind
import com.example.kontenin.contract.RecoveryReason
import com.example.kontenin.model.Job
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.FixedClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ReminderRecoveryTest {

    private lateinit var fakeAlarmPort: FakeReminderAlarmPort
    private lateinit var calculator: ReminderTimeCalculator
    private lateinit var scheduler: ReminderSchedulerImpl
    private lateinit var clock: FixedClock
    private val jobGatewayFlow = MutableStateFlow<List<Job>>(emptyList())
    private val jobGateway = object : com.example.kontenin.contract.JobGateway {
        override fun observeAllJobs() = jobGatewayFlow.asStateFlow()
        override fun observeJob(id: Long) = jobGatewayFlow.asStateFlow().map { it.firstOrNull { it.id == id } }
        override suspend fun saveJob(draft: com.example.kontenin.model.JobDraft) = com.example.kontenin.contract.JobResult.Success(createJob())
        override suspend fun updateJob(id: Long, draft: com.example.kontenin.model.JobDraft) = com.example.kontenin.contract.JobResult.Success(createJob(id = id))
        override suspend fun deleteJob(id: Long) = com.example.kontenin.contract.DeleteResult.Success
        override suspend fun updatePayment(id: Long, dibayar: Long) = com.example.kontenin.contract.PaymentUpdateResult.Success(createJob(id = id))
        override suspend fun checkConflict(tanggal: Long, jamMulaiMenit: Int, durasiMenit: Int, excludeId: Long?) = com.example.kontenin.contract.ConflictCheckResult.NoConflict
    }

    @Before
    fun setUp() {
        clock = FixedClock(Instant.parse("2026-10-31T01:00:00Z"))
        calculator = ReminderTimeCalculator(clock)
        fakeAlarmPort = FakeReminderAlarmPort()
        scheduler = ReminderSchedulerImpl(fakeAlarmPort, calculator, { jobGateway })
    }

    private fun createJob(
        id: Long = 1L,
        tanggalEpochDay: Long = LocalDate.of(2026, 11, 20).toEpochDay(),
        jamMulaiMenit: Int = 600
    ): Job {
        return Job(
            id = id,
            namaPengantin1 = "Budi",
            namaPengantin2 = "Rina",
            tanggal = tanggalEpochDay,
            jamMulaiMenit = jamMulaiMenit,
            durasiMenit = 240,
            acara = "Resepsi",
            alamat = "Jl. Test No. 1",
            shareloc = "",
            sumberJob = "Vendor A",
            fee = 2000000L,
            dibayar = 0L,
            catatan = "",
            createdAt = 0L,
            updatedAt = 0L
        )
    }

    @Test
    fun `recover schedules all future reminders for jobs in database`() = runBlocking {
        jobGatewayFlow.value = listOf(createJob(1L), createJob(2L))

        val result = scheduler.recover(RecoveryReason.STARTUP)

        assertEquals(8, result.scheduled)
        assertEquals(0, result.skipped)
        assertFalse(result.needsRecovery)
        assertEquals(8, fakeAlarmPort.scheduledAlarms.size)
    }

    @Test
    fun `recover skips past reminders`() = runBlocking {
        val today = LocalDate.of(2026, 10, 31).toEpochDay()
        jobGatewayFlow.value = listOf(createJob(1L, today, 600))

        val result = scheduler.recover(RecoveryReason.STARTUP)

        assertEquals(0, result.scheduled)
        assertEquals(4, result.skipped)
        assertTrue(fakeAlarmPort.scheduledAlarms.isEmpty())
    }

    @Test
    fun `recover cancels stale alarms not in database`() = runBlocking {
        val key1 = ReminderKey(1L, ReminderKind.H7)
        val key2 = ReminderKey(1L, ReminderKind.H3)
        fakeAlarmPort.registeredKeys = mutableSetOf(key1, key2)

        jobGatewayFlow.value = listOf(createJob(2L))

        val result = scheduler.recover(RecoveryReason.STARTUP)

        assertEquals(4, result.scheduled)
        assertTrue(fakeAlarmPort.cancelledKeys.contains(key1))
        assertTrue(fakeAlarmPort.cancelledKeys.contains(key2))
    }

    @Test
    fun `recover is idempotent`() = runBlocking {
        jobGatewayFlow.value = listOf(createJob(1L))

        val result1 = scheduler.recover(RecoveryReason.STARTUP)
        val result2 = scheduler.recover(RecoveryReason.STARTUP)

        assertEquals(result1.scheduled, result2.scheduled)
        assertEquals(result1.skipped, result2.skipped)
        assertEquals(4, fakeAlarmPort.activeAlarms.size)
    }

    @Test
    fun `recover handles empty database`() = runBlocking {
        jobGatewayFlow.value = emptyList()

        val result = scheduler.recover(RecoveryReason.STARTUP)

        assertEquals(0, result.scheduled)
        assertEquals(0, result.skipped)
    }

    @Test
    fun `recover handles multiple jobs with different dates`() = runBlocking {
        jobGatewayFlow.value = listOf(
            createJob(1L, LocalDate.of(2026, 11, 20).toEpochDay()),
            createJob(2L, LocalDate.of(2026, 12, 25).toEpochDay())
        )

        val result = scheduler.recover(RecoveryReason.STARTUP)

        assertEquals(8, result.scheduled)
    }

    @Test
    fun `schedule then cancel uses same identity`() = runBlocking {
        val job = createJob(42L)

        val scheduleResult = scheduler.schedule(job)
        assertEquals(4, scheduleResult.scheduled)

        val cancelResult = scheduler.cancel(42L)
        assertEquals(4, cancelResult.scheduled)

        assertTrue(fakeAlarmPort.cancelledKeys.size >= 4)
    }

    @Test
    fun `large job id does not cause collision`() = runBlocking {
        val job1 = createJob(Long.MAX_VALUE - 1)
        val job2 = createJob(Long.MAX_VALUE)

        val result1 = scheduler.schedule(job1)
        val result2 = scheduler.schedule(job2)

        assertEquals(4, result1.scheduled)
        assertEquals(4, result2.scheduled)
        assertEquals(8, fakeAlarmPort.scheduledAlarms.size)
    }

    @Test
    fun `editing job into past cancels old future alarms`() = runBlocking {
        scheduler.schedule(createJob(42L))
        scheduler.schedule(createJob(42L, LocalDate.of(2026, 10, 1).toEpochDay()))
        assertTrue(fakeAlarmPort.registeredKeys.isEmpty())
    }

    @Test fun `boot restores OS alarms even when registry survived`() = runBlocking {
        jobGatewayFlow.value = listOf(createJob(1L))
        scheduler.recover(RecoveryReason.STARTUP)
        val before = fakeAlarmPort.activeAlarms.toMap()
        fakeAlarmPort.activeAlarms.clear()
        scheduler.recover(RecoveryReason.BOOT)
        assertEquals(before, fakeAlarmPort.activeAlarms)
    }

    @Test fun `system timezone changes preserve WIB schedule`() = runBlocking {
        val original = java.util.TimeZone.getDefault()
        try {
            jobGatewayFlow.value = listOf(createJob(1L))
            scheduler.recover(RecoveryReason.STARTUP)
            val before = fakeAlarmPort.activeAlarms.toMap()
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
            scheduler.recover(RecoveryReason.STARTUP)
            assertEquals(before, fakeAlarmPort.activeAlarms)
        } finally { java.util.TimeZone.setDefault(original) }
    }

    @Test fun `clock moves forward and recovery cancels elapsed alarms`() = runBlocking {
        jobGatewayFlow.value = listOf(createJob(1L))
        scheduler.recover(RecoveryReason.STARTUP)
        val later = ReminderSchedulerImpl(fakeAlarmPort,
            ReminderTimeCalculator(FixedClock(Instant.parse("2026-11-21T00:00:00Z")))) { jobGateway }
        val result = later.recover(RecoveryReason.STARTUP)
        assertEquals(4, result.skipped)
        assertTrue(fakeAlarmPort.activeAlarms.isEmpty())
    }

    private class FakeReminderAlarmPort : ReminderAlarmPort {
        var registeredKeys = mutableSetOf<ReminderKey>()
        val scheduledAlarms = mutableListOf<ReminderAlarm>()
        val activeAlarms = mutableMapOf<ReminderKey, Long>()
        val cancelledKeys = mutableSetOf<ReminderKey>()

        override suspend fun registeredKeys(): Set<ReminderKey> = registeredKeys

        override suspend fun capabilities(): ReminderCapabilities =
            ReminderCapabilities(true, true)

        override suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult {
            scheduledAlarms.add(alarm)
            activeAlarms[alarm.key] = alarm.triggerAtMillis
            registeredKeys.add(alarm.key)
            return AlarmResult.Scheduled(precision)
        }

        override suspend fun cancel(key: ReminderKey): AlarmResult {
            cancelledKeys.add(key)
            activeAlarms.remove(key)
            registeredKeys.remove(key)
            return AlarmResult.Cancelled
        }
    }
}