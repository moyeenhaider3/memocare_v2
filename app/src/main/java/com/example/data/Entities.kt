package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val syncId: String = "rem_${UUID.randomUUID().toString().replace("-", "").take(16)}",
    val name: String,
    val type: String, // Medical, Meal, Lifestyle, Kids, Hydration
    val anchorEvent: String = "None", // Breakfast, Lunch, Dinner, WakeUp, Sleep, None
    val anchorTime: String = "08:00", // HH:MM (24-hour internal format)
    val offsetMinutes: Int = 0,
    val direction: String = "Fixed", // Before, After, Fixed
    val notes: String = "",
    val parentId: Int? = null, // Link to previous step in chain
    val isChainStart: Boolean = true, // Scheduled automatically, or only after parent is done
    val repeatDays: String = "1,2,3,4,5,6,7", // Calendar.DAY_OF_WEEK: Sunday=1 ... Saturday=7
    var scheduledTime: String? = null, // Calculated HH:MM for today
    val isActive: Boolean = true,
    var lastAction: String? = null, // DONE, SNOOZED, SKIPPED, MISSED, PAUSED_BY_PARENT
    var lastActionTime: Long? = null,
    val updatedByName: String = "",
    val updatedByRole: String = "patient",
    val scheduleUpdatedAt: Long = System.currentTimeMillis()
) {
    /** Checks if reminder is active on the given Calendar.DAY_OF_WEEK (1=Sun..7=Sat). */
    fun isActiveOnDay(dayOfWeek: Int): Boolean {
        if (repeatDays.isBlank()) return true
        val days = repeatDays.split(",").mapNotNull { it.trim().toIntOrNull() }
        return days.isEmpty() || days.contains(dayOfWeek)
    }
}

@Entity(tableName = "confirmation_logs")
data class ConfirmationLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val reminderId: Int,
    val reminderName: String,
    val reminderType: String,
    val scheduledAt: Long,
    val action: String, // DONE, SNOOZED, SKIPPED, MISSED
    val actionedAt: Long = System.currentTimeMillis(),
    val notes: String = ""
)
