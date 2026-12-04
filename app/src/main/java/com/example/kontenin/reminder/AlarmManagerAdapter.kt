package com.example.kontenin.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.kontenin.contract.AlarmPrecision
import com.example.kontenin.contract.AlarmResult
import com.example.kontenin.contract.ReminderAlarm
import com.example.kontenin.contract.ReminderAlarmPort
import com.example.kontenin.contract.ReminderCapabilities
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.contract.ReminderKind
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class AlarmManagerAdapter(
    private val context: Context,
    private val receiverAction: String,
    private val dispatcher: CoroutineDispatcher,
    private val exactAlarmPermissionChecker: () -> Boolean
) : ReminderAlarmPort {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val registeredKeys = mutableSetOf<ReminderKey>()

    override suspend fun registeredKeys(): Set<ReminderKey> {
        return withContext(dispatcher) { registeredKeys.toSet() }
    }

    override suspend fun capabilities(): ReminderCapabilities {
        return withContext(dispatcher) {
            val notificationsAllowed = checkNotificationPermission()
            val exactAlarmsAllowed = exactAlarmPermissionChecker()
            ReminderCapabilities(notificationsAllowed, exactAlarmsAllowed)
        }
    }

    override suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult {
        return withContext(dispatcher) {
            val key = alarm.key
            val triggerAtMillis = alarm.triggerAtMillis
            
            val intent = createIntent(key)
            val requestCode = ReminderIdentity.generateUniqueRequestCode(key.jobId, key.kind)
            
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                flags
            )
            
            val exactAllowed = exactAlarmPermissionChecker()
            val useExact = precision == AlarmPrecision.EXACT && exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
            
            try {
                if (useExact) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
                registeredKeys.add(key)
                AlarmResult.Scheduled(if (useExact) AlarmPrecision.EXACT else AlarmPrecision.INEXACT)
            } catch (e: SecurityException) {
                if (precision == AlarmPrecision.EXACT && exactAllowed) {
                    try {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                        registeredKeys.add(key)
                        AlarmResult.Scheduled(AlarmPrecision.INEXACT)
                    } catch (e2: Exception) {
                        AlarmResult.Failed
                    }
                } else {
                    AlarmResult.Failed
                }
            } catch (e: Exception) {
                AlarmResult.Failed
            }
        }
    }

    override suspend fun cancel(key: ReminderKey): AlarmResult {
        return withContext(dispatcher) {
            val requestCode = ReminderIdentity.generateUniqueRequestCode(key.jobId, key.kind)
            val intent = createIntent(key)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                flags
            )
            
            try {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
                registeredKeys.remove(key)
                AlarmResult.Cancelled
            } catch (e: Exception) {
                AlarmResult.Failed
            }
        }
    }

    private fun createIntent(key: ReminderKey): Intent {
        val uri = ReminderIdentity.toUri(key)
        return Intent(receiverAction).setData(uri)
    }

    private fun checkNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == 
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        return true
    }
}