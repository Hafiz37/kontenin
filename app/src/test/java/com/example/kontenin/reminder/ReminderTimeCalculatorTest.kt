package com.example.kontenin.reminder

import com.example.kontenin.contract.ReminderKind
import com.example.kontenin.model.Job
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.FixedClock
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ReminderTimeCalculatorTest {

    private lateinit var calculator: ReminderTimeCalculator
    private lateinit var clock: FixedClock

    @Before
    fun setUp() {
        clock = FixedClock(Instant.parse("2026-10-31T01:00:00Z")) // 2026-10-31 08:00 WIB
        calculator = ReminderTimeCalculator(clock)
    }

    private fun createJob(
        tanggalEpochDay: Long = LocalDate.of(2026, 11, 20).toEpochDay(),
        jamMulaiMenit: Int = 600
    ): Job {
        return Job(
            id = 1L,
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
    fun `H-7 H-3 H-1 at 08-00 WIB and 3 hours before for future event`() {
        val job = createJob()
        val reminders = calculator.calculateReminderTimes(job)

        assertEquals(4, reminders.size)
        val kinds = reminders.map { it.kind }.toSet()
        assertTrue(kinds.contains(ReminderKind.H7))
        assertTrue(kinds.contains(ReminderKind.H3))
        assertTrue(kinds.contains(ReminderKind.H1))
        assertTrue(kinds.contains(ReminderKind.THREE_HOURS))

        for (reminder in reminders) {
            assertTrue("All reminders must be in future", reminder.triggerAtMillis > clock.nowEpochMillis())
        }
    }

    @Test
    fun `skips past reminders for event today`() {
        val today = LocalDate.of(2026, 10, 31).toEpochDay()
        val job = createJob(tanggalEpochDay = today, jamMulaiMenit = 600)
        val reminders = calculator.calculateReminderTimes(job)

        assertTrue("All past reminders skipped", reminders.isEmpty())
    }

    @Test
    fun `skips past reminders for event less than 3 hours away`() {
        val clock = FixedClock(Instant.parse("2026-10-31T06:00:00Z")) // 2026-10-31 13:00 WIB
        val calculator = ReminderTimeCalculator(clock)
        val today = LocalDate.of(2026, 10, 31).toEpochDay()
        val job = createJob(tanggalEpochDay = today, jamMulaiMenit = 900) // 15:00 WIB

        val reminders = calculator.calculateReminderTimes(job)

        assertTrue("All reminders should be skipped for event less than 3 hours away", reminders.isEmpty())
        assertEquals(4, calculator.calculateSkippedCount(job))
    }

    @Test
    fun `handles month boundary correctly`() {
        val clock = FixedClock(Instant.parse("2026-01-31T01:00:00Z")) // 2026-01-31 08:00 WIB
        val calculator = ReminderTimeCalculator(clock)
        val job = createJob(tanggalEpochDay = LocalDate.of(2026, 2, 10).toEpochDay())

        val reminders = calculator.calculateReminderTimes(job)

        assertEquals(4, reminders.size)
        for (reminder in reminders) {
            assertTrue(reminder.triggerAtMillis > clock.nowEpochMillis())
        }
    }

    @Test
    fun `handles year boundary correctly`() {
        val clock = FixedClock(Instant.parse("2025-12-31T01:00:00Z")) // 2025-12-31 08:00 WIB
        val calculator = ReminderTimeCalculator(clock)
        val job = createJob(tanggalEpochDay = LocalDate.of(2026, 1, 10).toEpochDay())

        val reminders = calculator.calculateReminderTimes(job)

        assertEquals(4, reminders.size)
    }

    @Test
    fun `skipped count matches past reminders`() {
        val today = LocalDate.of(2026, 10, 31).toEpochDay()
        val job = createJob(tanggalEpochDay = today, jamMulaiMenit = 600)

        val skipped = calculator.calculateSkippedCount(job)

        assertEquals(4, skipped)
    }

    @Test
    fun `large job id does not affect calculation`() {
        val job = createJob().copy(id = Long.MAX_VALUE)
        val reminders = calculator.calculateReminderTimes(job)

        assertEquals(4, reminders.size)
    }

    @Test
    fun `different reminder kinds produce correct times`() {
        val job = createJob(tanggalEpochDay = LocalDate.of(2026, 11, 20).toEpochDay(), jamMulaiMenit = 600)
        val reminders = calculator.calculateReminderTimes(job)

        val h7 = reminders.first { it.kind == ReminderKind.H7 }
        val h3 = reminders.first { it.kind == ReminderKind.H3 }
        val h1 = reminders.first { it.kind == ReminderKind.H1 }
        val threeHours = reminders.first { it.kind == ReminderKind.THREE_HOURS }

        assertTrue(h7.triggerAtMillis < h3.triggerAtMillis)
        assertTrue(h3.triggerAtMillis < h1.triggerAtMillis)
        assertTrue(h1.triggerAtMillis < threeHours.triggerAtMillis)
    }
}