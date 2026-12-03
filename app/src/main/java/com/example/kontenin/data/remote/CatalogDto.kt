package com.example.kontenin.data.remote

import com.example.kontenin.contract.CatalogEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

@Serializable
data class CatalogDto(val id: String, val name: String, val description: String) {
    fun toEvent(): CatalogEvent {
        if (id.isBlank() || name.trim().length !in 1..50 || description.length > 500) {
            throw SerializationException("Invalid catalog fields")
        }
        return CatalogEvent(id, name.trim(), description)
    }
}

@Serializable
data class CatalogListDto(val data: List<CatalogDto>)

@Serializable
data class CatalogDetailDto(val data: CatalogDto)
