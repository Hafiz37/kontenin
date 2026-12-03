package com.example.kontenin.contract

import com.example.kontenin.model.Job

enum class ReminderKind { H7, H3, H1, THREE_HOURS }
data class ReminderKey(val jobId: Long, val kind: ReminderKind)
data class ReminderAlarm(val key: ReminderKey, val triggerAtMillis: Long)
data class ReminderCapabilities(val notificationsAllowed: Boolean, val exactAlarmsAllowed: Boolean)
enum class AlarmPrecision { EXACT, INEXACT }
sealed interface AlarmResult {
    data class Scheduled(val precision: AlarmPrecision) : AlarmResult
    data object Cancelled : AlarmResult
    data object Failed : AlarmResult
}

/** A: system port, fakeable in JVM tests; adapter rechecks exact permission and falls back. */
interface ReminderAlarmPort {
    /** Adapter-owned registry; AlarmManager itself does not enumerate alarms. */
    suspend fun registeredKeys(): Set<ReminderKey>
    suspend fun capabilities(): ReminderCapabilities
    suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult
    suspend fun cancel(key: ReminderKey): AlarmResult
}

/** A: replace the four stable keys for this saved job; never launch a permission UI. */
interface ReminderScheduler {
    suspend fun schedule(job: Job): ReminderSyncResult
    suspend fun cancel(jobId: Long): ReminderSyncResult
}
data class ReminderSyncResult(val scheduled: Int, val skipped: Int, val needsRecovery: Boolean)
enum class RecoveryReason { STARTUP, BOOT, PACKAGE_REPLACED, PERMISSION_CHANGED, MUTATION, IMPORT, RETRY }

/** A: reload the authoritative database, reconcile alarms idempotently, never insert jobs. */
interface ReminderRecovery {
    suspend fun recover(reason: RecoveryReason): ReminderSyncResult
}

/** B: receiver decodes only a stable key, then reloads the current job; missing/stale jobs are ignored. */
interface ReminderDelivery {
    suspend fun deliver(alarm: ReminderAlarm)
}
