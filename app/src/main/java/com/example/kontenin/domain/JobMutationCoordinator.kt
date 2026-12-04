package com.example.kontenin.domain

import com.example.kontenin.contract.*
import com.example.kontenin.model.JobDraft
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Data success and reminder failure are separate; retry recovery, never the mutation. */
data class MutationOutcome<T>(val result: T, val reminderSync: ReminderSyncResult? = null) {
    val needsRecovery: Boolean get() = reminderSync?.needsRecovery == true
}

class JobMutationCoordinator(
    private val jobGateway: JobGateway,
    private val reminderScheduler: ReminderScheduler
) {
    private val mutex = Mutex()

    // Preserve the original data-only API. Production integration uses the outcome variants.
    suspend fun saveJob(draft: JobDraft): JobResult = saveJobWithReminderResult(draft).result
    suspend fun updateJob(id: Long, draft: JobDraft): JobResult = updateJobWithReminderResult(id, draft).result
    suspend fun deleteJob(id: Long): DeleteResult = deleteJobWithReminderResult(id).result
    suspend fun updatePayment(id: Long, dibayar: Long): PaymentUpdateResult =
        updatePaymentWithReminderResult(id, dibayar).result

    suspend fun saveJobWithReminderResult(draft: JobDraft): MutationOutcome<JobResult> = mutate {
        val result = jobGateway.saveJob(draft)
        MutationOutcome(result, if (result is JobResult.Success) sync { reminderScheduler.schedule(result.job) } else null)
    }

    suspend fun updateJobWithReminderResult(id: Long, draft: JobDraft): MutationOutcome<JobResult> = mutate {
        val result = jobGateway.updateJob(id, draft)
        MutationOutcome(result, if (result is JobResult.Success) sync { reminderScheduler.schedule(result.job) } else null)
    }

    suspend fun deleteJobWithReminderResult(id: Long): MutationOutcome<DeleteResult> = mutate {
        val result = jobGateway.deleteJob(id)
        MutationOutcome(result, if (result is DeleteResult.Success) sync { reminderScheduler.cancel(id) } else null)
    }

    suspend fun updatePaymentWithReminderResult(id: Long, dibayar: Long): MutationOutcome<PaymentUpdateResult> = mutate {
        val result = jobGateway.updatePayment(id, dibayar)
        MutationOutcome(result, if (result is PaymentUpdateResult.Success) sync { reminderScheduler.schedule(result.job) } else null)
    }

    private suspend fun <T> mutate(block: suspend () -> T): T = mutex.withLock {
        // Once mutation starts, finish its post-commit synchronization despite host cancellation.
        withContext(NonCancellable) { block() }
    }

    private suspend fun sync(block: suspend () -> ReminderSyncResult): ReminderSyncResult =
        try { block() } catch (_: Exception) { ReminderSyncResult(0, 0, true) }
}
