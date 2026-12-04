package com.example.kontenin.contract

/** SAF content URI, never a filesystem path. Parsed by ContentResolver only in the host. */
@JvmInline
value class DocumentUri(val value: String) {
    init { require(java.net.URI(value).let { it.scheme == "content" && !it.authority.isNullOrBlank() }) }
}

/** Opaque, process-local, single-use handle; not a URI and not persisted across process death. */
@JvmInline
value class ImportSnapshotToken(val value: String)

sealed interface ExportResult {
    data class Success(val uri: DocumentUri, val jobCount: Int) : ExportResult
    data class Error(val message: String, val reason: BackupFailure = BackupFailure.IO) : ExportResult
    data object Cancelled : ExportResult
}

sealed interface ImportValidationResult {
    data class Valid(val token: ImportSnapshotToken, val jobCount: Int, val preview: String) : ImportValidationResult
    data class Invalid(val message: String, val reason: BackupFailure = BackupFailure.INVALID_FORMAT) : ImportValidationResult
}

sealed interface ImportResult {
    // A warning is post-commit: never present it as rollback or retry the data replacement.
    data class Success(val importedCount: Int, val remindersNeedRecovery: Boolean = false) : ImportResult
    data class Error(val message: String, val reason: BackupFailure = BackupFailure.IO,
        val remindersNeedRecovery: Boolean = false) : ImportResult
}

/** URI adapter: opens/closes streams, delegates to BackupEngine; does not launch pickers. */
interface BackupGateway {
    suspend fun exportToJson(destination: DocumentUri): ExportResult
    suspend fun validateImport(source: DocumentUri): ImportValidationResult
    suspend fun confirmImport(token: ImportSnapshotToken): ImportResult
    fun discardImport(token: ImportSnapshotToken)
}
