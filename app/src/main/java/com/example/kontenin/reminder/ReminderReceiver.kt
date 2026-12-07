package com.example.kontenin.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.kontenin.KonteninApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        val key = ReminderIdentity.fromUri(uri) ?: return

        val appContainer = (context.applicationContext as KonteninApplication).container

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val job = appContainer.jobGateway.observeJob(key.jobId).firstOrNull()
                
                if (job == null) {
                    pendingResult.finish()
                    return@launch
                }

                val alarmTrigger = appContainer.reminderTimeCalculator.calculateNextAlarm(key.kind, job.tanggal, job.jamMulaiMenit)
                if (alarmTrigger == null) {
                    pendingResult.finish()
                    return@launch
                }

                val factory = JobNotificationFactory(context)
                val notification = factory.build(key, job)
                
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                notificationManager.notify(
                    ReminderIdentity.toNotificationTag(key),
                    key.jobId.toInt(),
                    notification
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
