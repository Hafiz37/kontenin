package com.example.kontenin.domain

import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.JobGateway
import com.example.kontenin.contract.JobResult
import com.example.kontenin.contract.PaymentUpdateResult
import com.example.kontenin.contract.ReminderScheduler
import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft

class JobMutationCoordinator(
    private val jobGateway: JobGateway,
    private val reminderScheduler: ReminderScheduler
) {

    suspend fun saveJob(draft: JobDraft): JobResult {
        val result = jobGateway.saveJob(draft)
        if (result is JobResult.Success) {
            val syncResult = reminderScheduler.schedule(result.job)
            if (syncResult.needsRecovery) {
                // Alarm scheduling failed but job saved - recovery will handle it
            }
        }
        return result
    }

    suspend fun updateJob(id: Long, draft: JobDraft): JobResult {
        val result = jobGateway.updateJob(id, draft)
        if (result is JobResult.Success) {
            val syncResult = reminderScheduler.schedule(result.job)
            if (syncResult.needsRecovery) {
                // Alarm scheduling failed but job updated - recovery will handle it
            }
        }
        return result
    }

    suspend fun deleteJob(id: Long): DeleteResult {
        val cancelResult = reminderScheduler.cancel(id)
        val deleteResult = jobGateway.deleteJob(id)
        return deleteResult
    }

    suspend fun updatePayment(id: Long, dibayar: Long): PaymentUpdateResult {
        val result = jobGateway.updatePayment(id, dibayar)
        if (result is PaymentUpdateResult.Success) {
            val syncResult = reminderScheduler.schedule(result.job)
            if (syncResult.needsRecovery) {
                // Recovery will handle it
            }
        }
        return result
    }
}