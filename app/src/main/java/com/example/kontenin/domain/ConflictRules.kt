package com.example.kontenin.domain

import com.example.kontenin.model.Job

/** Shared scheduling rules: absolute, half-open minute intervals. */
object ConflictRules {
    fun toAbsoluteMinutes(tanggalEpochDay: Long, jamMulaiMenit: Int): Long =
        tanggalEpochDay * 1440L + jamMulaiMenit

    fun isOverlapping(startA: Long, endA: Long, startB: Long, endB: Long): Boolean =
        startA < endB && startB < endA

    fun findConflicts(
        tanggal: Long,
        jamMulaiMenit: Int,
        durasiMenit: Int,
        allJobs: Collection<Job>,
        excludeId: Long? = null
    ): List<Job> {
        val start = toAbsoluteMinutes(tanggal, jamMulaiMenit)
        val end = start + durasiMenit
        return allJobs.filter { job ->
            job.id != excludeId && job.tanggal in (tanggal - 1)..(tanggal + 1) &&
                isOverlapping(start, end,
                    toAbsoluteMinutes(job.tanggal, job.jamMulaiMenit),
                    toAbsoluteMinutes(job.tanggal, job.jamMulaiMenit) + job.durasiMenit)
        }
    }
}
