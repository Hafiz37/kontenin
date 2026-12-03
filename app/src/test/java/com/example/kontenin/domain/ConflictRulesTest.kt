package com.example.kontenin.domain

import com.example.kontenin.model.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictRulesTest {
    private fun job(id: Long, day: Long, start: Int, duration: Int) = Job(
        id, "A", "B", day, start, duration, "Acara", "", "", "", 0, 0, "", 0, 0
    )

    @Test fun crossingMidnightAndFullDayIntervalsOverlapAcrossCandidateDays() {
        val day = 20_000L
        val midnightJob = job(1, day + 1, 30, 60)
        val conflicts = ConflictRules.findConflicts(day, 23 * 60, 120, listOf(midnightJob))
        assertEquals(listOf(midnightJob), conflicts)

        val fullDay = job(2, day, 0, 1440)
        assertEquals(listOf(fullDay), ConflictRules.findConflicts(day, 800, 1440, listOf(fullDay)))
    }

    @Test fun adjacentIntervalsDoNotOverlapAndEditExcludesSelf() {
        val day = 20_000L
        val adjacent = job(1, day, 600, 60)
        assertTrue(ConflictRules.findConflicts(day, 660, 30, listOf(adjacent)).isEmpty())
        assertTrue(ConflictRules.findConflicts(day, 600, 60, listOf(adjacent), excludeId = 1).isEmpty())
    }
}
