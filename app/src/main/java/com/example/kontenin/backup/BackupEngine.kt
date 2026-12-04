package com.example.kontenin.backup

import com.example.kontenin.contract.*
import com.example.kontenin.data.local.JobDao
import com.example.kontenin.util.AppClock
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import java.io.InputStream
import java.io.OutputStream

/** Stream ownership stays with the caller. Confirmation is the explicit commit(token) call. */
class BackupEngine(
    private val dao: JobDao,
    private val scheduler: ReminderScheduler,
    private val recovery: ReminderRecovery,
    private val clock: AppClock,
    private val store: ValidatedBackupStore = ValidatedBackupStore(),
    private val serializer: BackupSerializer = BackupSerializer()
) : com.example.kontenin.contract.BackupEngine {
    override suspend fun exportSnapshot(output: OutputStream): BackupWriteResult = withContext(Dispatchers.IO) {
        try {
            // One SELECT is a consistent SQLite snapshot. Copy before releasing the mutation gate.
            val document = dao.mutationGate.withLock {
                BackupDocument("kontenin", 1, clock.nowEpochMillis(), dao.snapshot().map { it.toBackupJob() })
            }
            serializer.write(document, output)
            output.flush()
            BackupWriteResult.Written(document.jobs.size)
        } catch (e: CancellationException) { throw e
        } catch (e: BackupValidationException) { BackupWriteResult.Failed(e.reason)
        } catch (_: Exception) { BackupWriteResult.Failed(BackupFailure.IO) }
    }

    override suspend fun validateSnapshot(input: InputStream, maxBytes: Long): ImportValidationResult =
        try {
            val document = serializer.read(input, maxBytes)
            ImportValidationResult.Valid(store.retain(document), document.jobs.size,
                "${document.jobs.size} job dari file cadangan")
        } catch (e: CancellationException) { throw e
        } catch (e: BackupValidationException) { ImportValidationResult.Invalid(e.message, e.reason)
        } catch (_: Exception) { ImportValidationResult.Invalid("Gagal membaca cadangan", BackupFailure.IO) }

    override fun discard(token: ImportSnapshotToken) = store.discard(token)

    override suspend fun commit(token: ImportSnapshotToken): ImportResult = dao.mutationGate.withLock {
        val document = store.consume(token) ?: return@withLock ImportResult.Error(
            "Validasi dan konfirmasi cadangan harus diulang", BackupFailure.INVALID_TOKEN)
        // Once alarm changes start, finish commit/rollback and compensation even if the host disappears.
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                val old = dao.snapshot()
                for (job in old) {
                    check(!scheduler.cancel(job.id).needsRecovery) { "Alarm cancellation failed" }
                }
                dao.replaceAll(document.jobs.map { it.toEntity() })
            } catch (_: Exception) {
                return@withContext ImportResult.Error("Gagal mengimpor data", BackupFailure.COMMIT,
                    remindersNeedRecovery = recoverSafely())
            }
            ImportResult.Success(document.jobs.size, remindersNeedRecovery = recoverSafely())
        }
    }

    /** Retry reads current Room state; it never consumes a token or repeats replacement. */
    override suspend fun retryReminderRecovery(): ReminderSyncResult = dao.mutationGate.withLock {
        withContext(NonCancellable + Dispatchers.IO) {
            try { recovery.recover(RecoveryReason.RETRY) }
            catch (_: Exception) { ReminderSyncResult(0, 0, true) }
        }
    }

    private suspend fun recoverSafely(): Boolean = try {
        recovery.recover(RecoveryReason.IMPORT).needsRecovery
    } catch (_: Exception) { true }
}
