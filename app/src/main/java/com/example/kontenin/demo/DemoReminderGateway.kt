package com.example.kontenin.demo

import com.example.kontenin.contract.*
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Implementasi demo/simulasi ReminderGateway untuk tahap frontend (FE-16).
 *
 * Mengelola state izin simulasi (NotRequested, Granted, Denied),
 * pengujian pengingat tanpa notifikasi OS sungguhan,
 * serta kalkulasi 4 pengingat otomatis (H-7, H-3, H-1, 3 jam)
 * untuk mendeteksi pengingat yang terlewat (FR-4.4, OQ-6).
 */
class DemoReminderGateway(
    private val clock: AppClock = SystemClock(),
    var scenario: DemoScenario = DemoScenario.SUCCESS
) : ReminderGateway, PermissionPreview, ReminderScheduler {

    override suspend fun schedule(job: com.example.kontenin.model.Job): ReminderSyncResult {
        val result = scheduleJobReminders(job)
        return ReminderSyncResult(result.scheduledCount, result.skippedCount, result.needsRecovery)
    }

    override suspend fun cancel(jobId: Long): ReminderSyncResult {
        cancelJobReminders(jobId)
        return ReminderSyncResult(4, 0, false)
    }

    // Default status izin dalam sesi demo
    var notificationPermissionStatus: PermissionStatus = PermissionStatus.NotRequested
    var exactAlarmPermissionStatus: PermissionStatus = PermissionStatus.NotRequested

    var simulateTestReminderFailure: Boolean = false
    val scheduledJobs = mutableMapOf<Long, com.example.kontenin.model.Job>()
    val cancelledJobs = mutableListOf<Long>()

    // Untuk kompatibilitas jika dipanggil dengan constructor 1 parameter DemoScenario
    constructor(scenario: DemoScenario) : this(SystemClock(), scenario)

    override suspend fun getNotificationPermissionStatus(): PermissionStatus {
        return notificationPermissionStatus
    }

    override suspend fun getExactAlarmPermissionStatus(): PermissionStatus {
        return exactAlarmPermissionStatus
    }

    override suspend fun testReminder(): TestReminderResult {
        if (simulateTestReminderFailure || scenario == DemoScenario.SAVE_ERROR) {
            return TestReminderResult.Failed("Simulasi kegagalan sistem pengingat")
        }
        return when (notificationPermissionStatus) {
            PermissionStatus.Granted -> TestReminderResult.Scheduled
            else -> TestReminderResult.PermissionDenied
        }
    }

    override suspend fun scheduleJobReminders(
        job: com.example.kontenin.model.Job
    ): ReminderScheduleResult {
        require(job.id > 0)
        scheduledJobs[job.id] = job
        val now = clock.nowEpochMillis()
        val zoneId = ZoneId.of("Asia/Jakarta")

        val eventDate = LocalDate.ofEpochDay(job.tanggal)
        val eventTimeMillis = eventDate
            .atTime(job.jamMulaiMenit / 60, job.jamMulaiMenit % 60)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        // 4 pengingat otomatis PRD FR-4:
        // 1. H-7 pukul 08.00
        val reminderH7 = eventDate.minusDays(7)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        // 2. H-3 pukul 08.00
        val reminderH3 = eventDate.minusDays(3)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        // 3. H-1 pukul 08.00
        val reminderH1 = eventDate.minusDays(1)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        // 4. 3 jam sebelum acara dimulai
        val reminder3Hours = eventTimeMillis - (3 * 3600 * 1000L)

        val reminderTimes = listOf(reminderH7, reminderH3, reminderH1, reminder3Hours)

        var scheduled = 0
        var skipped = 0

        for (time in reminderTimes) {
            if (time > now) {
                scheduled++
            } else {
                skipped++
            }
        }

        return ReminderScheduleResult(
            scheduledCount = scheduled,
            skippedCount = skipped
        )
    }

    override suspend fun cancelJobReminders(jobId: Long) {
        scheduledJobs.remove(jobId)
        cancelledJobs.add(jobId)
    }

    // Helper untuk mengubah state izin secara eksplisit dalam testing / demo
    override fun setNotificationPermission(status: PermissionStatus) {
        notificationPermissionStatus = status
    }

    override fun setExactAlarmPermission(status: PermissionStatus) {
        exactAlarmPermissionStatus = status
    }
}
