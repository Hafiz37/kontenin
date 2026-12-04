package com.example.kontenin.contract

import java.io.InputStream
import java.io.OutputStream

sealed interface BackupWriteResult {
    data class Written(val jobCount: Int) : BackupWriteResult
    data class Failed(val reason: BackupFailure) : BackupWriteResult
}
enum class BackupFailure { IO, TOO_LARGE, INVALID_FORMAT, UNSUPPORTED_SCHEMA, INVALID_JOB, INVALID_TOKEN, COMMIT }

/**
 * A owns this engine. No Android/SAF dependency. Caller owns and closes streams.
 * I/O runs off main. Validation reads at most maxBytes + 1, checks ALL fields and unique IDs,
 * and retains an immutable snapshot behind a token. No writes/alarms during validation.
 * Commit never reopens the URI. Token is consumed once, including failed commits.
 * Serialize commit and CRUD under a shared mutation gate; replace jobs in one transaction.
 * On rollback recover old DB alarms; on successful commit report recovery failure as Success warning.
 */
interface BackupEngine {
    suspend fun exportSnapshot(output: OutputStream): BackupWriteResult
    suspend fun validateSnapshot(input: InputStream, maxBytes: Long = DEFAULT_MAX_BYTES): ImportValidationResult
    suspend fun commit(token: ImportSnapshotToken): ImportResult
    /** Reconcile current DB reminders only; never repeats an import. */
    suspend fun retryReminderRecovery(): ReminderSyncResult
    fun discard(token: ImportSnapshotToken)

    companion object { const val DEFAULT_MAX_BYTES: Long = 10L * 1024 * 1024 }
}

/** B owns the lifecycle-bound picker host. Null means user cancelled; no data operation follows. */
interface BackupDocumentHost {
    fun createDocument(suggestedName: String, onResult: (DocumentUri?) -> Unit)
    fun openDocument(onResult: (DocumentUri?) -> Unit)
}
