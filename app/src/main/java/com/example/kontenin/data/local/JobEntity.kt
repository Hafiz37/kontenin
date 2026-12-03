package com.example.kontenin.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Persistent representation of the user-owned Job model. Money is stored as integer rupiah. */
@Entity(tableName = "jobs", indices = [Index(value = ["tanggal"], name = "index_jobs_tanggal")])
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
