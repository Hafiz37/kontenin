package com.example.kontenin.data

import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.contract.CatalogState
import com.example.kontenin.data.remote.HttpCatalogGateway
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CatalogGatewayTest {
    private lateinit var server: MockWebServer
    private val client = HttpCatalogGateway.newClient()
    private val eventJson = """{"id":"akad","name":"Akad","description":"Pelaksanaan akad nikah."}"""
    private val event = CatalogEvent("akad", "Akad", "Pelaksanaan akad nikah.")
    private val listJson get() = """{"data":[$eventJson]}"""
    private fun gateway() = HttpCatalogGateway.create(server.url("/").toString(), client)
    private fun json(body: String, status: Int = 200) = MockResponse()
        .setResponseCode(status).setHeader("Content-Type", "application/json; charset=utf-8")
        .setBody(body)

    @Before fun startServer() { server = MockWebServer(); server.start() }
    @After fun stopServer() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdownNow()
        server.shutdown()
    }

    @Test fun `200 list maps loading then success with real HTTP path`() = runBlocking {
        server.enqueue(json(listJson))
        assertEquals(listOf(CatalogState.Loading, CatalogState.Success(listOf(event))),
            gateway().loadEvents().toList())
        val request = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("GET", request.method)
        assertEquals("/api/v1/event-types", request.path)
        assertEquals(0L, request.bodySize)
    }

    @Test fun `200 detail maps exact server values`() = runBlocking {
        server.enqueue(json("""{"data":$eventJson}"""))
        assertEquals(listOf(CatalogState.Loading, CatalogState.Success(event)),
            gateway().loadEvent("akad").toList())
        assertEquals("/api/v1/event-types/akad", server.takeRequest().path)
    }

    @Test fun `empty list is Empty`() = runBlocking {
        server.enqueue(json("""{"data":[]}"""))
        assertEquals(listOf(CatalogState.Loading, CatalogState.Empty), gateway().loadEvents().toList())
    }

    @Test fun `404 detail stays HTTP error instead of empty or fixture`() = runBlocking {
        server.enqueue(json("""{"error":{"code":"NOT_FOUND","message":"Acara tidak ditemukan"}}""", 404))
        assertEquals(listOf(CatalogState.Loading, CatalogState.Error(CatalogFailure.Http(404))),
            gateway().loadEvent("missing").toList())
    }

    @Test fun `500 and other non-2xx retain status even with non-JSON body and never retry`() = runBlocking {
        for (status in listOf(500, 503, 401, 302)) {
            server.enqueue(json("<html>failure</html>", status).setHeader("Location", server.url("/other")))
            assertEquals(listOf(CatalogState.Loading, CatalogState.Error(CatalogFailure.Http(status))),
                gateway().loadEvents().toList())
        }
        assertEquals(4, server.requestCount)
    }

    @Test fun `malformed or missing data never becomes an empty success`() = runBlocking {
        for (body in listOf("{broken", "", "{}", "null", """{"data":null}""",
            """{"data":{}}""", """{"data":[{"id":"akad","name":"Akad"}]}""")) {
            server.enqueue(json(body))
            assertEquals(body, listOf(CatalogState.Loading, CatalogState.Error(CatalogFailure.InvalidResponse)),
                gateway().loadEvents().toList())
        }
    }

    @Test fun `204 without body is invalid response`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        assertEquals(CatalogState.Error(CatalogFailure.InvalidResponse), gateway().loadEvents().toList().last())
    }

    @Test fun `invalid fields and duplicate IDs are rejected atomically`() = runBlocking {
        for (item in listOf(eventJson.replace("Akad", " "), eventJson.replace("akad", ""),
            eventJson.replace("Akad", "x".repeat(51)),
            eventJson.replace("Pelaksanaan akad nikah.", "x".repeat(501)),
            "$eventJson,$eventJson")) {
            server.enqueue(json("""{"data":[$item]}"""))
            assertEquals(CatalogState.Error(CatalogFailure.InvalidResponse), gateway().loadEvents().toList().last())
        }
    }

    @Test fun `unknown JSON fields are tolerated but wrong detail identity is rejected`() = runBlocking {
        server.enqueue(json("""{"data":[$eventJson],"version":1}"""))
        assertEquals(CatalogState.Success(listOf(event)), gateway().loadEvents().toList().last())
        server.enqueue(json("""{"data":$eventJson}"""))
        assertEquals(CatalogState.Error(CatalogFailure.InvalidResponse), gateway().loadEvent("resepsi").toList().last())
    }

    @Test fun `bounded read timeout maps to Timeout`() = runBlocking {
        val shortClient = client.newBuilder().readTimeout(100, TimeUnit.MILLISECONDS).build()
        server.enqueue(json(listJson).setBodyDelay(400, TimeUnit.MILLISECONDS))
        val gateway = HttpCatalogGateway.create(server.url("/").toString(), shortClient)
        assertEquals(listOf(CatalogState.Loading, CatalogState.Error(CatalogFailure.Timeout)),
            withTimeout(3_000) { gateway.loadEvents().toList() })
        assertEquals(1, server.requestCount)
    }

    @Test fun `whole call deadline maps to Timeout even with a longer read timeout`() = runBlocking {
        val shortClient = client.newBuilder().callTimeout(100, TimeUnit.MILLISECONDS).build()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val gateway = HttpCatalogGateway.create(server.url("/").toString(), shortClient)
        assertEquals(CatalogState.Error(CatalogFailure.Timeout),
            withTimeout(3_000) { gateway.loadEvents().toList().last() })
    }

    @Test fun `disconnected network maps to Network with no retry`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(listOf(CatalogState.Loading, CatalogState.Error(CatalogFailure.Network)),
            withTimeout(3_000) { gateway().loadEvents().toList() })
        assertEquals(1, server.requestCount)
    }

    @Test fun `connection refused maps to Network`() = runBlocking {
        val gateway = gateway()
        server.shutdown()
        assertEquals(CatalogState.Error(CatalogFailure.Network),
            withTimeout(3_000) { gateway.loadEvents().toList().last() })
    }

    @Test fun `cancelled request cancels HTTP and cannot overwrite a newer result`() = runBlocking {
        val cancelled = CompletableDeferred<Unit>()
        val observedClient = client.newBuilder().eventListener(object : EventListener() {
            override fun canceled(call: Call) { cancelled.complete(Unit) }
        }).build()
        val gateway = HttpCatalogGateway.create(server.url("/").toString(), observedClient)
        server.enqueue(json(listJson).setBodyDelay(400, TimeUnit.MILLISECONDS))
        val oldStates = mutableListOf<CatalogState<List<CatalogEvent>>>()
        val old = launch { gateway.loadEvents().collect { oldStates.add(it) } }
        assertNotNull(withContext(Dispatchers.IO) { server.takeRequest(2, TimeUnit.SECONDS) })
        old.cancelAndJoin()
        withTimeout(2_000) { cancelled.await() }
        server.enqueue(json("""{"data":[]}"""))
        assertEquals(listOf(CatalogState.Loading, CatalogState.Empty), gateway.loadEvents().toList())
        delay(500) // The older server response arrives after the replacement request.
        assertEquals(listOf(CatalogState.Loading), oldStates)
        assertTrue(old.isCancelled)
    }

    @Test fun `gateway is cold and explicit retry starts a new request`() = runBlocking {
        val flow = gateway().loadEvents()
        assertEquals(0, server.requestCount)
        server.enqueue(json("failure", 500))
        server.enqueue(json(listJson))
        assertEquals(CatalogState.Error(CatalogFailure.Http(500)), flow.toList().last())
        assertEquals(CatalogState.Success(listOf(event)), flow.toList().last())
        assertEquals(2, server.requestCount)
    }

    @Test fun `collector exceptions propagate instead of being mapped to UI errors`() = runBlocking {
        server.enqueue(json(listJson))
        val failure = java.io.IOException("collector failure")
        try {
            gateway().loadEvents().collect { if (it is CatalogState.Success) throw failure }
            fail("Collector exception must propagate")
        } catch (actual: java.io.IOException) {
            // Coroutine stacktrace recovery may copy the exception across dispatchers.
            assertEquals(failure.message, actual.message)
        }
    }
}
