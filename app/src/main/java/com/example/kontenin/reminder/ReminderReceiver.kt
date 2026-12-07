package com.example.kontenin.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.NotificationManager
import android.util.Log
import com.example.kontenin.appContainer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.firstOrNull

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.data?.let(ReminderIdentity::fromUri) ?: return
        val triggerAt = intent.getLongExtra("trigger_at", Long.MIN_VALUE)
        if (triggerAt == Long.MIN_VALUE) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeout(8_000) {
                    val container = context.appContainer
                    container.jobMutationCoordinator.withReminderLock {
                        val job = container.jobGateway.observeJob(key.jobId).firstOrNull() ?: return@withReminderLock
                        val expected = container.reminderTimeCalculator.calculateNextAlarm(
                            key.kind, job.tanggal, job.jamMulaiMenit, includePast = true)
                        val now = container.clock.nowEpochMillis()
                        val eventAt = java.time.LocalDate.ofEpochDay(job.tanggal)
                            .atTime(job.jamMulaiMenit / 60, job.jamMulaiMenit % 60)
                            .atZone(java.time.ZoneId.of("Asia/Jakarta")).toInstant().toEpochMilli()
                        // Reject queued alarms for an edited/deleted job, but allow
                        // normal OS delay: a due alarm is necessarily in the past.
                        if (expected != triggerAt || now < triggerAt || now >= eventAt) return@withReminderLock
                        val notification = JobNotificationFactory(context).build(key, job)
                        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        manager.notify(ReminderIdentity.toNotificationTag(key), key.jobId.toInt(), notification)
                    }
                }
            } catch (e: Exception) {
                Log.w("ReminderDelivery", "Unable to deliver reminder", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
