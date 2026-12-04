package com.example.kontenin.data

import com.example.kontenin.contract.*
import com.example.kontenin.data.local.JobDao

/** Transitional UI adapter. SAF is BE-18; it must never claim a file was written. */
class RoomBackupGateway(@Suppress("UNUSED_PARAMETER") dao: JobDao) : BackupGateway {
    override suspend fun exportToJson(destination: DocumentUri): ExportResult =
        ExportResult.Error("Ekspor file melalui pemilih dokumen belum tersedia")
    override suspend fun validateImport(source: DocumentUri): ImportValidationResult =
        ImportValidationResult.Invalid("Impor file melalui pemilih dokumen belum tersedia")
    override suspend fun confirmImport(token: ImportSnapshotToken): ImportResult =
        ImportResult.Error("Validasi dan konfirmasi cadangan harus diulang", BackupFailure.INVALID_TOKEN)
    override fun discardImport(token: ImportSnapshotToken) = Unit
}
