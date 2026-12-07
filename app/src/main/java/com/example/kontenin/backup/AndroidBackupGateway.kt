package com.example.kontenin.backup

import android.content.Context
import com.example.kontenin.contract.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

class AndroidBackupGateway(
    private val context: Context,
    private val backupEngine: com.example.kontenin.contract.BackupEngine
) : BackupGateway {

    override suspend fun exportToJson(destination: DocumentUri): ExportResult = withContext(Dispatchers.IO) {
        try {
            val uri = android.net.Uri.parse(destination.value)
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext ExportResult.Error("Tidak dapat membuka tujuan ekspor", BackupFailure.IO)

            val result = try {
                outputStream.use { stream ->
                    backupEngine.exportSnapshot(stream)
                }
            } catch (e: Exception) {
                try { outputStream.close() } catch (_: Exception) {}
                
                try {
                    context.contentResolver.delete(uri, null, null)
                } catch (_: Exception) {}
                
                throw e
            }

            when (result) {
                is BackupWriteResult.Written -> ExportResult.Success(destination, result.jobCount)
                is BackupWriteResult.Failed -> ExportResult.Error(
                    "Gagal menulis file cadangan",
                    result.reason
                )
            }
        } catch (e: FileNotFoundException) {
            ExportResult.Error("Tujuan ekspor tidak valid", BackupFailure.IO)
        } catch (e: SecurityException) {
            ExportResult.Error("Akses ditolak ke tujuan ekspor", BackupFailure.IO)
        } catch (e: Exception) {
            ExportResult.Error("Gagal mengekspor data: ${e.message ?: "Unknown error"}", BackupFailure.IO)
        }
    }

    override suspend fun validateImport(source: DocumentUri): ImportValidationResult = withContext(Dispatchers.IO) {
        try {
            val uri = android.net.Uri.parse(source.value)
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext ImportValidationResult.Invalid(
                    "Tidak dapat membuka file cadangan",
                    BackupFailure.IO
                )

            inputStream.use { stream ->
                backupEngine.validateSnapshot(stream, maxBytes = 10_000_000L)
            }
        } catch (e: FileNotFoundException) {
            ImportValidationResult.Invalid("File cadangan tidak ditemukan", BackupFailure.IO)
        } catch (e: SecurityException) {
            ImportValidationResult.Invalid("Akses ditolak ke file cadangan", BackupFailure.IO)
        } catch (e: Exception) {
            ImportValidationResult.Invalid(
                e.message ?: "Gagal memvalidasi file cadangan",
                BackupFailure.IO
            )
        }
    }

    override suspend fun confirmImport(token: ImportSnapshotToken): ImportResult =
        backupEngine.commit(token)

    override fun discardImport(token: ImportSnapshotToken) {
        backupEngine.discard(token)
    }
}
