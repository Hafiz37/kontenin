package com.example.kontenin.data.remote

import com.example.kontenin.BuildConfig
import com.example.kontenin.contract.ConflictCheckResult
import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.JobGateway
import com.example.kontenin.contract.JobResult
import com.example.kontenin.contract.PaymentUpdateResult
import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * JobGateway yang langsung berkomunikasi dengan REST API server (Express + SQLite).
 */
class RemoteJobGateway(
    private val api: JobApi,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : JobGateway {

    private val jobsFlow = MutableStateFlow<List<Job>>(emptyList())

    init {
        scope.launch { refresh() }
    }

    suspend fun refreshStrict() {
        val response = api.getAllJobs()
        check(response.isSuccessful) { "Gagal memuat job (${response.code()})" }
        jobsFlow.value = checkNotNull(response.body()).data.map { it.toModel() }
    }

    suspend fun refresh() {
        try { refreshStrict() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { }
    }

    suspend fun replaceJobs(jobs: List<com.example.kontenin.backup.BackupJob>) {
        val response = api.replaceJobs(jobs)
        check(response.isSuccessful) { "Gagal memulihkan job (${response.code()})" }
        jobsFlow.value = checkNotNull(response.body()).data.map { it.toModel() }
    }

    override fun observeAllJobs(): Flow<List<Job>> = jobsFlow

    override fun observeJob(id: Long): Flow<Job?> =
        jobsFlow.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun saveJob(draft: JobDraft): JobResult = runCatching {
        val response = api.createJob(JobUpsertRequest.fromDraft(draft))
        val body = response.body()?.data
        if (response.isSuccessful && body != null) {
            val job = body.toModel()
            refresh()
            JobResult.Success(job)
        } else {
            JobResult.Error("Gagal menyimpan job ke server (${response.code()})")
        }
    }.getOrElse { e ->
        JobResult.Error(e.message ?: "Gagal terhubung ke server")
    }

    override suspend fun updateJob(id: Long, draft: JobDraft): JobResult = runCatching {
        val response = api.updateJob(id, JobUpsertRequest.fromDraft(draft))
        val body = response.body()?.data
        if (response.isSuccessful && body != null) {
            val job = body.toModel()
            refresh()
            JobResult.Success(job)
        } else {
            JobResult.Error("Gagal memperbarui job di server (${response.code()})")
        }
    }.getOrElse { e ->
        JobResult.Error(e.message ?: "Gagal terhubung ke server")
    }

    override suspend fun deleteJob(id: Long): DeleteResult = runCatching {
        val response = api.deleteJob(id)
        if (response.isSuccessful) {
            refresh()
            DeleteResult.Success
        } else {
            DeleteResult.Error("Gagal menghapus job di server (${response.code()})")
        }
    }.getOrElse { e ->
        DeleteResult.Error(e.message ?: "Gagal terhubung ke server")
    }

    override suspend fun updatePayment(id: Long, dibayar: Long): PaymentUpdateResult = runCatching {
        val response = api.updatePayment(id, PaymentUpdateRequest(dibayar))
        val body = response.body()?.data
        if (response.isSuccessful && body != null) {
            val job = body.toModel()
            refresh()
            PaymentUpdateResult.Success(job)
        } else {
            PaymentUpdateResult.Error("Gagal memperbarui pembayaran di server (${response.code()})")
        }
    }.getOrElse { e ->
        PaymentUpdateResult.Error(e.message ?: "Gagal terhubung ke server")
    }

    override suspend fun checkConflict(
        tanggal: Long,
        jamMulaiMenit: Int,
        durasiMenit: Int,
        excludeId: Long?
    ): ConflictCheckResult {
        val start = jamMulaiMenit
        val end = jamMulaiMenit + durasiMenit
        val conflicts = jobsFlow.value.filter { job ->
            job.id != excludeId &&
                job.tanggal == tanggal &&
                start < (job.jamMulaiMenit + job.durasiMenit) &&
                job.jamMulaiMenit < end
        }
        return if (conflicts.isEmpty()) {
            ConflictCheckResult.NoConflict
        } else {
            ConflictCheckResult.HasConflict(conflicts)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun create(
            baseUrl: String,
            client: OkHttpClient = HttpCatalogGateway.newClient(),
            apiToken: String = BuildConfig.API_TOKEN
        ): RemoteJobGateway {
            val authedClient = if (apiToken.isNotBlank()) {
                client.newBuilder()
                    .addInterceptor { chain ->
                        val request = chain.request().newBuilder()
                            .header("Authorization", "Bearer $apiToken")
                            .build()
                        chain.proceed(request)
                    }
                    .build()
            } else {
                client
            }
            val api = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(authedClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(JobApi::class.java)
            return RemoteJobGateway(api)
        }
    }
}
