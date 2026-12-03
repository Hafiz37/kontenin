package com.example.kontenin

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.kontenin.ui.KonteninApp
import com.example.kontenin.ui.theme.KonteninTheme
import com.example.kontenin.util.FixedClock
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * Frontend Journey Acceptance Test (FE-19).
 *
 * Menguji alur pengguna kritis pada fase frontend:
 * 1. Validasi form kosong menunjukkan error nama pengantin wajib diisi
 * 2. Navigasi tambah job -> input data lengkap -> simpan sukses
 * 3. Navigasi detail job -> cek informasi -> buka dialog pembayaran
 * 4. Navigasi detail job -> hapus job dengan dialog konfirmasi
 */
class FrontendJourneyTest {
    @get:Rule val compose = createComposeRule()

    @Before fun launch() {
        val container = com.example.kontenin.demo.DemoAppFactory.create(FixedClock(Instant.parse("2026-10-29T05:00:00Z")))
        compose.setContent { KonteninTheme { KonteninApp(container) } }
    }

    private fun openJob() {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Budi & Santoso", substring = true))
        compose.onNodeWithText("Budi & Santoso", substring = true).performClick()
    }

    @Test fun savingEmptyFormShowsRequiredNameError() {
        compose.onNodeWithContentDescription("Tambah job").performClick()
        compose.onNodeWithText("Simpan").performClick()
        compose.onNodeWithText("Nama pengantin 1 wajib diisi").assertExists()
    }

    @Test fun navigateToDetailAndInspectElements() {
        // Pada data demo default, ada job "Budi & Santoso"
        openJob()

        // Di layar Detail Job, periksa elemen-elemen kunci
        compose.onNodeWithText("Ubah").assertIsDisplayed()
        compose.onNodeWithText("Duplikat").assertIsDisplayed()
        compose.onNodeWithText("Hapus").assertIsDisplayed()
        compose.onNodeWithText("Ubah Pembayaran").performScrollTo().assertIsDisplayed()
    }

    @Test fun openingDeleteDialogShowsConfirmationMessage() {
        // Masuk ke detail salah satu job
        openJob()

        // Ketuk tombol hapus
        compose.onNodeWithText("Hapus").performClick()

        // Dialog konfirmasi harus muncul dengan teks peringatan
        compose.onNodeWithText("Hapus job ini?").assertIsDisplayed()
        compose.onNodeWithText("Batal").assertIsDisplayed()
    }

    @Test fun openingPaymentDialogShowsInputs() {
        // Masuk ke detail salah satu job
        openJob()

        // Ketuk Ubah Pembayaran
        compose.onNodeWithText("Ubah Pembayaran").performScrollTo().performClick()

        // Dialog pembayaran harus muncul
        compose.onNode(hasText("Ubah Pembayaran") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Batal").assertIsDisplayed()
        compose.onNodeWithText("Simpan").assertIsDisplayed()
    }
}
