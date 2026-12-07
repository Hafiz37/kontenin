package com.example.kontenin.catalog

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.ui.catalog.CatalogActivity
import com.example.kontenin.ui.catalog.CatalogDetailFragment
import com.example.kontenin.ui.catalog.CatalogDetailScreen
import com.example.kontenin.ui.catalog.CatalogListFragment
import com.example.kontenin.ui.catalog.CatalogListScreen
import com.example.kontenin.ui.theme.KonteninTheme
import com.example.kontenin.contract.CatalogEvent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

internal object FakeCatalogData {
    val events: List<CatalogEvent> = listOf(
        CatalogEvent(id = "akad", name = "Akad", description = "Pelaksanaan akad nikah."),
        CatalogEvent(id = "resepsi", name = "Resepsi", description = "Perayaan dan penerimaan tamu pernikahan."),
        CatalogEvent(id = "lamaran", name = "Lamaran", description = "Pertemuan keluarga untuk prosesi lamaran."),
    )

    fun findById(id: String?): CatalogEvent? = events.firstOrNull { it.id == id }
}

@RunWith(AndroidJUnit4::class)
class CatalogFragmentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<CatalogActivity>()

    @Test
    fun listToDetail_backReturnsToList_secondBackFinishesActivity() {
        composeRule.onNodeWithText("Katalog Acara").assertIsDisplayed()
        composeRule.onNodeWithText("Resepsi").assertIsDisplayed().performClick()

        composeRule.onNodeWithText("Detail Acara").assertIsDisplayed()
        composeRule.onNodeWithText("Resepsi").assertIsDisplayed()
        composeRule.onNodeWithText("ID Katalog: resepsi").assertIsDisplayed()

        composeRule.runOnUiThread {
            val fm = composeRule.activity.supportFragmentManager
            assertEquals(1, fm.backStackEntryCount)
            val detailFragment = fm.findFragmentByTag(CatalogActivity.TAG_CATALOG_DETAIL)
                as? CatalogDetailFragment
            assertNotNull(detailFragment)
            assertEquals(setOf(CatalogDetailFragment.ARG_CATALOG_ID), detailFragment!!.requireArguments().keySet())
            assertEquals("resepsi", detailFragment.requireArguments().getString(CatalogDetailFragment.ARG_CATALOG_ID))
        }

        Espresso.pressBack()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Katalog Acara").assertIsDisplayed()
        composeRule.runOnUiThread {
            assertEquals(0, composeRule.activity.supportFragmentManager.backStackEntryCount)
            assertFalse(composeRule.activity.isFinishing)
        }

        Espresso.pressBackUnconditionally()
        composeRule.waitForIdle()
        assertEquals(Lifecycle.State.DESTROYED, composeRule.activityRule.scenario.state)
    }

    @Test
    fun recreate_doesNotDuplicateFragmentsOrLoseCatalogId() {
        composeRule.runOnUiThread {
            val listCount = composeRule.activity.supportFragmentManager.fragments
                .count { it is CatalogListFragment }
            assertEquals(1, listCount)
        }

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            val listCount = composeRule.activity.supportFragmentManager.fragments
                .count { it is CatalogListFragment }
            assertEquals(1, listCount)
        }

        composeRule.onNodeWithText("Akad").performClick()
        composeRule.onNodeWithText("ID Katalog: akad").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Detail Acara").assertIsDisplayed()
        composeRule.onNodeWithText("Akad").assertIsDisplayed()
        composeRule.onNodeWithText("ID Katalog: akad").assertIsDisplayed()

        composeRule.runOnUiThread {
            val fm = composeRule.activity.supportFragmentManager
            assertEquals(1, fm.fragments.count { it is CatalogDetailFragment })
            val detail = fm.findFragmentByTag(CatalogActivity.TAG_CATALOG_DETAIL) as CatalogDetailFragment
            assertEquals("akad", detail.requireArguments().getString(CatalogDetailFragment.ARG_CATALOG_ID))
        }
    }

    @Test
    fun destroyedFragmentView_disposesComposeComposition() {
        val scenario = launchFragmentInContainer<CatalogListFragment>()
        var composeView: ComposeView? = null

        scenario.onFragment { fragment ->
            composeView = fragment.requireView() as ComposeView
            assertTrue(composeView!!.hasComposition)
        }

        // Move to CREATED so the Fragment stays alive while its view is destroyed.
        scenario.moveToState(Lifecycle.State.CREATED)
        assertFalse(composeView!!.hasComposition)
        scenario.close()
    }

    @Test
    fun largeFontScale_rendersThemeAndContentWithoutClipping() {
        ActivityScenario.launch(CatalogActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val composeView = ComposeView(activity).apply {
                    setContent {
                        val baseDensity = LocalDensity.current
                        CompositionLocalProvider(
                            LocalDensity provides Density(
                                density = baseDensity.density,
                                fontScale = 2.0f,
                            ),
                        ) {
                            KonteninTheme {
                                CatalogListScreen(
                                    listState = com.example.kontenin.presentation.catalog.CatalogListState.Success(FakeCatalogData.events),
                                    onRetry = {},
                                    onNavigateBack = {},
                                    onEventClick = {},
                                )
                            }
                        }
                    }
                }
                activity.setContentView(composeView)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Katalog Acara").assertIsDisplayed()
            composeRule.onNodeWithText("Lamaran").assertIsDisplayed()
        }
    }

    @Test
    fun detailTopBarBack_popsBackStackToList() {
        composeRule.onNodeWithText("Lamaran").performClick()
        composeRule.onNodeWithText("Detail Acara").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Kembali").performClick()
        composeRule.onNodeWithText("Katalog Acara").assertIsDisplayed()
    }

    @Test
    fun detailScreenWithLargeFontScale_rendersContent() {
        ActivityScenario.launch(CatalogActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val composeView = ComposeView(activity).apply {
                    setContent {
                        val baseDensity = LocalDensity.current
                        CompositionLocalProvider(
                            LocalDensity provides Density(
                                density = baseDensity.density,
                                fontScale = 2.0f,
                            ),
                        ) {
                            KonteninTheme {
                                CatalogDetailScreen(
                                    catalogId = "resepsi",
                                    detailState = com.example.kontenin.presentation.catalog.CatalogDetailState.Success(FakeCatalogData.findById("resepsi")!!),
                                    onRetry = {},
                                    onNavigateBack = {},
                                )
                            }
                        }
                    }
                }
                activity.setContentView(composeView)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Detail Acara").assertIsDisplayed()
            composeRule.onNodeWithText("Resepsi").assertIsDisplayed()
        }
    }
}
