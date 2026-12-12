package com.example.kontenin.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface JobApi {
    @PUT("api/v1/jobs")
    suspend fun replaceJobs(@Body jobs: List<com.example.kontenin.backup.BackupJob>): Response<JobListResponse>

    @GET("api/v1/jobs")
    suspend fun getAllJobs(): Response<JobListResponse>

    @GET("api/v1/jobs/{id}")
    suspend fun getJob(@Path("id") id: Long): Response<JobDetailResponse>

    @POST("api/v1/jobs")
    suspend fun createJob(@Body body: JobUpsertRequest): Response<JobDetailResponse>

    @PUT("api/v1/jobs/{id}")
    suspend fun updateJob(@Path("id") id: Long, @Body body: JobUpsertRequest): Response<JobDetailResponse>

    @PATCH("api/v1/jobs/{id}/payment")
    suspend fun updatePayment(@Path("id") id: Long, @Body body: PaymentUpdateRequest): Response<JobDetailResponse>

    @DELETE("api/v1/jobs/{id}")
    suspend fun deleteJob(@Path("id") id: Long): Response<DeleteJobResponse>
}

