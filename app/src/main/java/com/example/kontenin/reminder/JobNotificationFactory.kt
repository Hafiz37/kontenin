package com.example.kontenin.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.kontenin.MainActivity
import com.example.kontenin.R
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.model.Job
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JobNotificationFactory(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "pengingat_job"
        private const val CHANNEL_NAME = "Pengingat Job"
        private const val EXTRA_JOB_ID = "job_id"
    }

    init {
        createNotificationChannel()
    }

    fun build(key: ReminderKey, job: Job): Notification {
        val coupleName = "${job.namaPengantin1} & ${job.namaPengantin2}"
        val dateStr = java.time.LocalDate.ofEpochDay(job.tanggal)
            .format(java.time.format.DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale("id", "ID")))
        
        val hours = job.jamMulaiMenit / 60
        val minutes = job.jamMulaiMenit % 60
        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", hours, minutes)
        
        val title = "Pengingat: $coupleName"
        val text = "$dateStr · $timeStr · ${job.acara}"
        
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_JOB_ID, job.id)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context,
            ReminderIdentity.toPendingIntentRequestCode(key),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi pengingat jadwal job mendatang"
            }
            
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}
