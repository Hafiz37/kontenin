package com.example.kontenin.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.contract.ConflictCheckResult
import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.JobResult
import com.example.kontenin.contract.PaymentUpdateResult
import com.example.kontenin.data.local.JobDao
import com.example.kontenin.data.local.KonteninDatabase
import com.example.kontenin.model.JobDraft
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.FixedClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomJobGatewayTest {
    private val name = "room-job-gateway-test"
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: KonteninDatabase
    private lateinit var gateway: RoomJobGateway
    private val clock = FixedClock(java.time.Instant.parse("2025-01-15T10:00:00Z"))

    @Before fun open() {
        db = database()
        gateway = RoomJobGateway(db.jobDao(), clock)
    }

    @After fun close() {
        if (::db.isInitialized && db.isOpen) db.close()
        context.deleteDatabase(name)
    }

    private fun database() = Room.databaseBuilder(context, KonteninDatabase::class.java, name)
        .allowMainThreadQueries().build()

    private fun sampleDraft() = JobDraft(
        namaPengantin1 = "Ayu",
        namaPengantin2 = "Bima",
        tanggal = 1_800_000_000L,
        jamMulaiMenit = 600,
        durasiMenit = 120,
        acara = "Akad",
        alamat = "Bandung",
        shareloc = "https://maps.example",
        sumberJob = "Instagram",
        fee = 5_000_000L,
        dibayar = 1_000_000L,
        catatan = "Catatan"
    )

    @Test fun saveJobPersistsAfterRestart() = runBlocking {
        val result = gateway.saveJob(sampleDraft())
        assertTrue(result is JobResult.Success)
        val job = (result as JobResult.Success).job
        assertNotNull(job.id)

        db.close()
        db = database()
        gateway = RoomJobGateway(db.jobDao(), clock)

        val reloaded = gateway.observeJob(job.id).first()
        assertNotNull(reloaded)
        assertEquals(job.namaPengantin1, reloaded!!.namaPengantin1)
        assertEquals(job.tanggal, reloaded.tanggal)
        assertEquals(job.fee, reloaded.fee)
        assertEquals(job.createdAt, reloaded.createdAt)
        assertEquals(job.updatedAt, reloaded.updatedAt)
    }

    @Test fun updateJobPreservesCreatedAtUpdatesUpdatedAt() = runBlocking {
        val saveResult = gateway.saveJob(sampleDraft())
        val job = (saveResult as JobResult.Success).job
        val originalCreatedAt = job.createdAt
        val originalUpdatedAt = job.updatedAt

        Thread.sleep(10)
        val updatedDraft = sampleDraft().copy(namaPengantin1 = "Ayu Updated")
        val updateResult = gateway.updateJob(job.id, updatedDraft)
        assertTrue(updateResult is JobResult.Success)
        val updated = (updateResult as JobResult.Success).job

        assertEquals(originalCreatedAt, updated.createdAt)
        assertTrue(updated.updatedAt > originalUpdatedAt)
        assertEquals("Ayu Updated", updated.namaPengantin1)

        db.close()
        db = database()
        gateway = RoomJobGateway(db.jobDao(), clock)

        val reloaded = gateway.observeJob(job.id).first()
        assertEquals(originalCreatedAt, reloaded!!.createdAt)
        assertEquals(updated.updatedAt, reloaded.updatedAt)
    }

    @Test fun duplicateCreatesNewId() = runBlocking {
        val saveResult = gateway.saveJob(sampleDraft())
        val job = (saveResult as JobResult.Success).job

        val duplicateDraft = sampleDraft().copy(namaPengantin1 = "Copy")
        val dupResult = gateway.saveJob(duplicateDraft)
        assertTrue(dupResult is JobResult.Success)
        val dupJob = (dupResult as JobResult.Success).job

        assertTrue(dupJob.id != job.id)
        assertEquals("Copy", dupJob.namaPengantin1)

        val allJobs = gateway.observeAllJobs().first()
        assertEquals(2, allJobs.size)
    }

    @Test fun deleteJobRemovesPersistently() = runBlocking {
        val saveResult = gateway.saveJob(sampleDraft())
        val job = (saveResult as JobResult.Success).job

        val deleteResult = gateway.deleteJob(job.id)
        assertTrue(deleteResult is DeleteResult.Success)

        val reloaded = gateway.observeJob(job.id).first()
        assertNull(reloaded)

        db.close()
        db = database()
        gateway = RoomJobGateway(db.jobDao(), clock)

        val afterRestart = gateway.observeJob(job.id).first()
        assertNull(afterRestart)
    }

    @Test fun saveJobValidationRejectsInvalidDraft() = runBlocking {
        val invalidDraft = JobDraft(
            namaPengantin1 = "Test",
            namaPengantin2 = "Test",
            tanggal = null,
            jamMulaiMenit = 600,
            durasiMenit = 120,
            fee = 5_000_000L
        )
        val result = gateway.saveJob(invalidDraft)
        assertTrue(result is JobResult.Error)
        assertEquals("Tanggal harus diisi", (result as JobResult.Error).message)
    }

    @Test fun saveJobRejectsNegativeFee() = runBlocking {
        val draft = sampleDraft().copy(fee = -1000L)
        val result = gateway.saveJob(draft)
        assertTrue(result is JobResult.Error)
        assertEquals("Fee tidak boleh negatif", (result as JobResult.Error).message)
    }

    @Test fun saveJobRejectsDibayarExceedsFee() = runBlocking {
        val draft = sampleDraft().copy(dibayar = 6_000_000L)
        val result = gateway.saveJob(draft)
        assertTrue(result is JobResult.Error)
        assertEquals("Jumlah dibayar tidak boleh melebihi fee", (result as JobResult.Error).message)
    }

    @Test fun updateJobNotFoundReturnsError() = runBlocking {
        val result = gateway.updateJob(999L, sampleDraft())
        assertTrue(result is JobResult.Error)
        assertEquals("Job tidak ditemukan", (result as JobResult.Error).message)
    }

    @Test fun deleteJobNotFoundReturnsError() = runBlocking {
        val result = gateway.deleteJob(999L)
        assertTrue(result is DeleteResult.Error)
        assertEquals("Job tidak ditemukan", (result as DeleteResult.Error).message)
    }

    @Test fun updatePaymentNotFoundReturnsError() = runBlocking {
        val result = gateway.updatePayment(999L, 1000L)
        assertTrue(result is PaymentUpdateResult.Error)
        assertEquals("Job tidak ditemukan", (result as PaymentUpdateResult.Error).message)
    }

    @Test fun updatePaymentValidatesRange() = runBlocking {
        val saveResult = gateway.saveJob(sampleDraft())
        val job = (saveResult as JobResult.Success).job

        var result = gateway.updatePayment(job.id, -100L)
        assertTrue(result is PaymentUpdateResult.Error)

        result = gateway.updatePayment(job.id, job.fee + 1000L)
        assertTrue(result is PaymentUpdateResult.Error)
    }

    @Test fun updatePaymentSuccessUpdatesJob() = runBlocking {
        val saveResult = gateway.saveJob(sampleDraft())
        val job = (saveResult as JobResult.Success).job

        val result = gateway.updatePayment(job.id, job.fee)
        assertTrue(result is PaymentUpdateResult.Success)
        val updated = (result as PaymentUpdateResult.Success).job

        assertEquals(job.fee, updated.dibayar)
        assertTrue(updated.updatedAt >= job.updatedAt)
    }

    @Test fun paymentValidationIsAtomicAndObservedRecapUpdatesImmediately() = runBlocking {
        val zeroFee = gateway.saveJob(sampleDraft().copy(fee = 0L, dibayar = 0L)) as JobResult.Success
        val deposit = gateway.saveJob(sampleDraft()) as JobResult.Success
        val paid = gateway.saveJob(sampleDraft().copy(namaPengantin1 = "Lunas", fee = 300L, dibayar = 0L)) as JobResult.Success

        assertTrue(gateway.updatePayment(zeroFee.job.id, 0L) is PaymentUpdateResult.Success)
        assertTrue(gateway.updatePayment(deposit.job.id, 2_000_000L) is PaymentUpdateResult.Success)
        assertTrue(gateway.updatePayment(paid.job.id, 300L) is PaymentUpdateResult.Success)

        val beforeInvalid = db.jobDao().getById(deposit.job.id)!!
        assertTrue(gateway.updatePayment(deposit.job.id, deposit.job.fee + 1) is PaymentUpdateResult.Error)
        assertTrue(gateway.updatePayment(deposit.job.id, -1) is PaymentUpdateResult.Error)
        val afterInvalid = db.jobDao().getById(deposit.job.id)!!
        assertEquals(beforeInvalid.dibayar, afterInvalid.dibayar)
        assertEquals(beforeInvalid.updatedAt, afterInvalid.updatedAt)

        assertEquals(2_000_000L, gateway.observeAllJobs().first().first { it.id == deposit.job.id }.dibayar)
    }

    @Test fun conflictSearchIncludesPreviousDayAndKeepsBackToBackFree() = runBlocking {
        val day = 1_800_000_000L
        val previousNight = gateway.saveJob(sampleDraft().copy(tanggal = day - 1, jamMulaiMenit = 23 * 60, durasiMenit = 120)) as JobResult.Success
        val crossing = gateway.checkConflict(day, 30, 60, null) as ConflictCheckResult.HasConflict
        assertEquals(listOf(previousNight.job.id), crossing.conflictingJobs.map { it.id })
        assertEquals(ConflictCheckResult.NoConflict, gateway.checkConflict(day - 1, 25 * 60, 60, null))
    }

    @Test fun checkConflictDetectsOverlap() = runBlocking {
        val draft1 = sampleDraft().copy(tanggal = 1_800_000_000L, jamMulaiMenit = 600, durasiMenit = 120)
        val draft2 = sampleDraft().copy(namaPengantin1 = "Budi", namaPengantin2 = "Citra", tanggal = 1_800_000_000L, jamMulaiMenit = 660, durasiMenit = 120)

        gateway.saveJob(draft1)
        gateway.saveJob(draft2)

        val result = gateway.checkConflict(1_800_000_000L, 630, 60, null)
        assertTrue(result is ConflictCheckResult.HasConflict)
        val conflicts = (result as ConflictCheckResult.HasConflict).conflictingJobs
        assertEquals(2, conflicts.size)
    }

    @Test fun checkConflictExcludesId() = runBlocking {
        val draft = sampleDraft().copy(tanggal = 1_800_000_000L, jamMulaiMenit = 600, durasiMenit = 120)
        val saveResult = gateway.saveJob(draft)
        val job = (saveResult as JobResult.Success).job

        val result = gateway.checkConflict(1_800_000_000L, 600, 120, job.id)
        assertTrue(result is ConflictCheckResult.NoConflict)
    }

    @Test fun checkConflictNoOverlapReturnsNoConflict() = runBlocking {
        val draft1 = sampleDraft().copy(tanggal = 1_800_000_000L, jamMulaiMenit = 600, durasiMenit = 120)
        val draft2 = sampleDraft().copy(namaPengantin1 = "Budi", namaPengantin2 = "Citra", tanggal = 1_800_000_000L, jamMulaiMenit = 800, durasiMenit = 120)

        gateway.saveJob(draft1)
        gateway.saveJob(draft2)

        val result = gateway.checkConflict(1_800_000_000L, 1000, 60, null)
        assertTrue(result is ConflictCheckResult.NoConflict)
    }

    @Test fun observeAllJobsSortedByTanggalDesc() = runBlocking {
        val draft1 = sampleDraft().copy(tanggal = 1_800_000_000L)
        val draft2 = sampleDraft().copy(namaPengantin1 = "Budi", namaPengantin2 = "Citra", tanggal = 1_900_000_000L)
        val draft3 = sampleDraft().copy(namaPengantin1 = "Dewi", namaPengantin2 = "Eka", tanggal = 1_700_000_000L)

        gateway.saveJob(draft1)
        gateway.saveJob(draft2)
        gateway.saveJob(draft3)

        val jobs = gateway.observeAllJobs().first()
        assertEquals(3, jobs.size)
        assertEquals(1_900_000_000L, jobs[0].tanggal)
        assertEquals(1_800_000_000L, jobs[1].tanggal)
        assertEquals(1_700_000_000L, jobs[2].tanggal)
    }

    @Test fun doubleSaveDoesNotCreateDuplicate() = runBlocking {
        val draft = sampleDraft()
        val result1 = gateway.saveJob(draft)
        assertTrue(result1 is JobResult.Success)

        val result2 = gateway.saveJob(draft)
        assertTrue(result2 is JobResult.Success)

        val allJobs = gateway.observeAllJobs().first()
        assertEquals(1, allJobs.size)
    }
}
