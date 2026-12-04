package com.example.kontenin.data

import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.contract.CatalogState
import com.example.kontenin.data.remote.HttpCatalogGateway
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Runs the production Express application and Kotlin transport, with no Fragment or fixture HTTP server. */
class CatalogServerIntegrationTest {
    @Test fun productionServerListDetailAndNotFound() = runBlocking {
        val serverDir = listOf(File("../server"), File("server")).first { File(it, "src/server.js").isFile }
        val log = File.createTempFile("kontenin-catalog-", ".log")
        val process = ProcessBuilder("node", "-e", """
            const { startServer } = require('./src/server');
            const server = startServer({ port: 0 });
            server.on('listening', () => console.log('TEST_PORT=' + server.address().port));
        """.trimIndent()).directory(serverDir).redirectErrorStream(true).redirectOutput(log).start()
        val client = HttpCatalogGateway.newClient()
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            var port: String? = null
            while (port == null && process.isAlive && System.nanoTime() < deadline) {
                port = Regex("TEST_PORT=(\\d+)").find(log.readText())?.groupValues?.get(1)
                if (port == null) Thread.sleep(25)
            }
            assertNotNull("Express startup failed: ${log.readText()}", port)
            val gateway = HttpCatalogGateway.create("http://127.0.0.1:$port/", client)
            val states = gateway.loadEvents().toList()
            assertEquals(CatalogState.Loading, states.first())
            val events = (states.last() as CatalogState.Success).data
            assertTrue(events.isNotEmpty())
            for (event in events) {
                assertEquals(CatalogState.Success(event), gateway.loadEvent(event.id).toList().last())
            }
            assertEquals(CatalogState.Error(CatalogFailure.Http(404)),
                gateway.loadEvent("be10-missing").toList().last())
        } finally {
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdownNow()
            process.destroy()
            if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroyForcibly().waitFor()
            log.delete()
        }
    }
}
