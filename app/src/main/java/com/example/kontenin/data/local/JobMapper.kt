package com.example.kontenin.data.local

import com.example.kontenin.model.Job

fun JobEntity.toModel() = Job(
    id, namaPengantin1, namaPengantin2, tanggal, jamMulaiMenit, durasiMenit,
    acara, alamat, shareloc, sumberJob, fee, dibayar, catatan, createdAt, updatedAt
)

fun Job.toEntity() = JobEntity(
    id, namaPengantin1, namaPengantin2, tanggal, jamMulaiMenit, durasiMenit,
    acara, alamat, shareloc, sumberJob, fee, dibayar, catatan, createdAt, updatedAt
)
