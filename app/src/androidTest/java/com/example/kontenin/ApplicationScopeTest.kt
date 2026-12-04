package com.example.kontenin

import android.view.ContextThemeWrapper
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApplicationScopeTest {
    @Test fun recreationUsesApplicationGraph() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var original: AppContainer
            scenario.onActivity { activity ->
                original = activity.appContainer
                assertTrue(original.jobGateway is com.example.kontenin.data.RoomJobGateway)
                assertTrue(original.catalogGateway is com.example.kontenin.data.remote.HttpCatalogGateway)
                assertSame(original, (activity.application as KonteninApplication).container)
                assertSame(original, ContextThemeWrapper(activity, 0).appContainer)
            }
            scenario.recreate()
            scenario.onActivity { activity ->
                assertSame(original, activity.appContainer)
                assertSame(original.jobGateway, activity.appContainer.jobGateway)
                assertSame(original.catalogGateway, activity.appContainer.catalogGateway)
            }
        }
    }
}
