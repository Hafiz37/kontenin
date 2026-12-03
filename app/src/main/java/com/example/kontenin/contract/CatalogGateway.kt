package com.example.kontenin.contract

import kotlinx.coroutines.flow.Flow

data class CatalogEvent(val id: String, val name: String, val description: String)

sealed interface CatalogState<out T> {
    data object Loading : CatalogState<Nothing>
    data class Success<T>(val data: T) : CatalogState<T>
    data object Empty : CatalogState<Nothing>
    data class Error(val failure: CatalogFailure) : CatalogState<Nothing>
}

sealed interface CatalogFailure {
    data object Timeout : CatalogFailure
    data object Network : CatalogFailure
    data class Http(val statusCode: Int) : CatalogFailure
    data object InvalidResponse : CatalogFailure
}

/**
 * Cold, one-shot flows: Loading followed by one result. No cache or automatic retry.
 * Empty means a valid empty list, never a 404 or malformed body.
 * Collect in the caller's lifecycle scope; cancel the old collection before replacing it.
 * Cancellation propagates to HTTP and does not emit Error or retain callbacks.
 */
interface CatalogGateway {
    fun loadEvents(): Flow<CatalogState<List<CatalogEvent>>>
    fun loadEvent(id: String): Flow<CatalogState<CatalogEvent>>
}
