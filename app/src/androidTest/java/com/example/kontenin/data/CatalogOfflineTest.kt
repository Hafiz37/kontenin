package com.example.kontenin.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.appContainer
import com.example.kontenin.contract.CatalogState
import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.JobResult
import com.example.kontenin.contract.PaymentUpdateResult
import com.example.kontenin.data.local.KonteninDatabase
import com.example.kontenin.data.remote.HttpCatalogGateway
import com.example.kontenin.demo.DemoAppFactory
import com.example.kontenin.model.JobDraft
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogOfflineTest {
    @Test fun catalogFailureDoesNotBlockRoomCrudInApplicationGraph() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(context.appContainer.catalogGateway is HttpCatalogGateway)
        val db = Room.inMemoryDatabaseBuilder(context, KonteninDatabase::class.java).build()
        val client = HttpCatalogGateway.newClient().newBuilder()
            .callTimeout(1, TimeUnit.SECONDS).build()
        try {
            // No server is listening on this local port. No Node process is required.
            val catalog = HttpCatalogGateway.create("http://127.0.0.1:1/", client)
            val container = DemoAppFactory.create(database = db, catalogGateway = catalog)
            assertSame(catalog, container.catalogGateway)
            assertTrue(container.catalogGateway.loadEvents().toList().last() is CatalogState.Error)
            val draft = JobDraft(namaPengantin1 = "Ayu", namaPengantin2 = "Bima",
                tanggal = 20791L, jamMulaiMenit = 600, durasiMenit = 120,
                acara = "Acara manual", sumberJob = "Pribadi", fee = 1000L, dibayar = 0L)
            val jobs = container.jobGateway
            val saved = jobs.saveJob(draft) as JobResult.Success
            assertEquals("Acara manual", jobs.observeJob(saved.job.id).first()!!.acara)
            assertTrue(jobs.updateJob(saved.job.id, draft.copy(acara = "Nama bebas")) is JobResult.Success)
            assertTrue(jobs.updatePayment(saved.job.id, 1000L) is PaymentUpdateResult.Success)
            assertEquals(1000L, jobs.observeJob(saved.job.id).first()!!.dibayar)
            assertEquals("Nama bebas", jobs.observeJob(saved.job.id).first()!!.acara)
            assertTrue(jobs.deleteJob(saved.job.id) is DeleteResult.Success)
            assertNull(jobs.observeJob(saved.job.id).first())
        } finally {
            db.close()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdownNow()
        }
    }
}
