package com.example.kontenin.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.kontenin.KonteninApplication
import com.example.kontenin.contract.RecoveryReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return

        val reason = when (action) {
            Intent.ACTION_BOOT_COMPLETED -> RecoveryReason.BOOT
            Intent.ACTION_MY_PACKAGE_REPLACED -> RecoveryReason.PACKAGE_REPLACED
            android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> RecoveryReason.PERMISSION_CHANGED
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> RecoveryReason.STARTUP
            else -> return
        }

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                kotlinx.coroutines.withTimeout(8_000) {
                    val result = (context.applicationContext as KonteninApplication).container.reminderRecovery.recover(reason)
                    android.util.Log.i("ReminderRecovery", "$reason: $result")
                }
            } catch (e: Exception) {
                android.util.Log.w("ReminderRecovery", "Recovery deferred until next foreground", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
