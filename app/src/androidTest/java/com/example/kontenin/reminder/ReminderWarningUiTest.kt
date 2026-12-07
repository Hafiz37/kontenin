package com.example.kontenin.reminder

import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kontenin.AppContainer
import com.example.kontenin.contract.*
import com.example.kontenin.demo.DemoAppFactory
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft
import com.example.kontenin.ui.navigation.KonteninNavHost
import com.example.kontenin.ui.theme.KonteninTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReminderWarningUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun failedReminderShowsRecoveryActionWithoutRepeatingInsert() = runBlocking {
        val base = DemoAppFactory.create()
        var retries = 0
        val scheduler = object : ReminderScheduler, ReminderRecovery {
            override suspend fun schedule(job: Job) = ReminderSyncResult(0, 0, true)
            override suspend fun cancel(jobId: Long) = ReminderSyncResult(4, 0, false)
            override suspend fun recover(reason: RecoveryReason): ReminderSyncResult {
                retries++
                return ReminderSyncResult(4, 0, false)
            }
        }
        val coordinator = JobMutationCoordinator(base.jobGateway, scheduler)
        val graph = AppContainer(base.jobGateway, base.reminderGateway, base.backupGateway,
            base.externalActionGateway, base.clock, null, base.catalogGateway,
            scheduler, coordinator, coordinator, base.reminderTimeCalculator)
        compose.setContent {
            KonteninTheme {
                val snackbar = remember { SnackbarHostState() }
                Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { _ ->
                    KonteninNavHost(rememberNavController(), snackbar, appContainer = graph)
                }
            }
        }
        val before = base.jobGateway.observeAllJobs().first().size
        val date = base.clock.nowLocalDate().plusDays(15).toEpochDay()
        val outcome = coordinator.saveJobWithReminderResult(JobDraft(
            "BE17", "Warning", date, 600, 120, "Akad", "", "", "Test", 1000, 0, ""))
        assertTrue(outcome.result is JobResult.Success)
        compose.onNodeWithText("Data tersimpan, tetapi pengingat belum tersinkron.").assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            instrumentation.targetContext.openFileOutput("be17_warning.png", 0).use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
        compose.onNodeWithText("Pulihkan").performClick()
        compose.waitUntil { !coordinator.needsRecovery.value }
        assertEquals(1, retries)
        assertEquals(before + 1, base.jobGateway.observeAllJobs().first().size)
    }
}
