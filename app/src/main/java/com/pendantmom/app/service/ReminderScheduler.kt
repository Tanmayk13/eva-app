package com.pendantmom.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE) ?: "Eva Deadline Alert"
        val body = inputData.getString(KEY_BODY) ?: "Follow-up action item due"
        val notificationId = inputData.getInt(KEY_NOTIFICATION_ID, System.currentTimeMillis().toInt())

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Meeting Action & Deadline Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(notificationId, notification)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "pendant_mom_reminders"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_NOTIFICATION_ID = "notification_id"
    }
}

class ReminderScheduler(private val context: Context) {
    fun scheduleReminder(meetingTitle: String, actionText: String, delayMinutes: Long): String {
        val data = Data.Builder()
            .putString(ReminderWorker.KEY_TITLE, "Follow-up · $meetingTitle")
            .putString(ReminderWorker.KEY_BODY, actionText)
            .putInt(ReminderWorker.KEY_NOTIFICATION_ID, actionText.hashCode())
            .build()

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueue(request)
        return request.id.toString()
    }

    fun scheduleDeadlineBeforehand(
        meetingTitle: String,
        deadlineText: String,
        triggerAtMillis: Long
    ): String {
        val delayMinutes = ((triggerAtMillis - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
        val data = Data.Builder()
            .putString(ReminderWorker.KEY_TITLE, "Upcoming Deadline · $meetingTitle")
            .putString(ReminderWorker.KEY_BODY, deadlineText)
            .putInt(ReminderWorker.KEY_NOTIFICATION_ID, (meetingTitle + deadlineText).hashCode())
            .build()

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueue(request)
        return request.id.toString()
    }

    fun cancelReminder(workRequestId: String) {
        runCatching {
            val uuid = java.util.UUID.fromString(workRequestId)
            WorkManager.getInstance(context).cancelWorkById(uuid)
        }
    }
}
