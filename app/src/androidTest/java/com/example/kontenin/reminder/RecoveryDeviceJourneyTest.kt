package com.example.kontenin.reminder

import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kontenin.KonteninApplication
import com.example.kontenin.contract.*
import com.example.kontenin.model.JobDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Opt-in fixture for external reboot/update/force-stop checks; never clears user data. */
class RecoveryDeviceJourneyTest {
    @Test fun deviceJourney() = runBlocking {
        val phase = InstrumentationRegistry.getArguments().getString("be17Phase") ?: return@runBlocking
        val app = ApplicationProvider.getApplicationContext<KonteninApplication>()
        val graph = app.container
        val preferences = app.getSharedPreferences("be17_verification", 0)
        when (phase) {
            "seed" -> {
                check(preferences.getLong("jobId", 0) == 0L) { "Clean up the previous fixture first" }
                val date = LocalDate.now(ZoneId.of("Asia/Jakarta")).plusDays(20).toEpochDay()
                val result = graph.jobMutationCoordinator.saveJobWithReminderResult(
                    JobDraft("BE17 Verification", "Temporary", date, 600, 120, "Akad", "", "", "BE17 test", 1000, 0, "Temporary verification fixture"))
                val id = (result.result as JobResult.Success).job.id
                preferences.edit().putLong("jobId", id).commit()
                assertFalse(result.needsRecovery)
                assertEquals(4, result.reminderSync!!.scheduled)
                println("BE17_FIXTURE_ID=$id")
            }
            "edit" -> {
                val id = preferences.getLong("jobId", 0)
                val job = checkNotNull(graph.jobGateway.observeJob(id).first())
                val outcome = graph.jobMutationCoordinator.updateJobWithReminderResult(id,
                    JobDraft(job.namaPengantin1, job.namaPengantin2, job.tanggal + 1, job.jamMulaiMenit,
                        job.durasiMenit, job.acara, job.alamat, job.shareloc, job.sumberJob, job.fee, job.dibayar, job.catatan))
                assertFalse(outcome.needsRecovery)
                assertEquals(4, outcome.reminderSync!!.scheduled)
                println("BE17_FIXTURE_ID=$id")
            }
            "verify" -> {
                val id = preferences.getLong("jobId", 0)
                assertTrue(id > 0)
                assertNotNull(graph.jobGateway.observeJob(id).first())
                assertFalse(graph.reminderRecovery.recover(RecoveryReason.RETRY).needsRecovery)
                println("BE17_FIXTURE_ID=$id")
            }
            "delivery" -> {
                val event = java.time.ZonedDateTime.now(ZoneId.of("Asia/Jakarta"))
                    .plusHours(3).plusMinutes(1).withSecond(0).withNano(0)
                val outcome = graph.jobMutationCoordinator.saveJobWithReminderResult(JobDraft(
                    "BE17 Delivery", "Temporary", event.toLocalDate().toEpochDay(), event.hour * 60 + event.minute,
                    120, "Akad", "", "", "BE17 test", 1000, 0, "Temporary delivery fixture"))
                val job = (outcome.result as JobResult.Success).job
                val key = ReminderKey(job.id, ReminderKind.THREE_HOURS)
                val manager = app.getSystemService(android.app.NotificationManager::class.java)
                try {
                    assertFalse(outcome.needsRecovery)
                    kotlinx.coroutines.withTimeout(120_000) {
                        while (manager.activeNotifications.none { it.tag == ReminderIdentity.toNotificationTag(key) }) {
                            kotlinx.coroutines.delay(500)
                        }
                    }
                    println("BE17_REAL_ALARM_DELIVERED=${job.id}")
                    graph.jobMutationCoordinator.deleteJob(job.id)
                    kotlinx.coroutines.withTimeout(5_000) {
                        while (manager.activeNotifications.any { it.tag == ReminderIdentity.toNotificationTag(key) }) kotlinx.coroutines.delay(50)
                    }
                } finally {
                    if (graph.jobGateway.observeJob(job.id).first() != null) graph.jobMutationCoordinator.deleteJob(job.id)
                }
            }
            "cleanup" -> {
                val id = preferences.getLong("jobId", 0)
                if (id > 0) assertEquals(DeleteResult.Success, graph.jobMutationCoordinator.deleteJob(id))
                preferences.edit().clear().commit()
            }
            else -> error("Unknown phase: $phase")
        }
    }
}
