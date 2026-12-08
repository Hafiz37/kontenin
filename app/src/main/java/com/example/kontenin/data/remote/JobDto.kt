package com.example.kontenin.data.remote

import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft
import kotlinx.serialization.Serializable

@Serializable
data class JobDto(
    val id: Long,
    val namaPengantin1: String,
    val namaPengantin2: String = "",
    val tanggal: Long,
    val jamMulaiMenit: Int,
    val durasiMenit: Int,
    val acara: String = "",
    val alamat: String = "",
    val shareloc: String = "",
    val sumberJob: String = "",
    val fee: Long = 0L,
    val dibayar: Long = 0L,
    val catatan: String = "",
    val createdAt: Long,
    val updatedAt: Long
) {
    fun toModel(): Job = Job(
        id = id,
        namaPengantin1 = namaPengantin1,
        namaPengantin2 = namaPengantin2,
        tanggal = tanggal,
        jamMulaiMenit = jamMulaiMenit,
        durasiMenit = durasiMenit,
        acara = acara,
        alamat = alamat,
        shareloc = shareloc,
        sumberJob = sumberJob,
        fee = fee,
        dibayar = dibayar,
        catatan = catatan,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

@Serializable
data class JobUpsertRequest(
    val namaPengantin1: String,
    val namaPengantin2: String = "",
    val tanggal: Long,
    val jamMulaiMenit: Int,
    val durasiMenit: Int,
    val acara: String = "",
    val alamat: String = "",
    val shareloc: String = "",
    val sumberJob: String = "",
    val fee: Long = 0L,
    val dibayar: Long = 0L,
    val catatan: String = ""
) {
    companion object {
        fun fromDraft(draft: JobDraft): JobUpsertRequest = JobUpsertRequest(
            namaPengantin1 = draft.namaPengantin1,
            namaPengantin2 = draft.namaPengantin2,
            tanggal = draft.tanggal ?: 0L,
            jamMulaiMenit = draft.jamMulaiMenit ?: 0,
            durasiMenit = draft.durasiMenit ?: 0,
            acara = draft.acara,
            alamat = draft.alamat,
            shareloc = draft.shareloc,
            sumberJob = draft.sumberJob,
            fee = draft.fee ?: 0L,
            dibayar = draft.dibayar ?: 0L,
            catatan = draft.catatan
        )
    }
}

@Serializable
data class PaymentUpdateRequest(val dibayar: Long)

@Serializable
data class JobListResponse(val data: List<JobDto>)

@Serializable
data class JobDetailResponse(val data: JobDto)

@Serializable
data class DeleteJobData(val deleted: Boolean)

@Serializable
data class DeleteJobResponse(val data: DeleteJobData)

