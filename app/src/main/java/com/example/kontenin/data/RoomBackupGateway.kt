package com.example.kontenin.data

import com.example.kontenin.contract.BackupGateway
import com.example.kontenin.contract.BackupFailure
import com.example.kontenin.contract.DocumentUri
import com.example.kontenin.contract.ExportResult
import com.example.kontenin.contract.ImportResult
import com.example.kontenin.contract.ImportSnapshotToken
import com.example.kontenin.contract.ImportValidationResult
import com.example.kontenin.data.local.JobDao
import com.example.kontenin.data.local.JobEntity
import com.example.kontenin.data.local.toEntity
import com.example.kontenin.demo.DemoBackupFixtures
import kotlinx.coroutines.flow.first

class RoomBackupGateway(
    private val dao: JobDao
) : BackupGateway {

    private data class Snapshot(val jobs: List<JobEntity>, val fail: Boolean)
    private val snapshots = mutableMapOf<ImportSnapshotToken, Snapshot>()

    override suspend fun exportToJson(destination: DocumentUri): ExportResult {
        val jobs = dao.snapshot()
        return ExportResult.Success(destination, jobs.size)
    }

    override suspend fun validateImport(source: DocumentUri): ImportValidationResult {
        val fixtureId = source.value.removePrefix("content://demo.kontenin/")
        val fixture = DemoBackupFixtures.getFixture(fixtureId)
            ?: return ImportValidationResult.Invalid("File cadangan tidak valid")
        if (!fixture.isValid) return ImportValidationResult.Invalid(fixture.errorMessage ?: "File cadangan tidak valid")
        val token = ImportSnapshotToken(java.util.UUID.randomUUID().toString())
        snapshots[token] = Snapshot(fixture.jobs.map { it.toEntity() }, fixture.willFailProcess)
        return ImportValidationResult.Valid(token, fixture.jobs.size, "${fixture.jobs.size} job dari file cadangan")
    }

    override suspend fun confirmImport(token: ImportSnapshotToken): ImportResult {
        val snapshot = snapshots.remove(token) ?: return ImportResult.Error("File cadangan tidak valid", BackupFailure.INVALID_TOKEN)
        if (snapshot.fail) return ImportResult.Error("Gagal mengimpor data", BackupFailure.COMMIT)
        dao.replaceAll(snapshot.jobs)
        return ImportResult.Success(snapshot.jobs.size)
    }

    override fun discardImport(token: ImportSnapshotToken) { snapshots.remove(token) }
}