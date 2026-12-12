package com.example.kontenin.data.remote

import android.content.Context
import com.example.kontenin.backup.AndroidBackupGateway
import com.example.kontenin.backup.BackupDocument
import com.example.kontenin.backup.BackupJob
import com.example.kontenin.backup.BackupSerializer
import com.example.kontenin.backup.BackupValidationException
import com.example.kontenin.backup.ValidatedBackupStore
import com.example.kontenin.contract.BackupEngine
import com.example.kontenin.contract.BackupFailure
import com.example.kontenin.contract.BackupGateway
import com.example.kontenin.contract.BackupWriteResult
import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.DocumentUri
import com.example.kontenin.contract.ExportResult
import com.example.kontenin.contract.ImportResult
import com.example.kontenin.contract.ImportSnapshotToken
import com.example.kontenin.contract.ImportValidationResult
import com.example.kontenin.contract.JobResult
import com.example.kontenin.contract.RecoveryReason
import com.example.kontenin.contract.ReminderRecovery
import com.example.kontenin.contract.ReminderScheduler
import com.example.kontenin.contract.ReminderSyncResult
import com.example.kontenin.domain.JobMutationCoordinator
import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft
import com.example.kontenin.util.AppClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

/**
 * Backup/restore gateway that operates against the remote server jobs via [RemoteJobGateway].
 */
class RemoteBackupGateway(
    context: Context,
    private val jobs: RemoteJobGateway,
    private val scheduler: ReminderScheduler,
    private val coordinator: JobMutationCoordinator,
    private val clock: AppClock,
    private val store: ValidatedBackupStore = ValidatedBackupStore(),
    private val serializer: BackupSerializer = BackupSerializer()
) : BackupGateway {

    private val mutationGate = Mutex()

    private val lockedRecovery = object : ReminderRecovery {
        override suspend fun recover(reason: RecoveryReason) = coordinator.recoverWhileLocked(reason)
    }

    private val engine: BackupEngine = object : BackupEngine {
        override suspend fun exportSnapshot(output: OutputStream): BackupWriteResult = withContext(Dispatchers.IO) {
            try {
                val snapshotJobs = mutationGate.withLock {
                    jobs.refreshStrict()
                    jobs.observeAllJobs().first()
                }
                val document = BackupDocument(
                    app = "kontenin",
                    schemaVersion = 1,
                    exportedAt = clock.nowEpochMillis(),
                    jobs = snapshotJobs.map { it.toBackupJob() }
                )
                serializer.write(document, output)
                output.flush()
                BackupWriteResult.Written(document.jobs.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupValidationException) {
                BackupWriteResult.Failed(e.reason)
            } catch (_: Exception) {
                BackupWriteResult.Failed(BackupFailure.IO)
            }
        }

        override suspend fun validateSnapshot(input: InputStream, maxBytes: Long): ImportValidationResult =
            try {
                val document = serializer.read(input, maxBytes)
                ImportValidationResult.Valid(
                    store.retain(document),
                    document.jobs.size,
                    "${document.jobs.size} job dari file cadangan"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupValidationException) {
                ImportValidationResult.Invalid(e.message, e.reason)
            } catch (_: Exception) {
                ImportValidationResult.Invalid("Gagal membaca cadangan", BackupFailure.IO)
            }

        override fun discard(token: ImportSnapshotToken) = store.discard(token)

        override suspend fun commit(token: ImportSnapshotToken): ImportResult =
            coordinator.withReminderLock {
                mutationGate.withLock {
                    val document = store.consume(token) ?: return@withLock ImportResult.Error(
                        "Validasi dan konfirmasi cadangan harus diulang",
                        BackupFailure.INVALID_TOKEN
                    )
                    withContext(NonCancellable + Dispatchers.IO) {
                        try {
                            jobs.refreshStrict()
                            val existing = jobs.observeAllJobs().first()
                            for (job in existing) {
                                check(!scheduler.cancel(job.id).needsRecovery) { "Alarm cancellation failed" }
                            }
                            jobs.replaceJobs(document.jobs)
                        } catch (_: Exception) {
                            return@withContext ImportResult.Error(
                                "Gagal mengimpor data",
                                BackupFailure.COMMIT,
                                remindersNeedRecovery = recoverSafely()
                            )
                        }
                        ImportResult.Success(document.jobs.size, remindersNeedRecovery = recoverSafely())
                    }
                }
            }

        override suspend fun retryReminderRecovery(): ReminderSyncResult =
            coordinator.withReminderLock {
                mutationGate.withLock {
                    withContext(NonCancellable + Dispatchers.IO) {
                        try {
                            lockedRecovery.recover(RecoveryReason.RETRY)
                        } catch (_: Exception) {
                            ReminderSyncResult(0, 0, true)
                        }
                    }
                }
            }
    }

    private val delegate = AndroidBackupGateway(context, engine)

    override suspend fun exportToJson(destination: DocumentUri): ExportResult =
        delegate.exportToJson(destination)

    override suspend fun validateImport(source: DocumentUri): ImportValidationResult =
        delegate.validateImport(source)

    override suspend fun confirmImport(token: ImportSnapshotToken): ImportResult =
        delegate.confirmImport(token)

    override fun discardImport(token: ImportSnapshotToken) =
        delegate.discardImport(token)

    private suspend fun recoverSafely(): Boolean = try {
        lockedRecovery.recover(RecoveryReason.IMPORT).needsRecovery
    } catch (_: Exception) {
        true
    }

    private fun Job.toBackupJob() = BackupJob(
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

    private fun BackupJob.toDraft() = JobDraft(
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
        catatan = catatan
    )
}

