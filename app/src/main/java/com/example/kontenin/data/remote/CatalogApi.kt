package com.example.kontenin.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

interface CatalogApi {
    @GET("api/v1/event-types")
    suspend fun events(): Response<CatalogListDto>

    @GET("api/v1/event-types/{id}")
    suspend fun event(@Path("id") id: String): Response<CatalogDetailDto>
}
