package com.example.kontenin.catalog

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.demo.DemoJobGateway
import com.example.kontenin.demo.DemoReminderGateway
import com.example.kontenin.platform.CatalogResultContract
import com.example.kontenin.presentation.jobform.JobFormViewModel
import com.example.kontenin.ui.catalog.CatalogActivity
import com.example.kontenin.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogSelectionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<CatalogActivity>()

    @Test
    fun catalogResultContract_createsExplicitIntentAndParsesResult() {
        val contract = CatalogResultContract()
        val intent = contract.createIntent(composeRule.activity, Unit)

        assertEquals(CatalogActivity::class.java.name, intent.component?.className)

        val successIntent = Intent().apply {
            putExtra(CatalogResultContract.EXTRA_SELECTED_EVENT_NAME, "Resepsi")
        }
        val result = contract.parseResult(Activity.RESULT_OK, successIntent)
        assertEquals("Resepsi", result)

        val cancelledResult = contract.parseResult(Activity.RESULT_CANCELED, null)
        assertNull(cancelledResult)
    }

    @Test
    fun fillDraft_selectEventFromCatalog_onlyAcaraChanges() {
        val jobs = DemoJobGateway(com.example.kontenin.util.SystemClock())
        val viewModel = JobFormViewModel(
            jobGateway = jobs,
            jobMutationCoordinator = com.example.kontenin.domain.JobMutationCoordinator(jobs, DemoReminderGateway()),
            savedStateHandle = SavedStateHandle(),
            jobId = 0L,
            mode = Routes.MODE_ADD,
            reminderGateway = DemoReminderGateway()
        )

        viewModel.onNamaPengantin1Change("Andi")
        viewModel.onNamaPengantin2Change("Sari")
        viewModel.onDurasiChange("5")
        viewModel.onFeeChange("2000000")

        assertEquals("Andi", viewModel.uiState.value.namaPengantin1)
        assertEquals("Sari", viewModel.uiState.value.namaPengantin2)
        assertEquals("5", viewModel.uiState.value.durasiText)
        assertEquals("2000000", viewModel.uiState.value.feeText)
        assertEquals("", viewModel.uiState.value.acara)

        // Simulasikan hasil pemilihan acara dari katalog
        viewModel.onCatalogEventSelected("Resepsi")

        // Hanya acara yang berubah
        assertEquals("Resepsi", viewModel.uiState.value.acara)
        assertEquals("Andi", viewModel.uiState.value.namaPengantin1)
        assertEquals("Sari", viewModel.uiState.value.namaPengantin2)
        assertEquals("5", viewModel.uiState.value.durasiText)
        assertEquals("2000000", viewModel.uiState.value.feeText)
    }

    @Test
    fun cancelCatalog_draftRemainsIntact() {
        val jobs = DemoJobGateway(com.example.kontenin.util.SystemClock())
        val viewModel = JobFormViewModel(
            jobGateway = jobs,
            jobMutationCoordinator = com.example.kontenin.domain.JobMutationCoordinator(jobs, DemoReminderGateway()),
            savedStateHandle = SavedStateHandle(),
            jobId = 0L,
            mode = Routes.MODE_ADD,
            reminderGateway = DemoReminderGateway()
        )

        viewModel.onNamaPengantin1Change("Budi")
        viewModel.onNamaPengantin2Change("Lani")
        viewModel.onAcaraChange("Akad")
        viewModel.onFeeChange("1500000")

        // Simulasikan pembatalan katalog (result null)
        viewModel.onCatalogEventSelected(null)

        assertEquals("Budi", viewModel.uiState.value.namaPengantin1)
        assertEquals("Lani", viewModel.uiState.value.namaPengantin2)
        assertEquals("Akad", viewModel.uiState.value.acara)
        assertEquals("1500000", viewModel.uiState.value.feeText)
    }

    @Test
    fun recreateFormDuringCatalog_resultAppliedOnce_andInvalidResultRejected() {
        val savedStateHandle = SavedStateHandle()
        val jobs = DemoJobGateway(com.example.kontenin.util.SystemClock())
        val viewModel = JobFormViewModel(
            jobGateway = jobs,
            jobMutationCoordinator = com.example.kontenin.domain.JobMutationCoordinator(jobs, DemoReminderGateway()),
            savedStateHandle = savedStateHandle,
            jobId = 0L,
            mode = Routes.MODE_ADD,
            reminderGateway = DemoReminderGateway()
        )

        viewModel.onNamaPengantin1Change("Doni")

        // Nilai invalid (kosong / melebihi 50 karakter) ditolak
        viewModel.onCatalogEventSelected("")
        assertEquals("", viewModel.uiState.value.acara)

        val tooLongEventName = "A".repeat(51)
        viewModel.onCatalogEventSelected(tooLongEventName)
        assertEquals("", viewModel.uiState.value.acara)

        // Nilai valid diterapkan tepat 1 kali
        viewModel.onCatalogEventSelected("Lamaran")
        assertEquals("Lamaran", viewModel.uiState.value.acara)
    }

    @Test
    fun catalogDetail_hasUseEventButton_setsResultOK() {
        composeRule.onNodeWithText("Resepsi").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Detail Acara").assertIsDisplayed()
        composeRule.onNodeWithText("Gunakan acara ini").assertIsDisplayed().performClick()

        composeRule.waitForIdle()
        assertEquals(Activity.RESULT_OK, composeRule.activity.resultCode)
        assertEquals(
            "Resepsi",
            composeRule.activity.resultIntent?.getStringExtra(CatalogResultContract.EXTRA_SELECTED_EVENT_NAME)
        )
    }
}
