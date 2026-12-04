package com.example.kontenin.backup

import kotlinx.serialization.Serializable

/** Wire DTOs only: no Room entities, derived fields, or missing-field defaults. */
@Serializable
data class BackupDocument(
    val app: String,
    val schemaVersion: Int,
    val exportedAt: Long,
    val jobs: List<BackupJob>
)

@Serializable
data class BackupJob(
    val id: Long,
    val namaPengantin1: String,
    val namaPengantin2: String,
    val tanggal: Long,
    val jamMulaiMenit: Int,
    val durasiMenit: Int,
    val acara: String,
    val alamat: String,
    val shareloc: String,
    val sumberJob: String,
    val fee: Long,
    val dibayar: Long,
    val catatan: String,
    val createdAt: Long,
    val updatedAt: Long
)
