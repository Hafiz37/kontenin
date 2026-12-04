package com.example.kontenin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kontenin.appContainer
import com.example.kontenin.contract.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt in with -e liveCatalog true; requires the real Express server and USB reverse/LAN. */
class CatalogDeviceIntegrationTest {
    @Test fun applicationClientReadsLiveServerListDetailsAnd404() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveCatalog") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gateway = context.appContainer.catalogGateway
        val states = gateway.loadEvents().toList()
        assertEquals(CatalogState.Loading, states.first())
        assertTrue("Expected live catalog, got ${states.last()}", states.last() is CatalogState.Success)
        val events = (states.last() as CatalogState.Success<List<CatalogEvent>>).data
        assertTrue(events.isNotEmpty())
        for (event in events) {
            assertEquals(CatalogState.Success(event), gateway.loadEvent(event.id).toList().last())
        }
        assertEquals(CatalogState.Error(CatalogFailure.Http(404)),
            gateway.loadEvent("missing-usb-test-event").toList().last())
    }
}
