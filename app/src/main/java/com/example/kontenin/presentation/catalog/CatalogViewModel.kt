package com.example.kontenin.presentation.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.contract.CatalogGateway
import com.example.kontenin.contract.CatalogState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel untuk Katalog Acara (BE-14).
 *
 * Mengelola state terpisah untuk daftar (list) dan detail.
 * Menggunakan CatalogGateway HTTP untuk mengambil data dari server.
 * Mendukung loading, kosong, error, dan retry.
 *
 * Acuan: BE-14 detail dan kontrak CatalogGateway.
 */
class CatalogViewModel(
    private val catalogGateway: CatalogGateway,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main
) : ViewModel() {

    private val _listState = MutableStateFlow<CatalogListState>(CatalogListState.Loading)
    val listState: StateFlow<CatalogListState> = _listState.asStateFlow()

    private val _detailState = MutableStateFlow<CatalogDetailState?>(null)
    val detailState: StateFlow<CatalogDetailState?> = _detailState.asStateFlow()

    private var currentDetailId: String? = null

    init {
        loadList()
    }

    fun loadList() {
        _listState.value = CatalogListState.Loading
        viewModelScope.launch(dispatcher) {
            catalogGateway.loadEvents().collect { state ->
                _listState.value = state.toListState { loadList() }
            }
        }
    }

    fun loadDetail(eventId: String) {
        currentDetailId = eventId
        _detailState.value = CatalogDetailState.Loading
        viewModelScope.launch(dispatcher) {
            catalogGateway.loadEvent(eventId).collect { state ->
                if (currentDetailId == eventId) {
                    _detailState.value = state.toDetailState { loadDetail(eventId) }
                }
            }
        }
    }

    fun clearDetail() {
        currentDetailId = null
        _detailState.value = null
    }

    fun retryDetail() {
        currentDetailId?.let { loadDetail(it) }
    }
}