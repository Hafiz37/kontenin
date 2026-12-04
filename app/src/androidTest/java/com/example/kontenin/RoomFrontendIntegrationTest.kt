package com.example.kontenin

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.kontenin.contract.JobResult
import com.example.kontenin.data.RoomJobGateway
import com.example.kontenin.data.local.KonteninDatabase
import com.example.kontenin.demo.DemoAppFactory
import com.example.kontenin.model.JobDraft
import com.example.kontenin.ui.KonteninApp
import com.example.kontenin.ui.theme.KonteninTheme
import com.example.kontenin.util.FixedClock
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Production Room gateway + real Compose screens; isolated DB, no user data touched. */
class RoomFrontendIntegrationTest {
    @get:Rule val compose = createComposeRule()
    private var db: KonteninDatabase? = null
    @After fun close() { db?.close() }

    @Test fun roomJobAppearsInFrontendAndUiPaymentPersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, KonteninDatabase::class.java).build()
        db = database
        val container = DemoAppFactory.create(
            clock = FixedClock(Instant.parse("2026-12-05T01:00:00Z")), database = database)
        assertTrue(container.jobGateway is RoomJobGateway)
        val saved = runBlocking {
            container.jobGateway.saveJob(JobDraft(namaPengantin1 = "USB Integration",
                namaPengantin2 = "Room", tanggal = 20793L, jamMulaiMenit = 600,
                durasiMenit = 120, acara = "Akad", sumberJob = "Pribadi",
                fee = 100000L, dibayar = 0L)) as JobResult.Success
        }
        compose.setContent { KonteninTheme { KonteninApp(container) } }
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("USB Integration", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("USB Integration", substring = true).performClick()
        compose.onNodeWithText("Ubah Pembayaran").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("100000")
        compose.onNode(hasText("Simpan") and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(10000) {
            runBlocking { container.jobGateway.observeJob(saved.job.id).first()?.dibayar == 100000L }
        }
        assertEquals(100000L, runBlocking { database.jobDao().snapshot().single().dibayar })
    }
}
