package com.example.kontenin.backup

import com.example.kontenin.data.local.JobEntity

internal fun JobEntity.toBackupJob() = BackupJob(id, namaPengantin1, namaPengantin2, tanggal, jamMulaiMenit, durasiMenit, acara, alamat, shareloc, sumberJob, fee, dibayar, catatan, createdAt, updatedAt)
internal fun BackupJob.toEntity() = JobEntity(id, namaPengantin1, namaPengantin2, tanggal, jamMulaiMenit, durasiMenit, acara, alamat, shareloc, sumberJob, fee, dibayar, catatan, createdAt, updatedAt)
