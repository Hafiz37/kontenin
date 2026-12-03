package com.example.kontenin.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.data.local.JobEntity
import com.example.kontenin.data.local.KonteninDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JobDaoTest {
    private val name = "job-dao-test"
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: KonteninDatabase

    @Before fun open() { db = database() }

    @After fun close() { if (::db.isInitialized && db.isOpen) db.close(); context.deleteDatabase(name) }

    private fun database() = Room.databaseBuilder(context, KonteninDatabase::class.java, name)
        .allowMainThreadQueries().build()

    @Test fun fieldsSurviveCloseAndReopen() = runBlocking {
        val original = sample()
        val id = db.jobDao().insert(original)
        db.close()
        db = database()
        assertEquals(original.copy(id = id), db.jobDao().getById(id))
    }

    @Test fun observersPaymentDeleteAndDateCandidatesWork() = runBlocking {
        val dao = db.jobDao()
        val firstId = dao.insert(sample().copy(tanggal = 100L))
        dao.insert(sample().copy(tanggal = 200L))
        assertEquals(listOf(firstId), dao.findCandidatesInDateRange(100L, 200L).map { it.id })
        dao.updatePayment(firstId, 4_000L, 88L)
        assertEquals(4_000L, dao.observeById(firstId).first()!!.dibayar)
        dao.updateFields(firstId, "A edit", "B edit", 100L, 610, 90, "Akad", "Alamat", "", "Referensi", 9_000L, 4_000L, "updated", 99L)
        assertEquals("A edit", dao.observeById(firstId).first()!!.namaPengantin1)
        dao.delete(firstId)
        assertNull(dao.observeById(firstId).first())
        assertEquals(1, dao.observeAll().first().size)
    }

    @Test fun replaceAllFailureRollsBackOriginalRows() = runBlocking {
        val dao = db.jobDao()
        val original = sample()
        val id = dao.insert(original)
        val invalidBatch = listOf(sample().copy(id = 42L), sample().copy(id = 42L))
        assertThrows(Exception::class.java) { runBlocking { dao.replaceAll(invalidBatch) } }
        assertEquals(listOf(original.copy(id = id)), dao.snapshot())
    }

    private fun sample() = JobEntity(
        namaPengantin1 = "Ayu", namaPengantin2 = "Bima", tanggal = 1_800_000_000L,
        jamMulaiMenit = 600, durasiMenit = 120, acara = "Akad", alamat = "Bandung",
        shareloc = "https://maps.example", sumberJob = "Instagram", fee = 5_000_000L,
        dibayar = 1_000_000L, catatan = "Catatan", createdAt = 1_700_000_000L,
        updatedAt = 1_700_000_001L
    )
}
