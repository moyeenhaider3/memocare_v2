package com.example.util

import android.app.TimePickerDialog
import android.content.Context
import com.example.data.Reminder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatters {

    fun todayYmd(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun formatTime12Hour(time24: String?): String {
        if (time24.isNullOrBlank()) return "Waiting"
        val parts = time24.trim().split(":")
        if (parts.size != 2) return time24
        val hour = parts[0].toIntOrNull() ?: return time24
        val minute = parts[1].toIntOrNull() ?: return time24
        val amPm = if (hour >= 12) "PM" else "AM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(Locale.US, "%d:%02d %s", displayHour, minute, amPm)
    }

    fun formatTimestamp12Hour(millis: Long): String {
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    }

    fun formatDateHeader(millis: Long): String {
        val nowCal = Calendar.getInstance()
        val targetCal = Calendar.getInstance().apply { timeInMillis = millis }

        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)

        return when {
            sameYear && dayDiff == 0 -> "Today"
            sameYear && dayDiff == 1 -> "Yesterday"
            else -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(millis))
        }
    }

    fun greetingForHour(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        return when (hourOfDay) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun minutesOfDay(time24: String?): Int? {
        if (time24.isNullOrBlank()) return null
        val parts = time24.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun overdueMinutes(reminder: Reminder): Int? {
        if (!reminder.isChainStart || reminder.lastAction != null) return null
        val target = minutesOfDay(reminder.scheduledTime) ?: return null
        val diff = currentMinutesOfDay() - target
        return if (diff > 0) diff else null
    }

    fun formatDurationHuman(minutes: Int): String {
        val abs = kotlin.math.abs(minutes)
        return when {
            abs < 60 -> "${abs}m"
            abs % 60 == 0 -> "${abs / 60}h"
            else -> "${abs / 60}h ${abs % 60}m"
        }
    }

    fun timeBucketFor(time24: String?): String {
        val mins = minutesOfDay(time24) ?: return "Waiting on Previous Step"
        return when {
            mins < 12 * 60 -> "Morning"
            mins < 17 * 60 -> "Afternoon"
            mins < 21 * 60 -> "Evening"
            else -> "Bedtime"
        }
    }

    fun anchorLabel(anchorEvent: String): String = when (anchorEvent) {
        "WakeUp" -> "Wake Up"
        "Breakfast" -> "Breakfast"
        "Lunch" -> "Lunch"
        "Dinner" -> "Dinner"
        "Sleep" -> "Bedtime"
        else -> "Fixed Time"
    }

    fun describeSchedule(reminder: Reminder, parentName: String? = null): String {
        if (!reminder.isChainStart && reminder.parentId != null) {
            val target = parentName ?: "previous step"
            return if (reminder.offsetMinutes <= 0) {
                "Right after $target"
            } else {
                "${reminder.offsetMinutes}m after $target"
            }
        }
        if (reminder.anchorEvent == "None") {
            return formatTime12Hour(reminder.scheduledTime ?: reminder.anchorTime)
        }
        val anchor = anchorLabel(reminder.anchorEvent)
        return when (reminder.direction) {
            "Before" -> if (reminder.offsetMinutes > 0) "${reminder.offsetMinutes}m before $anchor" else "At $anchor"
            "After" -> if (reminder.offsetMinutes > 0) "${reminder.offsetMinutes}m after $anchor" else "At $anchor"
            else -> "At $anchor"
        }
    }

    fun formatRepeatDays(repeatDays: String): String {
        if (repeatDays.isBlank()) return "Every day"
        val set = repeatDays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        if (set.isEmpty() || set.size == 7) return "Every day"
        val weekdays = setOf(
            Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
            Calendar.THURSDAY, Calendar.FRIDAY
        )
        val weekends = setOf(Calendar.SATURDAY, Calendar.SUNDAY)
        if (set == weekdays) return "Weekdays"
        if (set == weekends) return "Weekends"

        val ordered = listOf(
            Calendar.SUNDAY to "Sun",
            Calendar.MONDAY to "Mon",
            Calendar.TUESDAY to "Tue",
            Calendar.WEDNESDAY to "Wed",
            Calendar.THURSDAY to "Thu",
            Calendar.FRIDAY to "Fri",
            Calendar.SATURDAY to "Sat"
        )
        return ordered.filter { set.contains(it.first) }.joinToString(", ") { it.second }
    }

    fun showTimePicker(
        context: Context,
        initialTime24: String,
        onSelected: (String) -> Unit
    ) {
        val parts = initialTime24.split(":")
        val cal = Calendar.getInstance()
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.HOUR_OF_DAY)
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: cal.get(Calendar.MINUTE)
        TimePickerDialog(
            context,
            { _, h, m ->
                onSelected(String.format(Locale.US, "%02d:%02d", h, m))
            },
            hour,
            minute,
            false // 12-hour picker for senior readability
        ).show()
    }
}
