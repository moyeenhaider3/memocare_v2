package com.example

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Reminder
import com.example.data.ReminderRepository
import com.example.receiver.BootReceiver
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/**
 * Verifies phone restart (BOOT_COMPLETED) and timezone/clock change (TIMEZONE_CHANGED / TIME_CHANGED)
 * alarm restoration, data preservation, and manifest broadcast receiver registration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BootAndTimezoneRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: ReminderRepository
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("memocare_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ReminderRepository(db.reminderDao(), context)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
        db.close()
    }

    @Test
    fun `manifest registers BootReceiver for boot, timezone, time, and package replace events`() {
        val pm = context.packageManager
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
        for (action in actions) {
            val receivers = pm.queryBroadcastReceivers(Intent(action), 0)
            val hasBootReceiver = receivers.any {
                it.activityInfo?.name == BootReceiver::class.java.name
            }
            assertTrue("BootReceiver must be registered for $action", hasBootReceiver)
        }
    }

    @Test
    fun `phone restart reschedules both pending today alarms and next-day alarms for completed routines`() = runTest {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)

        val pendingId = repo.insertReminder(
            Reminder(
                name = "Evening Prescription",
                type = "Medical",
                anchorEvent = "None",
                anchorTime = "21:00",
                direction = "Fixed",
                isChainStart = true,
                isActive = true
            )
        ).toInt()

        val completedId = repo.insertReminder(
            Reminder(
                name = "Morning Prescription",
                type = "Medical",
                anchorEvent = "Breakfast",
                anchorTime = "08:00",
                direction = "After",
                offsetMinutes = 15,
                isChainStart = true,
                isActive = true
            )
        ).toInt()
        repo.confirmReminder(completedId, "DONE")

        // Simulate Android wiping all AlarmManager alarms on reboot
        shadowAlarmManager.scheduledAlarms.forEach { scheduled ->
            scheduled.operation?.let { alarmManager.cancel(it) }
        }
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // BootReceiver calls performDailyResetIfNeeded() + rescheduleAllActiveAlarms()
        repo.performDailyResetIfNeeded()
        repo.rescheduleAllActiveAlarms()

        val allAfterBoot = repo.getAllRemindersList()
        assertEquals("Existing reminders must survive reboot", 2, allAfterBoot.size)
        assertNotNull(repo.getReminderById(pendingId))
        assertEquals("DONE", repo.getReminderById(completedId)?.lastAction)
        assertTrue(
            "Alarms must be rescheduled after phone restart",
            shadowAlarmManager.scheduledAlarms.size >= 2 || alarmManager.nextAlarmClock != null
        )
    }

    @Test
    fun `timezone change recalculates meal-anchored and fixed schedules in new local timezone`() = runTest {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)

        // Start in New York (UTC-5 / UTC-4)
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        repo.editPrefs { putString("meal_breakfast", "08:00") }

        val mealAnchoredId = repo.insertReminder(
            Reminder(
                name = "Post-Breakfast Step",
                type = "Medical",
                anchorEvent = "Breakfast",
                anchorTime = "08:00",
                direction = "After",
                offsetMinutes = 20,
                isChainStart = true,
                isActive = true
            )
        ).toInt()

        val fixedId = repo.insertReminder(
            Reminder(
                name = "Afternoon Check-In",
                type = "Routine",
                anchorEvent = "None",
                anchorTime = "14:30",
                direction = "Fixed",
                isChainStart = true,
                isActive = true
            )
        ).toInt()

        assertEquals("08:20", repo.getReminderById(mealAnchoredId)?.scheduledTime)
        assertEquals("14:30", repo.getReminderById(fixedId)?.scheduledTime)

        // Travel to Tokyo (UTC+9) -> ACTION_TIMEZONE_CHANGED triggers recalculateAllScheduledTimes()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        shadowAlarmManager.scheduledAlarms.forEach { scheduled ->
            scheduled.operation?.let { alarmManager.cancel(it) }
        }
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        repo.recalculateAllScheduledTimes()

        // Wall-clock routine times stay aligned to patient's local day in the new timezone
        assertEquals("08:20", repo.getReminderById(mealAnchoredId)?.scheduledTime)
        assertEquals("14:30", repo.getReminderById(fixedId)?.scheduledTime)

        // Verify rescheduled alarm trigger time matches the new Asia/Tokyo wall clock
        val triggerTime = alarmManager.nextAlarmClock?.triggerTime
            ?: shadowAlarmManager.scheduledAlarms.firstOrNull()?.triggerAtMs
        assertNotNull("Alarm should be rescheduled after timezone change", triggerTime)
        val calInTokyo = Calendar.getInstance(TimeZone.getTimeZone("Asia/Tokyo")).apply {
            timeInMillis = triggerTime!!
        }
        val scheduledHourMin = calInTokyo.get(Calendar.HOUR_OF_DAY) to calInTokyo.get(Calendar.MINUTE)
        assertTrue(
            "Expected rescheduled trigger to match 08:20 or 14:30 in Asia/Tokyo, got $scheduledHourMin",
            scheduledHourMin == (8 to 20) || scheduledHourMin == (14 to 30)
        )
    }
}
