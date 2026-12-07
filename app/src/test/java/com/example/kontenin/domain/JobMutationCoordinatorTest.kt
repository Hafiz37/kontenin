package com.example.kontenin.domain

import com.example.kontenin.contract.*
import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import org.junit.Assert.*
import org.junit.Test

class JobMutationCoordinatorTest {
    private val job = Job(1, "A", "B", 21000, 600, 120, "Akad", "", "", "Vendor", 100, 0, "", 0, 0)
    private val draft = JobDraft("A", "B", 21000, 600, 120, "Akad", "", "", "Vendor", 100, 0, "")
    private var saves = 0
    private var deleted = false
    private var rejectDelete = false
    private val gateway = object : JobGateway {
        override fun observeAllJobs() = flowOf(listOf(job))
        override fun observeJob(id: Long) = flowOf(job)
        override suspend fun saveJob(draft: JobDraft): JobResult { saves++; return JobResult.Success(job) }
        override suspend fun updateJob(id: Long, draft: JobDraft): JobResult = JobResult.Success(job)
        override suspend fun deleteJob(id: Long): DeleteResult {
            if (rejectDelete) return DeleteResult.Error("injected")
            deleted = true
            return DeleteResult.Success
        }
        override suspend fun updatePayment(id: Long, dibayar: Long): PaymentUpdateResult = PaymentUpdateResult.Success(job)
        override suspend fun checkConflict(tanggal: Long, jamMulaiMenit: Int, durasiMenit: Int, excludeId: Long?) = ConflictCheckResult.NoConflict
    }

    @Test fun postCommitSchedulerFailureIsObservableAndNeverRepeatsInsert() = runBlocking {
        for (throws in listOf(false, true)) {
            saves = 0
            val scheduler = object : ReminderScheduler {
                override suspend fun schedule(job: Job): ReminderSyncResult {
                    if (throws) error("injected")
                    return ReminderSyncResult(0, 0, true)
                }
                override suspend fun cancel(jobId: Long) = ReminderSyncResult(0, 0, true)
            }
            val outcome = JobMutationCoordinator(gateway, scheduler).saveJobWithReminderResult(draft)
            assertEquals(JobResult.Success(job), outcome.result)
            assertTrue(outcome.needsRecovery)
            assertEquals(1, saves)
        }
    }

    @Test fun cancelRunsOnlyAfterSuccessfulDelete() = runBlocking {
        var cancels = 0
        val scheduler = object : ReminderScheduler {
            override suspend fun schedule(job: Job) = ReminderSyncResult(4, 0, false)
            override suspend fun cancel(jobId: Long): ReminderSyncResult {
                assertTrue(deleted)
                cancels++
                error("injected")
            }
        }
        val coordinator = JobMutationCoordinator(gateway, scheduler)
        rejectDelete = true
        assertNull(coordinator.deleteJobWithReminderResult(1).reminderSync)
        assertEquals(0, cancels)
        rejectDelete = false
        val outcome = coordinator.deleteJobWithReminderResult(1)
        assertEquals(DeleteResult.Success, outcome.result)
        assertTrue(outcome.needsRecovery)
        assertEquals(1, cancels)
    }

    @Test fun updateJobAndPaymentHandleSchedulerFailuresGracefully() = runBlocking {
        val scheduler = object : ReminderScheduler {
            override suspend fun schedule(job: Job): ReminderSyncResult {
                error("scheduler exception")
            }
            override suspend fun cancel(jobId: Long) = ReminderSyncResult(0, 0, false)
        }
        val coordinator = JobMutationCoordinator(gateway, scheduler)

        val updateOutcome = coordinator.updateJobWithReminderResult(1L, draft)
        assertEquals(JobResult.Success(job), updateOutcome.result)
        assertTrue(updateOutcome.needsRecovery)

        val paymentOutcome = coordinator.updatePaymentWithReminderResult(1L, 500000L)
        assertEquals(PaymentUpdateResult.Success(job), paymentOutcome.result)
        assertTrue(paymentOutcome.needsRecovery)
    }

    @Test fun legacyApiDelegationReturnsResultsCorrectly() = runBlocking {
        val scheduler = object : ReminderScheduler {
            override suspend fun schedule(job: Job) = ReminderSyncResult(4, 0, false)
            override suspend fun cancel(jobId: Long) = ReminderSyncResult(4, 0, false)
        }
        val coordinator = JobMutationCoordinator(gateway, scheduler)

        assertEquals(JobResult.Success(job), coordinator.saveJob(draft))
        assertEquals(JobResult.Success(job), coordinator.updateJob(1L, draft))
        assertEquals(DeleteResult.Success, coordinator.deleteJob(1L))
        assertEquals(PaymentUpdateResult.Success(job), coordinator.updatePayment(1L, 100L))
    }
    @Test fun editCancelsBeforeSchedulingReplacement() = runBlocking {
        val calls = mutableListOf<String>()
        val scheduler = object : ReminderScheduler {
            override suspend fun cancel(jobId: Long): ReminderSyncResult {
                calls += "cancel:$jobId"
                return ReminderSyncResult(4, 0, false)
            }
            override suspend fun schedule(job: Job): ReminderSyncResult {
                calls += "schedule:${job.id}"
                return ReminderSyncResult(4, 0, false)
            }
        }
        JobMutationCoordinator(gateway, scheduler).updateJobWithReminderResult(1, draft)
        assertEquals(listOf("cancel:1", "schedule:1"), calls)
    }

    @Test fun recoveryWaitsForPostCommitSyncAndRetryNeverInserts() = runBlocking {
        val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        var recovered = false
        val scheduler = object : ReminderScheduler, ReminderRecovery {
            override suspend fun schedule(job: Job): ReminderSyncResult {
                entered.complete(Unit)
                release.await()
                return ReminderSyncResult(0, 0, true)
            }
            override suspend fun cancel(jobId: Long) = ReminderSyncResult(4, 0, false)
            override suspend fun recover(reason: RecoveryReason): ReminderSyncResult {
                recovered = true
                return ReminderSyncResult(4, 0, false)
            }
        }
        val coordinator = JobMutationCoordinator(gateway, scheduler)
        val save = async { coordinator.saveJobWithReminderResult(draft) }
        entered.await()
        val retry = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            coordinator.recover(RecoveryReason.RETRY)
        }
        assertFalse(recovered)
        release.complete(Unit)
        assertTrue(save.await().needsRecovery)
        assertFalse(retry.await().needsRecovery)
        assertFalse(coordinator.needsRecovery.value)
        assertEquals(1, saves)
    }

}
