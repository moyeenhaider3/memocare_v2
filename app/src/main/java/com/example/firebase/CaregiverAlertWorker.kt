package com.example.firebase

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

object CaregiverNotificationHelper {
    const val CHANNEL_ID = "memocare_caregiver_alerts_channel"
    private const val PREFS_NAME = "memocare_caregiver_notified"
    private const val KEY_NOTIFIED_IDS = "notified_alert_ids"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Care Circle Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when a loved one skips or misses a scheduled reminder"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun notifyNewUnreadAlerts(context: Context, unreadAlerts: List<CaregiverAlert>) {
        if (unreadAlerts.isEmpty()) return
        ensureChannel(context)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val freshAlerts = unreadAlerts.filter { it.id.isNotBlank() && it.id !in alreadyNotified }
        if (freshAlerts.isEmpty()) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_caregiver_alerts", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            9021,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        freshAlerts.take(3).forEachIndexed { idx, alert ->
            val patient = alert.patientName.ifBlank { "Your loved one" }
            val actionWord = if (alert.alertType == CareCircleConstants.ALERT_MISSED) "missed" else "skipped"
            val title = "$patient $actionWord ${alert.reminderTitle}"
            val body = if (alert.skipReason.isNotBlank()) {
                "Reason: ${alert.skipReason}. Tap to check in."
            } else {
                "Tap to open Care Circle and check in."
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()

            nm.notify(8100 + alert.id.hashCode().and(0x0FFF) + idx, notification)
            alreadyNotified.add(alert.id)
        }

        // Keep set bounded to latest 120 IDs
        val bounded = alreadyNotified.toList().takeLast(120).toSet()
        prefs.edit().putStringSet(KEY_NOTIFIED_IDS, bounded).apply()
    }
}

class CaregiverAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return Result.success()
        if (currentUser.isAnonymous) return Result.success()

        return try {
            val repo = CareCircleFirestoreRepository(applicationContext)
            val unread = repo.fetchUnreadAlertsForCaregiver().getOrElse { emptyList() }
            if (unread.isNotEmpty()) {
                CaregiverNotificationHelper.notifyNewUnreadAlerts(applicationContext, unread)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "CaregiverAlertWorker check failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "CaregiverAlertWorker"
        private const val UNIQUE_WORK_NAME = "memocare_caregiver_alert_poll"

        fun schedulePeriodicChecks(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<CaregiverAlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelPeriodicChecks(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
