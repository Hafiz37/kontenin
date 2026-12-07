package com.example.kontenin.reminder

import com.example.kontenin.contract.ReminderKind
import com.example.kontenin.model.Job
import com.example.kontenin.util.AppClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ReminderTimeCalculator(
    private val clock: AppClock,
    private val zoneId: ZoneId = ZoneId.of("Asia/Jakarta")
) {

    data class ReminderTime(
        val kind: ReminderKind,
        val triggerAtMillis: Long
    )

    fun calculateReminderTimes(job: Job): List<ReminderTime> {
        val now = clock.nowEpochMillis()
        val eventDate = LocalDate.ofEpochDay(job.tanggal)
        val eventTimeMillis = eventDate
            .atTime(job.jamMulaiMenit / 60, job.jamMulaiMenit % 60)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val reminderTimes = mutableListOf<ReminderTime>()

        val h7 = eventDate.minusDays(7)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (h7 > now) reminderTimes.add(ReminderTime(ReminderKind.H7, h7))

        val h3 = eventDate.minusDays(3)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (h3 > now) reminderTimes.add(ReminderTime(ReminderKind.H3, h3))

        val h1 = eventDate.minusDays(1)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (h1 > now) reminderTimes.add(ReminderTime(ReminderKind.H1, h1))

        val threeHours = eventTimeMillis - (3 * 3600 * 1000L)
        if (threeHours > now) reminderTimes.add(ReminderTime(ReminderKind.THREE_HOURS, threeHours))

        return reminderTimes
    }

    fun calculateSkippedCount(job: Job): Int {
        val now = clock.nowEpochMillis()
        val eventDate = LocalDate.ofEpochDay(job.tanggal)
        val eventTimeMillis = eventDate
            .atTime(job.jamMulaiMenit / 60, job.jamMulaiMenit % 60)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        var skipped = 0

        val h7 = eventDate.minusDays(7)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (h7 <= now) skipped++

        val h3 = eventDate.minusDays(3)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (h3 <= now) skipped++

        val h1 = eventDate.minusDays(1)
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        if (h1 <= now) skipped++

        val threeHours = eventTimeMillis - (3 * 3600 * 1000L)
        if (threeHours <= now) skipped++

        return skipped
    }

    fun calculateNextAlarm(kind: ReminderKind, eventDateEpochDay: Long, jamMulaiMenit: Int, includePast: Boolean = false): Long? {
        val eventDate = LocalDate.ofEpochDay(eventDateEpochDay)
        val eventTimeMillis = eventDate
            .atTime(jamMulaiMenit / 60, jamMulaiMenit % 60)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val triggerTime = when (kind) {
            ReminderKind.H7 -> eventDate.minusDays(7)
                .atTime(8, 0)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            ReminderKind.H3 -> eventDate.minusDays(3)
                .atTime(8, 0)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            ReminderKind.H1 -> eventDate.minusDays(1)
                .atTime(8, 0)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            ReminderKind.THREE_HOURS -> eventTimeMillis - (3 * 3600 * 1000L)
        }

        val now = clock.nowEpochMillis()
        return if (includePast || triggerTime > now) triggerTime else null
    }
}