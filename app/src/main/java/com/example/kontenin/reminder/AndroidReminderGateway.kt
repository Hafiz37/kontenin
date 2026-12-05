package com.example.kontenin.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.kontenin.contract.AlarmPrecision
import com.example.kontenin.contract.AlarmResult
import com.example.kontenin.contract.PermissionStatus
import com.example.kontenin.contract.ReminderAlarm
import com.example.kontenin.contract.ReminderAlarmPort
import com.example.kontenin.contract.ReminderCapabilities
import com.example.kontenin.contract.ReminderGateway
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.contract.ReminderKind
import com.example.kontenin.contract.ReminderScheduleResult
import com.example.kontenin.contract.RequestPermissionResult
import com.example.kontenin.contract.TestReminderResult
import com.example.kontenin.model.Job
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidReminderGateway(
    private val context: Context,
    private val alarmPort: ReminderAlarmPort,
    private val scheduler: com.example.kontenin.contract.ReminderScheduler,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main
) : ReminderGateway {

    private val _testReminderMessage = MutableStateFlow<String?>(null)
    val testReminderMessage = _testReminderMessage.asStateFlow()

    override suspend fun getNotificationPermissionStatus(): PermissionStatus {
        return withContext(dispatcher) {
            val capabilities = alarmPort.capabilities()
            if (capabilities.notificationsAllowed) PermissionStatus.Granted else PermissionStatus.Denied
        }
    }

    override suspend fun getExactAlarmPermissionStatus(): PermissionStatus {
        return withContext(dispatcher) {
            val capabilities = alarmPort.capabilities()
            if (capabilities.exactAlarmsAllowed) PermissionStatus.Granted else PermissionStatus.Denied
        }
    }

    override suspend fun testReminder(): TestReminderResult {
        return withContext(dispatcher) {
            val capabilities = alarmPort.capabilities()
            if (!capabilities.notificationsAllowed) {
                _testReminderMessage.value = "Izin notifikasi belum diberikan. Pengingat tidak dapat dijadwalkan."
                return@withContext TestReminderResult.PermissionDenied
            }

            val triggerAtMillis = System.currentTimeMillis() + 60000
            val key = ReminderKey(-1, ReminderKind.H7)
            val alarm = ReminderAlarm(key, triggerAtMillis)

            val precision = if (capabilities.exactAlarmsAllowed) AlarmPrecision.EXACT else AlarmPrecision.INEXACT
            val result = alarmPort.schedule(alarm, precision)

            return@withContext when (result) {
                is AlarmResult.Scheduled -> {
                    _testReminderMessage.value = "Notifikasi uji dijadwalkan. Akan muncul sekitar 1 menit dari sekarang."
                    TestReminderResult.Scheduled
                }
                else -> {
                    _testReminderMessage.value = "Gagal menjadwalkan notifikasi uji."
                    TestReminderResult.Failed("Gagal menjadwalkan alarm uji")
                }
            }
        }
    }

    override suspend fun scheduleJobReminders(job: Job): ReminderScheduleResult {
        return withContext(dispatcher) {
            val result = scheduler.schedule(job)
            ReminderScheduleResult(result.scheduled, result.skipped, result.needsRecovery)
        }
    }

    override suspend fun cancelJobReminders(jobId: Long) {
        withContext(dispatcher) {
            scheduler.cancel(jobId)
        }
    }
}