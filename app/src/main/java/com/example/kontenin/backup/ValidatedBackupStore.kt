package com.example.kontenin.backup

import com.example.kontenin.contract.ImportSnapshotToken
import java.util.UUID

/** Process-local snapshots. Only validated documents enter; caller-owned lists are copied. */
class ValidatedBackupStore {
    private val snapshots = mutableMapOf<ImportSnapshotToken, BackupDocument>()

    @Synchronized fun retain(document: BackupDocument): ImportSnapshotToken {
        BackupValidator.validate(document)
        val token = ImportSnapshotToken(UUID.randomUUID().toString())
        snapshots[token] = document.copy(jobs = document.jobs.toList())
        return token
    }

    @Synchronized internal fun consume(token: ImportSnapshotToken): BackupDocument? = snapshots.remove(token)
    @Synchronized fun discard(token: ImportSnapshotToken) { snapshots.remove(token) }
}
