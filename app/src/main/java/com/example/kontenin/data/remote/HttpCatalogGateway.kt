package com.example.kontenin.data.remote

import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.contract.CatalogGateway
import com.example.kontenin.contract.CatalogState
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class HttpCatalogGateway(private val api: CatalogApi) : CatalogGateway {
    override fun loadEvents(): Flow<CatalogState<List<CatalogEvent>>> = request {
        val events = api.events().bodyOrThrow().data.map { it.toEvent() }
        if (events.map { it.id }.toSet().size != events.size) {
            throw SerializationException("Duplicate catalog IDs")
        }
        if (events.isEmpty()) CatalogState.Empty else CatalogState.Success(events)
    }

    override fun loadEvent(id: String): Flow<CatalogState<CatalogEvent>> = request {
        val event = api.event(id).bodyOrThrow().data.toEvent()
        if (event.id != id) throw SerializationException("Unexpected catalog ID")
        CatalogState.Success(event)
    }

    private fun <T> request(fetch: suspend () -> CatalogState<T>): Flow<CatalogState<T>> = flow {
        emit(CatalogState.Loading)
        // Only catch transport/conversion failures, never exceptions from the collector.
        val result = try {
            fetch()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (http: CatalogHttpException) {
            CatalogState.Error(CatalogFailure.Http(http.statusCode))
        } catch (_: SerializationException) {
            CatalogState.Error(CatalogFailure.InvalidResponse)
        } catch (_: InterruptedIOException) {
            CatalogState.Error(CatalogFailure.Timeout)
        } catch (_: IOException) {
            CatalogState.Error(CatalogFailure.Network)
        }
        currentCoroutineContext().ensureActive()
        emit(result)
    }.flowOn(Dispatchers.IO)

    private fun <T> Response<T>.bodyOrThrow(): T {
        if (!isSuccessful) {
            errorBody()?.close()
            throw CatalogHttpException(code())
        }
        return body() ?: throw SerializationException("Missing catalog body")
    }

    private class CatalogHttpException(val statusCode: Int) : IOException()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Whole call is bounded, including DNS/connect/read. No background retry loop. */
        fun newClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        fun create(baseUrl: String, client: OkHttpClient = newClient()): HttpCatalogGateway {
            val api = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(CatalogApi::class.java)
            return HttpCatalogGateway(api)
        }
    }
}
