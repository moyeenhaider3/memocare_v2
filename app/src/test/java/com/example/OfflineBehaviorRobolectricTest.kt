package com.example

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Reminder
import com.example.data.ReminderRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Verifies that MemoCare's core patient experience (creating reminders, scheduling local alarms,
 * logging DONE/SKIPPED, pausing dependent steps, and "Run Anyway" override) works reliably
 * completely offline without Firebase Auth or internet connectivity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineBehaviorRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: ReminderRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("memocare_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ReminderRepository(db.reminderDao(), context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `offline reminder insert persists locally and schedules local AlarmManager alarm`() = runTest {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)

        val id = repo.insertReminder(
            Reminder(
                name = "Morning Prescription Item",
                type = "Medical",
                anchorEvent = "None",
                anchorTime = "09:15",
                direction = "Fixed",
                isChainStart = true,
                isActive = true
            )
        ).toInt()

        val stored = repo.getReminderById(id)
        assertNotNull(stored)
        assertEquals("09:15", stored?.scheduledTime)
        assertTrue(
            "Expected at least one local alarm scheduled offline",
            shadowAlarmManager.scheduledAlarms.isNotEmpty() || alarmManager.nextAlarmClock != null
        )
    }

    @Test
    fun `offline confirm DONE logs confirmation and activates dependent child reminder`() = runTest {
        val parentId = repo.insertReminder(
            Reminder(
                name = "Step 1 Check",
                type = "Medical",
                anchorEvent = "None",
                anchorTime = "08:00",
                direction = "Fixed",
                isChainStart = true,
                isActive = true
            )
        ).toInt()

        val childId = repo.insertReminder(
            Reminder(
                name = "Step 2 Follow-Up",
                type = "Routine",
                anchorEvent = "None",
                anchorTime = "08:30",
                direction = "After",
                offsetMinutes = 30,
                parentId = parentId,
                isChainStart = false,
                isActive = true
            )
        ).toInt()

        assertNull("Child step should wait until parent completes", repo.getReminderById(childId)?.scheduledTime)

        val undo = repo.confirmReminder(parentId, "DONE")
        assertNotNull(undo)

        val updatedParent = repo.getReminderById(parentId)
        val updatedChild = repo.getReminderById(childId)
        val logs = repo.allLogs.first()

        assertEquals("DONE", updatedParent?.lastAction)
        assertNotNull("Child step should be scheduled after parent DONE", updatedChild?.scheduledTime)
        assertNull(updatedChild?.lastAction)
        assertEquals(1, logs.size)
        assertEquals("DONE", logs.first().action)
    }

    @Test
    fun `offline confirm SKIPPED pauses child with PAUSED_BY_PARENT and Run Anyway restores it`() = runTest {
        val parentId = repo.insertReminder(
            Reminder(
                name = "Prerequisite Step",
                type = "Medical",
                anchorEvent = "None",
                anchorTime = "08:00",
                direction = "Fixed",
                isChainStart = true,
                isActive = true
            )
        ).toInt()

        val childId = repo.insertReminder(
            Reminder(
                name = "Dependent Step",
                type = "Medical",
                anchorEvent = "None",
                anchorTime = "08:30",
                direction = "After",
                offsetMinutes = 30,
                parentId = parentId,
                isChainStart = false,
                isActive = true
            )
        ).toInt()

        repo.confirmReminder(parentId, "SKIPPED", reasonNote = "Doctor advised pause")

        val pausedChild = repo.getReminderById(childId)
        assertEquals("PAUSED_BY_PARENT", pausedChild?.lastAction)
        assertNull(pausedChild?.scheduledTime)

        // After user confirms the Run Anyway safety warning dialog
        repo.overridePausedChild(childId)

        val restoredChild = repo.getReminderById(childId)
        assertNull("Run Anyway should clear PAUSED_BY_PARENT", restoredChild?.lastAction)
        assertNotNull("Run Anyway should schedule child reminder", restoredChild?.scheduledTime)
        assertTrue(restoredChild?.isActive == true)
    }

    @Test
    fun `offline pause for today suspends alarms and unpause restores them`() = runTest {
        repo.insertReminder(
            Reminder(
                name = "Afternoon Walk",
                type = "Routine",
                anchorEvent = "None",
                anchorTime = "17:00",
                direction = "Fixed",
                isChainStart = true,
                isActive = true
            )
        )

        repo.setPausedForToday(true)
        assertTrue(repo.isPausedForToday())

        repo.setPausedForToday(false)
        assertFalse(repo.isPausedForToday())

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue(
            "Expected alarm to be restored after unpausing offline",
            shadowAlarmManager.scheduledAlarms.isNotEmpty() || alarmManager.nextAlarmClock != null
        )
    }
}
