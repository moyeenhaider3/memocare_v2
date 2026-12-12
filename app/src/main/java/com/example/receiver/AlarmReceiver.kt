package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.data.AppDatabase
import com.example.data.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class AlarmReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "AlarmReceiver"
        const val CHANNEL_ID = "memocare_alarms_channel"
        private const val CHANNEL_NAME = "MemoCare Critical Alerts"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra("REMINDER_ID", -1)
        val fallbackName = intent.getStringExtra("REMINDER_NAME") ?: "Medication Reminder"
        val fallbackNotes = intent.getStringExtra("REMINDER_NOTES") ?: ""
        val fallbackType = intent.getStringExtra("REMINDER_TYPE") ?: "Medical"

        if (reminderId == -1) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context.applicationContext)
                val repo = ReminderRepository(db.reminderDao(), context.applicationContext)

                // Ensure day rollover happened even if app wasn't opened today
                repo.performDailyResetIfNeeded()

                if (repo.isPausedForToday()) {
                    Log.d(TAG, "Skipping alarm $reminderId because alerts are paused for today.")
                    return@launch
                }

                val reminder = repo.getReminderById(reminderId)
                if (reminder == null || !reminder.isActive) {
                    Log.d(TAG, "Skipping alarm $reminderId: deleted or inactive.")
                    return@launch
                }

                // Prevent firing if already marked DONE / SKIPPED / MISSED today
                if (reminder.lastAction in listOf("DONE", "SKIPPED", "MISSED") &&
                    reminder.lastActionTime != null &&
                    isSameDay(reminder.lastActionTime!!, System.currentTimeMillis())
                ) {
                    Log.d(TAG, "Skipping alarm $reminderId: already ${reminder.lastAction} today.")
                    return@launch
                }

                fireAlert(
                    context = context.applicationContext,
                    reminderId = reminder.id,
                    reminderName = reminder.name.ifBlank { fallbackName },
                    reminderNotes = reminder.notes.ifBlank { fallbackNotes },
                    reminderType = reminder.type.ifBlank { fallbackType },
                    snoozeMinutes = repo.getPrefInt("snooze_duration", 10)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error handling alarm $reminderId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun fireAlert(
        context: Context,
        reminderId: Int,
        reminderName: String,
        reminderNotes: String,
        reminderType: String,
        snoozeMinutes: Int
    ) {
        val alertIntent = Intent(context, com.example.ui.AlertActivity::class.java).apply {
            putExtra("REMINDER_ID", reminderId)
            putExtra("REMINDER_NAME", reminderName)
            putExtra("REMINDER_NOTES", reminderNotes)
            putExtra("REMINDER_TYPE", reminderType)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen medication and daily routine reminders"
                enableLights(true)
                enableVibration(true)
                setBypassDnd(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            reminderId,
            alertIntent,
            pendingFlags
        )

        val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_DONE
            putExtra("REMINDER_ID", reminderId)
        }
        val donePendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId + 10_000,
            doneIntent,
            pendingFlags
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE
            putExtra("REMINDER_ID", reminderId)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId + 20_000,
            snoozeIntent,
            pendingFlags
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(reminderName)
            .setContentText(reminderNotes.ifBlank { "Time for your scheduled reminder." })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(0, "Mark Done", donePendingIntent)
            .addAction(0, "Snooze ${snoozeMinutes}m", snoozePendingIntent)
            .setAutoCancel(true)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        notificationManager.notify(reminderId, notification)

        try {
            context.startActivity(alertIntent)
        } catch (e: Exception) {
            Log.d(TAG, "Relying on full-screen notification intent for reminder $reminderId")
        }
    }

    private fun isSameDay(t1: Long, t2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }
}
