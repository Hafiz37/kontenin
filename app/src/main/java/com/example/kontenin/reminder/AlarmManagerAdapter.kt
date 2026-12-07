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
    // Persist identities before calling the OS so recovery can reconcile a
    // deleted job even if the process dies between its commit and cancellation.
    private val registry = context.getSharedPreferences("reminder_keys_$receiverAction", Context.MODE_PRIVATE)
    private fun readKeys(): Set<ReminderKey> = registry.getStringSet("keys", emptySet()).orEmpty()
        .mapNotNull { ReminderIdentity.fromUri(android.net.Uri.parse(it)) }.toSet()
    private fun remember(key: ReminderKey, add: Boolean): Boolean {
        val keys = readKeys().toMutableSet()
        if (add) keys.add(key) else keys.remove(key)
        return registry.edit().putStringSet("keys", keys.map { ReminderIdentity.toUri(it).toString() }.toSet()).commit()
    }

    override suspend fun registeredKeys(): Set<ReminderKey> {
        return withContext(dispatcher) { readKeys() }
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
            
            if (!remember(key, true)) return@withContext AlarmResult.Failed
            cancelLegacyIntent(key)
            val intent = createIntent(key).putExtra("trigger_at", triggerAtMillis)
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
                AlarmResult.Scheduled(if (useExact) AlarmPrecision.EXACT else AlarmPrecision.INEXACT)
            } catch (e: SecurityException) {
                if (precision == AlarmPrecision.EXACT && exactAllowed) {
                    try {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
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
                cancelLegacyIntent(key)
                val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                notifications.cancel(ReminderIdentity.toNotificationTag(key), key.jobId.toInt())
                if (remember(key, false)) AlarmResult.Cancelled else AlarmResult.Failed
            } catch (e: Exception) {
                AlarmResult.Failed
            }
        }
    }

    private fun createIntent(key: ReminderKey): Intent {
        val uri = ReminderIdentity.toUri(key)
        return Intent(receiverAction).setData(uri).setClass(context, ReminderReceiver::class.java)
    }

    private fun cancelLegacyIntent(key: ReminderKey) {
        val old = PendingIntent.getBroadcast(context,
            ReminderIdentity.toPendingIntentRequestCode(key),
            Intent(receiverAction).setData(ReminderIdentity.toUri(key)),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        old?.let { alarmManager.cancel(it); it.cancel() }
    }

    private fun checkNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == 
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        return true
    }
}