package com.example.kontenin.contract

import com.example.kontenin.model.Job

sealed interface PermissionStatus {
    data object Granted : PermissionStatus
    data object Denied : PermissionStatus
    data object NotRequested : PermissionStatus
}

sealed interface RequestPermissionResult {
    data object Granted : RequestPermissionResult
    data object Denied : RequestPermissionResult
    data object Cancelled : RequestPermissionResult
}

sealed interface TestReminderResult {
    data object Scheduled : TestReminderResult
    data object PermissionDenied : TestReminderResult
    data class Failed(val message: String) : TestReminderResult

    // Legacy aliases for backward compatibility
    data object Success : TestReminderResult
    data class Error(val message: String) : TestReminderResult
}

data class ReminderScheduleResult(
    val scheduledCount: Int,
    val skippedCount: Int,
    val needsRecovery: Boolean = false
)

interface ReminderGateway {
    suspend fun getNotificationPermissionStatus(): PermissionStatus
    suspend fun getExactAlarmPermissionStatus(): PermissionStatus

    // Default/Legacy helpers
    suspend fun getPermissionStatus(): PermissionStatus = getNotificationPermissionStatus()

    suspend fun testReminder(): TestReminderResult

    suspend fun scheduleJobReminders(
        job: Job
    ): ReminderScheduleResult

    suspend fun cancelJobReminders(jobId: Long)
}
