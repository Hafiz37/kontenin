package com.example.kontenin.domain

import com.example.kontenin.contract.*
import com.example.kontenin.model.JobDraft
import kotlinx.coroutines.flow.asStateFlow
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
    private val reminderScheduler: ReminderScheduler,
    private val recovery: ReminderRecovery? = reminderScheduler as? ReminderRecovery
) : ReminderRecovery {
    private val mutex = Mutex()
    private val recoveryNeeded = kotlinx.coroutines.flow.MutableStateFlow(false)
    val needsRecovery = recoveryNeeded.asStateFlow()

    override suspend fun recover(reason: RecoveryReason): ReminderSyncResult = mutex.withLock {
        recoverWhileLocked(reason)
    }

    /** Used by backup only while its outer coordinator gate is held. */
    internal suspend fun recoverWhileLocked(reason: RecoveryReason): ReminderSyncResult {
        val result = sync { recovery?.recover(reason) ?: ReminderSyncResult(0, 0, true) }
        recoveryNeeded.value = result.needsRecovery
        return result
    }

    /** Delivery reads the current job and posts while mutations are excluded. */
    suspend fun <T> withReminderLock(block: suspend () -> T): T = mutex.withLock { block() }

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
        MutationOutcome(result, if (result is JobResult.Success) sync {
            val cancelled = reminderScheduler.cancel(id)
            val scheduled = reminderScheduler.schedule(result.job)
            scheduled.copy(needsRecovery = cancelled.needsRecovery || scheduled.needsRecovery)
        } else null)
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
        try {
            block().also { if (it.needsRecovery) recoveryNeeded.value = true }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            recoveryNeeded.value = true
            ReminderSyncResult(0, 0, true)
        }
}
