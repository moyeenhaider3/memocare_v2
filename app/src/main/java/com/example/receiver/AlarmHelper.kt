package com.example.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.data.Reminder
import java.util.Calendar

object AlarmHelper {
    private const val TAG = "AlarmHelper"

    fun scheduleReminderAlarm(
        context: Context,
        reminder: Reminder,
        scheduleNextDay: Boolean = false,
        forceTodayIfFuture: Boolean = false
    ) {
        val timeString = reminder.scheduledTime ?: return
        if (!reminder.isActive) {
            cancelReminderAlarm(context, reminder.id)
            return
        }

        try {
            val parts = timeString.split(":")
            if (parts.size != 2) return
            val hour = parts[0].toIntOrNull() ?: return
            val minute = parts[1].toIntOrNull() ?: return

            val now = Calendar.getInstance()
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (scheduleNextDay) {
                calendar.add(Calendar.DATE, 1)
            } else if (!calendar.after(now)) {
                if (forceTodayIfFuture) {
                    calendar.timeInMillis = System.currentTimeMillis() + 5_000L
                } else {
                    calendar.add(Calendar.DATE, 1)
                }
            }

            // Advance to next allowed Calendar.DAY_OF_WEEK (1=Sun..7=Sat)
            var loops = 0
            while (!reminder.isActiveOnDay(calendar.get(Calendar.DAY_OF_WEEK)) && loops < 7) {
                calendar.add(Calendar.DATE, 1)
                loops++
            }

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("REMINDER_ID", reminder.id)
                putExtra("REMINDER_NAME", reminder.name)
                putExtra("REMINDER_NOTES", reminder.notes)
                putExtra("REMINDER_TYPE", reminder.type)
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reminder.id,
                intent,
                flags
            )

            val showIntent = PendingIntent.getActivity(
                context,
                reminder.id + 50_000,
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
                flags
            )

            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }

            if (canExact) {
                // setAlarmClock wakes reliably even through strict Doze and shows next alarm in system UI
                val clockInfo = AlarmManager.AlarmClockInfo(calendar.timeInMillis, showIntent)
                alarmManager.setAlarmClock(clockInfo, pendingIntent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            }

            Log.d(TAG, "Scheduled alarm for '${reminder.name}' at ${calendar.time} (id=${reminder.id}, exact=$canExact)")
        } catch (e: Exception) {
            Log.e(TAG, "Error scheduling alarm for reminder ${reminder.id}", e)
        }
    }

    fun cancelReminderAlarm(context: Context, reminderId: Int) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, AlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reminderId,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
                Log.d(TAG, "Canceled alarm for reminder id=$reminderId")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error canceling alarm for $reminderId", e)
        }
    }
}
