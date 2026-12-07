package com.example.kontenin.platform

import android.content.Intent
import com.example.kontenin.contract.JobGateway
import kotlinx.coroutines.flow.firstOrNull

class NotificationRouteHandler(
    private val jobGateway: JobGateway
) {
    companion object {
        const val EXTRA_JOB_ID = "job_id"
    }

    suspend fun extractJobId(intent: Intent): Long? {
        val jobId = intent.getLongExtra(EXTRA_JOB_ID, -1L)
        if (jobId == -1L) return null
        
        val job = jobGateway.observeJob(jobId).firstOrNull()
        return if (job != null) jobId else null
    }
}
