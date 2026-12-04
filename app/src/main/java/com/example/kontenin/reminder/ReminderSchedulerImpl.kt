package com.example.kontenin.reminder

import com.example.kontenin.contract.AlarmPrecision
import com.example.kontenin.contract.AlarmResult
import com.example.kontenin.contract.ReminderAlarm
import com.example.kontenin.contract.ReminderAlarmPort
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.contract.ReminderKind
import com.example.kontenin.contract.ReminderRecovery
import com.example.kontenin.contract.ReminderScheduler
import com.example.kontenin.contract.ReminderSyncResult
import com.example.kontenin.model.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class ReminderSchedulerImpl(
    private val alarmPort: ReminderAlarmPort,
    private val timeCalculator: ReminderTimeCalculator,
    private val jobGateway: () -> com.example.kontenin.contract.JobGateway
) : ReminderScheduler, ReminderRecovery {

    private val registeredKeysFlow = MutableStateFlow<Set<ReminderKey>>(emptySet())
    val registeredKeys = registeredKeysFlow.asStateFlow()

    override suspend fun schedule(job: Job): ReminderSyncResult {
        require(job.id > 0) { "Job must have positive ID" }
        
        val reminderTimes = timeCalculator.calculateReminderTimes(job)
        val skippedCount = timeCalculator.calculateSkippedCount(job)
        
        val activeKinds = reminderTimes.map { it.kind }.toSet()
        val unusedKinds = ReminderKind.values().filter { it !in activeKinds }

        var scheduledCount = 0
        var needsRecovery = false

        for (kind in unusedKinds) {
            val key = ReminderKey(job.id, kind)
            val result = alarmPort.cancel(key)
            if (result is AlarmResult.Cancelled) {
                registeredKeysFlow.value = registeredKeysFlow.value - key
            } else {
                needsRecovery = true
            }
        }

        for (reminderTime in reminderTimes) {
            val key = ReminderKey(job.id, reminderTime.kind)
            val alarm = ReminderAlarm(key, reminderTime.triggerAtMillis)
            
            val result = alarmPort.schedule(alarm, AlarmPrecision.EXACT)
            when (result) {
                is AlarmResult.Scheduled -> {
                    scheduledCount++
                    registeredKeysFlow.value = registeredKeysFlow.value + key
                }
                is AlarmResult.Failed -> {
                    needsRecovery = true
                }
                is AlarmResult.Cancelled -> {
                }
            }
        }
        
        return ReminderSyncResult(scheduledCount, skippedCount, needsRecovery)
    }

    override suspend fun cancel(jobId: Long): ReminderSyncResult {
        val kinds = ReminderKind.values()
        var cancelledCount = 0
        var needsRecovery = false
        
        for (kind in kinds) {
            val key = ReminderKey(jobId, kind)
            val result = alarmPort.cancel(key)
            if (result is AlarmResult.Cancelled) {
                cancelledCount++
                registeredKeysFlow.value = registeredKeysFlow.value - key
            } else { needsRecovery = true }
        }
        
        return ReminderSyncResult(cancelledCount, 0, needsRecovery)
    }

    override suspend fun recover(reason: com.example.kontenin.contract.RecoveryReason): ReminderSyncResult {
        val gateway = jobGateway()
        val allJobs: List<Job> = gateway.observeAllJobs().first()
        
        var totalScheduled = 0
        var totalSkipped = 0
        var needsRecovery = false
        
        val currentRegisteredKeys = alarmPort.registeredKeys()
        val dbKeys = mutableSetOf<ReminderKey>()
        
        for (job in allJobs) {
            val reminderTimes = timeCalculator.calculateReminderTimes(job)
            val skippedCount = timeCalculator.calculateSkippedCount(job)
            totalSkipped += skippedCount
            
            for (reminderTime in reminderTimes) {
                val key = ReminderKey(job.id, reminderTime.kind)
                dbKeys.add(key)
                
                if (key in currentRegisteredKeys) {
                    val alarm = ReminderAlarm(key, reminderTime.triggerAtMillis)
                    val result = alarmPort.schedule(alarm, AlarmPrecision.EXACT)
                    when (result) {
                        is AlarmResult.Scheduled -> totalScheduled++
                        is AlarmResult.Failed -> needsRecovery = true
                        is AlarmResult.Cancelled -> {}
                    }
                } else {
                    val alarm = ReminderAlarm(key, reminderTime.triggerAtMillis)
                    val result = alarmPort.schedule(alarm, AlarmPrecision.EXACT)
                    when (result) {
                        is AlarmResult.Scheduled -> {
                            totalScheduled++
                            registeredKeysFlow.value = registeredKeysFlow.value + key
                        }
                        is AlarmResult.Failed -> needsRecovery = true
                        is AlarmResult.Cancelled -> {}
                    }
                }
            }
        }
        
        val staleKeys = currentRegisteredKeys - dbKeys
        for (key in staleKeys) {
            if (alarmPort.cancel(key) == AlarmResult.Cancelled) {
                registeredKeysFlow.value = registeredKeysFlow.value - key
            } else { needsRecovery = true }
        }
        
        return ReminderSyncResult(totalScheduled, totalSkipped, needsRecovery)
    }
}