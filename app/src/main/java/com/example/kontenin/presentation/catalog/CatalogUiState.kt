package com.example.kontenin.presentation.catalog

import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.contract.CatalogState

/**
 * UI State untuk halaman Katalog Acara (BE-14).
 *
 * Menyimpan state terpisah untuk daftar (list) dan detail.
 * Mendukung loading, kosong, error, dan retry.
 *
 * Acuan: BE-14 detail dan kontrak CatalogGateway.
 */
sealed interface CatalogListState {
    data object Loading : CatalogListState
    data class Success(val events: List<CatalogEvent>) : CatalogListState
    data object Empty : CatalogListState
    data class Error(val failure: CatalogFailure, val retryAction: () -> Unit) : CatalogListState
}

sealed interface CatalogDetailState {
    data object Loading : CatalogDetailState
    data class Success(val event: CatalogEvent) : CatalogDetailState
    data class Error(val failure: CatalogFailure, val retryAction: () -> Unit) : CatalogDetailState
}

/**
 * Extension functions untuk konversi dari CatalogGateway state ke UI state.
 */
internal fun CatalogState<List<CatalogEvent>>.toListState(retryAction: () -> Unit): CatalogListState = when (this) {
    is CatalogState.Loading -> CatalogListState.Loading
    is CatalogState.Success -> {
        val list = this.data
        if (list.isEmpty()) CatalogListState.Empty else CatalogListState.Success(list)
    }
    is CatalogState.Empty -> CatalogListState.Empty
    is CatalogState.Error -> CatalogListState.Error(this.failure, retryAction)
}

internal fun CatalogState<CatalogEvent>.toDetailState(retryAction: () -> Unit): CatalogDetailState = when (this) {
    is CatalogState.Loading -> CatalogDetailState.Loading
    is CatalogState.Success -> CatalogDetailState.Success(this.data)
    is CatalogState.Error -> CatalogDetailState.Error(this.failure, retryAction)
    is CatalogState.Empty -> CatalogDetailState.Error(CatalogFailure.InvalidResponse, retryAction)
}