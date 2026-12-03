package com.example.kontenin.demo

import com.example.kontenin.contract.*
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.format.DateTimeFormatter

/**
 * DemoBackupGateway (FE-17).
 *
 * Mengimplementasikan alur cadangan data simulasi:
 * - Ekspor simulasi dengan nama saran `kontenin-backup-YYYYMMDD.json` (FR-7.1, EC-18).
 * - Validasi file cadangan sebelum konfirmasi (FR-7.2, FR-7.3, EC-16).
 * - Impor dengan penggantian atomik koleksi demo pada DemoJobGateway (FR-7.2).
 * - Rollback dan pembatalan tanpa meninggalkan data parsial (EC-17, EC-18).
 * - Tanpa file nyata, Storage Access Framework (SAF), serializer, atau transaksi Room.
 */
class DemoBackupGateway(
    private val jobGateway: DemoJobGateway,
    var scenario: DemoScenario = DemoScenario.SUCCESS,
    val clock: AppClock = SystemClock()
) : BackupGateway {

    var simulateExportError: Boolean = false
    var simulateExportCancel: Boolean = false
    var simulatedDelayMs: Long = 0L

    fun getSuggestedFileName(): String {
        val dateStr = DateTimeFormatter.ofPattern("yyyyMMdd").format(clock.nowLocalDate())
        return "kontenin-backup-$dateStr.json"
    }

    private data class Snapshot(val jobs: List<com.example.kontenin.model.Job>, val fail: Boolean)
    private val snapshots = mutableMapOf<ImportSnapshotToken, Snapshot>()

    override suspend fun exportToJson(destination: DocumentUri): ExportResult {
        if (simulatedDelayMs > 0) delay(simulatedDelayMs)
        if (simulateExportCancel) return ExportResult.Cancelled
        if (simulateExportError || scenario == DemoScenario.SAVE_ERROR) return ExportResult.Error("Gagal mengekspor data")
        return ExportResult.Success(destination, jobGateway.observeAllJobs().first().size)
    }

    override suspend fun validateImport(source: DocumentUri): ImportValidationResult {
        if (simulatedDelayMs > 0) delay(simulatedDelayMs)
        if (scenario == DemoScenario.SAVE_ERROR) return ImportValidationResult.Invalid("File cadangan tidak valid")
        val fixtureId = source.value.removePrefix("content://demo.kontenin/")
        val fixture = DemoBackupFixtures.getFixture(fixtureId)
            ?: return ImportValidationResult.Invalid("File cadangan tidak valid")
        if (!fixture.isValid) return ImportValidationResult.Invalid(fixture.errorMessage ?: "File cadangan tidak valid")
        val token = ImportSnapshotToken(java.util.UUID.randomUUID().toString())
        snapshots[token] = Snapshot(fixture.jobs.toList(), fixture.willFailProcess)
        return ImportValidationResult.Valid(token, fixture.jobs.size, "${fixture.jobs.size} job dari file cadangan")
    }

    override suspend fun confirmImport(token: ImportSnapshotToken): ImportResult {
        val snapshot = snapshots.remove(token) ?: return ImportResult.Error("File cadangan tidak valid", BackupFailure.INVALID_TOKEN)
        if (simulatedDelayMs > 0) delay(simulatedDelayMs)
        if (scenario == DemoScenario.SAVE_ERROR || snapshot.fail) return ImportResult.Error("Gagal mengimpor data", BackupFailure.COMMIT)
        jobGateway.replaceAllJobs(snapshot.jobs)
        return ImportResult.Success(snapshot.jobs.size)
    }

    override fun discardImport(token: ImportSnapshotToken) { snapshots.remove(token) }
}
