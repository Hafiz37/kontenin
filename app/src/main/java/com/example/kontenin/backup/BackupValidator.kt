package com.example.kontenin.backup

import com.example.kontenin.contract.BackupFailure
import com.example.kontenin.presentation.jobform.JobFormValidator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class BackupValidationException(
    val reason: BackupFailure,
    override val message: String
) : IllegalArgumentException(message)

/** Pure validation; never touches the database or alarms. */
object BackupValidator {
    const val MAX_BYTES = 10 * 1024 * 1024L
    const val MAX_JOBS = 1000

    internal fun reject(reason: BackupFailure, message: String): Nothing =
        throw BackupValidationException(reason, message)

    fun validate(document: BackupDocument) {
        if (document.app != "kontenin") reject(BackupFailure.INVALID_FORMAT, "File cadangan bukan milik Kontenin")
        if (document.schemaVersion != 1) reject(BackupFailure.UNSUPPORTED_SCHEMA, "Versi skema cadangan tidak didukung; hanya versi 1")
        timestamp(document.exportedAt, BackupFailure.INVALID_FORMAT, "exportedAt")
        if (document.jobs.size > MAX_JOBS) reject(BackupFailure.TOO_LARGE, "Cadangan melebihi batas 1000 job")
        val ids = HashSet<Long>()
        document.jobs.forEachIndexed { index, job ->
            fun invalid(field: String): Nothing = reject(BackupFailure.INVALID_JOB, "Job ke-${index + 1}: $field tidak valid")
            if (job.id <= 0 || !ids.add(job.id)) invalid("ID harus positif dan unik")
            with(JobFormValidator) {
                if (validateNamaPengantin1(job.namaPengantin1) != null) invalid("namaPengantin1")
                if (validateNamaPengantin2(job.namaPengantin2) != null) invalid("namaPengantin2")
                if (validateAcara(job.acara) != null) invalid("acara")
                if (validateSumberJob(job.sumberJob) != null) invalid("sumberJob")
                if (validateAlamat(job.alamat) != null) invalid("alamat")
                if (validateShareloc(job.shareloc) != null) invalid("shareloc")
                if (validateCatatan(job.catatan) != null) invalid("catatan")
            }
            if (job.jamMulaiMenit !in 0..1439) invalid("jamMulaiMenit")
            if (job.durasiMenit !in 30..1440 || job.durasiMenit % 30 != 0) invalid("durasiMenit")
            if (job.fee < 0 || job.dibayar < 0 || job.dibayar > job.fee) invalid("fee/dibayar")
            try {
                // Also require the event/end to fit epoch millis used by the alarm contract.
                LocalDate.ofEpochDay(job.tanggal).atStartOfDay(ZoneId.of("Asia/Jakarta"))
                    .plusMinutes(job.jamMulaiMenit.toLong() + job.durasiMenit)
                    .toInstant().toEpochMilli()
            } catch (_: java.time.DateTimeException) { invalid("tanggal")
            } catch (_: ArithmeticException) { invalid("tanggal") }
            timestamp(job.createdAt, BackupFailure.INVALID_JOB, "createdAt")
            timestamp(job.updatedAt, BackupFailure.INVALID_JOB, "updatedAt")
        }
    }

    private fun timestamp(value: Long, reason: BackupFailure, field: String) {
        try {
            Instant.ofEpochMilli(value).atZone(ZoneId.of("Asia/Jakarta"))
        } catch (_: java.time.DateTimeException) {
            reject(reason, "$field tidak representable")
        }
    }
}
