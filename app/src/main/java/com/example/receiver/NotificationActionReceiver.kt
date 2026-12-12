package com.example.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.AppDatabase
import com.example.data.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "NotifActionReceiver"
        const val ACTION_MARK_DONE = "com.example.ACTION_NOTIFICATION_MARK_DONE"
        const val ACTION_SNOOZE = "com.example.ACTION_NOTIFICATION_SNOOZE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getIntExtra("REMINDER_ID", -1)
        if (reminderId == -1) return

        // Cancel active notification immediately so user gets instant visual feedback
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(reminderId)

        val actionType = when (intent.action) {
            ACTION_MARK_DONE -> "DONE"
            ACTION_SNOOZE -> "SNOOZED"
            else -> return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context.applicationContext)
                val repo = ReminderRepository(db.reminderDao(), context.applicationContext)
                repo.confirmReminder(reminderId, actionType)
                Log.d(TAG, "Processed notification action $actionType for reminder $reminderId")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process notification action $actionType", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
