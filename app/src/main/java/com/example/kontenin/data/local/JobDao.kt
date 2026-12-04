package com.example.kontenin.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class JobDao {
    /** Shared by every repository and backup engine using this DAO instance. */
    val mutationGate = kotlinx.coroutines.sync.Mutex()

    @Query("SELECT * FROM jobs ORDER BY tanggal ASC, jamMulaiMenit ASC, id ASC")
    abstract fun observeAll(): Flow<List<JobEntity>>

    @Query("SELECT * FROM jobs WHERE id = :id LIMIT 1")
    abstract fun observeById(id: Long): Flow<JobEntity?>

    @Query("SELECT * FROM jobs WHERE id = :id LIMIT 1")
    abstract suspend fun getById(id: Long): JobEntity?

    @Insert
    protected abstract suspend fun insertRow(job: JobEntity): Long

    @androidx.room.SkipQueryVerification
    @Query("SELECT seq FROM sqlite_sequence WHERE name = 'jobs'")
    protected abstract suspend fun sequence(): Long?

    @Query("SELECT CASE WHEN NOT EXISTS(SELECT 1 FROM jobs WHERE id = 1) THEN 1 ELSE (SELECT MIN(j.id + 1) FROM jobs j WHERE j.id < 9223372036854775807 AND NOT EXISTS(SELECT 1 FROM jobs n WHERE n.id = j.id + 1)) END")
    protected abstract suspend fun availableId(): Long?

    /** Explicit backup IDs advance SQLite's sequence; exhaustion needs an unused positive gap. */
    @Transaction
    open suspend fun insert(job: JobEntity): Long {
        val row = if (job.id == 0L && sequence() == Long.MAX_VALUE) {
            job.copy(id = checkNotNull(availableId()) { "No available job ID" })
        } else job
        return insertRow(row)
    }

    @Query("UPDATE jobs SET namaPengantin1=:namaPengantin1, namaPengantin2=:namaPengantin2, tanggal=:tanggal, jamMulaiMenit=:jamMulaiMenit, durasiMenit=:durasiMenit, acara=:acara, alamat=:alamat, shareloc=:shareloc, sumberJob=:sumberJob, fee=:fee, dibayar=:dibayar, catatan=:catatan, updatedAt=:updatedAt WHERE id=:id")
    abstract suspend fun updateFields(
        id: Long, namaPengantin1: String, namaPengantin2: String, tanggal: Long,
        jamMulaiMenit: Int, durasiMenit: Int, acara: String, alamat: String,
        shareloc: String, sumberJob: String, fee: Long, dibayar: Long,
        catatan: String, updatedAt: Long
    ): Int

    @Query("DELETE FROM jobs WHERE id = :id")
    abstract suspend fun delete(id: Long): Int

    @Query("UPDATE jobs SET dibayar = :dibayar, updatedAt = :updatedAt WHERE id = :id AND :dibayar >= 0 AND :dibayar <= fee")
    abstract suspend fun updatePayment(id: Long, dibayar: Long, updatedAt: Long): Int

    @Query("SELECT * FROM jobs WHERE tanggal >= :fromInclusive AND tanggal <= :toInclusive ORDER BY tanggal, jamMulaiMenit, id")
    abstract suspend fun findConflictCandidates(fromInclusive: Long, toInclusive: Long): List<JobEntity>

    /** Half-open date range, with optional ID exclusion for editing a candidate. */
    @Query("SELECT * FROM jobs WHERE tanggal >= :fromInclusive AND tanggal < :toExclusive AND (:excludeId IS NULL OR id != :excludeId) ORDER BY tanggal, jamMulaiMenit, id")
    abstract suspend fun findCandidatesInDateRange(fromInclusive: Long, toExclusive: Long, excludeId: Long? = null): List<JobEntity>

    @Query("SELECT * FROM jobs WHERE namaPengantin1 = :namaPengantin1 AND namaPengantin2 = :namaPengantin2 AND tanggal = :tanggal AND jamMulaiMenit = :jamMulaiMenit AND durasiMenit = :durasiMenit AND acara = :acara AND alamat = :alamat AND shareloc = :shareloc AND sumberJob = :sumberJob AND fee = :fee AND dibayar = :dibayar AND catatan = :catatan LIMIT 1")
    abstract suspend fun findIdentical(
        namaPengantin1: String, namaPengantin2: String, tanggal: Long,
        jamMulaiMenit: Int, durasiMenit: Int, acara: String, alamat: String,
        shareloc: String, sumberJob: String, fee: Long, dibayar: Long,
        catatan: String
    ): JobEntity?

    @Query("SELECT * FROM jobs ORDER BY tanggal ASC, jamMulaiMenit ASC, id ASC")
    abstract suspend fun snapshot(): List<JobEntity>

    @Query("DELETE FROM jobs")
    protected abstract suspend fun deleteAllRows()

    @Insert
    protected abstract suspend fun insertAllRows(jobs: List<JobEntity>)

    /** Atomic replacement; any exception from the batch insert rolls back the deletion too. */
    @Transaction
    open suspend fun replaceAll(jobs: List<JobEntity>) {
        deleteAllRows()
        insertAllRows(jobs)
    }
}
