package com.example.kontenin.reminder

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.MainActivity
import com.example.kontenin.contract.JobGateway
import com.example.kontenin.model.Job
import com.example.kontenin.platform.NotificationRouteHandler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationNavigationTest {

    @Test
    fun extractJobId_validJobExists_returnsJobId() = runBlocking {
        val mockGateway = object : JobGateway {
            override fun observeAllJobs() = flowOf(emptyList<Job>())
            override fun observeJob(id: Long) = flowOf(
                Job(
                    id = 123L,
                    namaPengantin1 = "Andi",
                    namaPengantin2 = "Sari",
                    tanggal = System.currentTimeMillis(),
                    jamMulaiMenit = 600,
                    durasiMenit = 240,
                    acara = "Resepsi",
                    alamat = "",
                    shareloc = "",
                    sumberJob = "Instagram",
                    fee = 3500000L,
                    dibayar = 0L,
                    catatan = "",
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            override suspend fun saveJob(draft: com.example.kontenin.model.JobDraft) =
                com.example.kontenin.contract.JobResult.Error("Not implemented")
            override suspend fun updateJob(id: Long, draft: com.example.kontenin.model.JobDraft) =
                com.example.kontenin.contract.JobResult.Error("Not implemented")
            override suspend fun deleteJob(id: Long) =
                com.example.kontenin.contract.DeleteResult.Error("Not implemented")
            override suspend fun updatePayment(id: Long, dibayar: Long) =
                com.example.kontenin.contract.PaymentUpdateResult.Error("Not implemented")
            override suspend fun checkConflict(tanggal: Long, jamMulaiMenit: Int, durasiMenit: Int, excludeId: Long?) =
                com.example.kontenin.contract.ConflictCheckResult.NoConflict
        }
        
        val handler = NotificationRouteHandler(mockGateway)
        val intent = Intent().apply {
            putExtra("job_id", 123L)
        }
        
        val result = handler.extractJobId(intent)
        assertEquals(123L, result)
    }

    @Test
    fun extractJobId_jobNotFound_returnsNull() = runBlocking {
        val mockGateway = object : JobGateway {
            override fun observeAllJobs() = flowOf(emptyList<Job>())
            override fun observeJob(id: Long) = flowOf(null)
            override suspend fun saveJob(draft: com.example.kontenin.model.JobDraft) =
                com.example.kontenin.contract.JobResult.Error("Not implemented")
            override suspend fun updateJob(id: Long, draft: com.example.kontenin.model.JobDraft) =
                com.example.kontenin.contract.JobResult.Error("Not implemented")
            override suspend fun deleteJob(id: Long) =
                com.example.kontenin.contract.DeleteResult.Error("Not implemented")
            override suspend fun updatePayment(id: Long, dibayar: Long) =
                com.example.kontenin.contract.PaymentUpdateResult.Error("Not implemented")
            override suspend fun checkConflict(tanggal: Long, jamMulaiMenit: Int, durasiMenit: Int, excludeId: Long?) =
                com.example.kontenin.contract.ConflictCheckResult.NoConflict
        }
        
        val handler = NotificationRouteHandler(mockGateway)
        val intent = Intent().apply {
            putExtra("job_id", 999L)
        }
        
        val result = handler.extractJobId(intent)
        assertNull(result)
    }

    @Test
    fun extractJobId_missingExtra_returnsNull() = runBlocking {
        val mockGateway = object : JobGateway {
            override fun observeAllJobs() = flowOf(emptyList<Job>())
            override fun observeJob(id: Long) = flowOf(null)
            override suspend fun saveJob(draft: com.example.kontenin.model.JobDraft) =
                com.example.kontenin.contract.JobResult.Error("Not implemented")
            override suspend fun updateJob(id: Long, draft: com.example.kontenin.model.JobDraft) =
                com.example.kontenin.contract.JobResult.Error("Not implemented")
            override suspend fun deleteJob(id: Long) =
                com.example.kontenin.contract.DeleteResult.Error("Not implemented")
            override suspend fun updatePayment(id: Long, dibayar: Long) =
                com.example.kontenin.contract.PaymentUpdateResult.Error("Not implemented")
            override suspend fun checkConflict(tanggal: Long, jamMulaiMenit: Int, durasiMenit: Int, excludeId: Long?) =
                com.example.kontenin.contract.ConflictCheckResult.NoConflict
        }
        
        val handler = NotificationRouteHandler(mockGateway)
        val intent = Intent()
        
        val result = handler.extractJobId(intent)
        assertNull(result)
    }
}
