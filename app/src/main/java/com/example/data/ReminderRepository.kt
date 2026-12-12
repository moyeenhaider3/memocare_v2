package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.firebase.CareCircleFirestoreRepository
import com.example.firebase.CareCircleSyncManager
import com.example.receiver.AlarmHelper
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.TimeFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class UndoSnapshot(
    val logId: Long,
    val previousReminder: Reminder,
    val previousDescendants: List<Reminder>,
    val actionLabel: String
)

data class RoutineShiftSnapshot(
    val anchorEvent: String,
    val previousShiftTime: String?,
    val previousReminders: List<Reminder>
)

class ReminderRepository(
    private val reminderDao: ReminderDao,
    private val context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("memocare_prefs", Context.MODE_PRIVATE)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val firestoreRepo: CareCircleFirestoreRepository by lazy { CareCircleFirestoreRepository(context) }
    val syncManager: CareCircleSyncManager by lazy { CareCircleSyncManager(context, reminderDao, firestoreRepo) }

    val activeReminders: Flow<List<Reminder>> = reminderDao.getActiveRemindersFlow()
    val allReminders: Flow<List<Reminder>> = reminderDao.getAllRemindersFlow()
    val allLogs: Flow<List<ConfirmationLog>> = reminderDao.getAllLogsFlow()

    init {
        if (!prefs.contains("user_name")) {
            prefs.edit().apply {
                putString("user_name", "")
                putString("caregiver_name", "")
                putString("caregiver_email", "")
                putString("caregiver_whatsapp", "")
                putBoolean("caregiver_email_enabled", true)
                putString("theme_mode", MemoCareThemeMode.WARM_LIGHT.prefValue)
                putString("text_size", "Large")
                putBoolean("contrast_mode", false)
                putBoolean("tts_enabled", true)
                putBoolean("tts_slow_speed", true)
                putInt("snooze_duration", 10)
                putInt("escalation_delay", 5)
                putString("meal_wakeup", "07:00")
                putString("meal_breakfast", "08:00")
                putString("meal_lunch", "13:00")
                putString("meal_dinner", "20:00")
                putString("meal_sleep", "22:00")
                putBoolean("onboarding_complete", false)
                putString("last_daily_reset_ymd", TimeFormatters.todayYmd())
                apply()
            }
        }
    }

    fun getPrefString(key: String, default: String): String = prefs.getString(key, default) ?: default
    fun getPrefInt(key: String, default: Int): Int = prefs.getInt(key, default)
    fun getPrefBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)

    fun editPrefs(action: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs.edit()
        action(editor)
        editor.apply()
    }

    fun getThemeMode(): MemoCareThemeMode {
        val saved = prefs.getString("theme_mode", null)
        val legacyHc = prefs.getBoolean("contrast_mode", false)
        return MemoCareThemeMode.fromPref(saved, legacyHc)
    }

    fun isPausedForToday(): Boolean {
        val pausedDate = getPrefString("paused_for_date_ymd", "")
        return pausedDate == TimeFormatters.todayYmd()
    }

    suspend fun setPausedForToday(paused: Boolean) {
        if (paused) {
            editPrefs { putString("paused_for_date_ymd", TimeFormatters.todayYmd()) }
            val all = reminderDao.getAllRemindersList()
            all.forEach { AlarmHelper.cancelReminderAlarm(context, it.id) }
        } else {
            editPrefs { remove("paused_for_date_ymd") }
            rescheduleAllActiveAlarms()
        }
        bgScope.launch {
            syncManager.pushLiveSnapshot()
            syncPatientMealAndPauseToCircle(paused)
        }
    }

    private suspend fun syncPatientMealAndPauseToCircle(paused: Boolean) {
        val uid = firestoreRepo.currentUserIdOrNull() ?: return
        val (bh, bm) = parseHourMin(getPrefString("meal_breakfast", "08:00"), 8, 0)
        val (lh, lm) = parseHourMin(getPrefString("meal_lunch", "13:00"), 13, 0)
        val (dh, dm) = parseHourMin(getPrefString("meal_dinner", "20:00"), 20, 0)
        firestoreRepo.updateCircleMealTimesAndPause(uid, paused, bh, bm, lh, lm, dh, dm)
    }

    private fun parseHourMin(time24: String, defH: Int, defM: Int): Pair<Int, Int> {
        val parts = time24.split(":")
        return if (parts.size == 2) {
            (parts[0].toIntOrNull() ?: defH) to (parts[1].toIntOrNull() ?: defM)
        } else {
            defH to defM
        }
    }

    fun getTodayRoutineShiftTime(anchorEvent: String): String? {
        val date = getPrefString("today_shift_date_$anchorEvent", "")
        if (date != TimeFormatters.todayYmd()) return null
        return prefs.getString("today_shift_time_$anchorEvent", null)
    }

    fun getAllTodayShifts(): Map<String, String> {
        val anchors = listOf("WakeUp", "Breakfast", "Lunch", "Dinner", "Sleep")
        val map = mutableMapOf<String, String>()
        anchors.forEach { anchor ->
            getTodayRoutineShiftTime(anchor)?.let { map[anchor] = it }
        }
        return map
    }

    /**
     * Automatically resets yesterday's completion/skip states, clears yesterday's Pause Today and meal shifts,
     * reschedules active alarms for the new day, and flushes any queued caregiver alert emails.
     */
    suspend fun performDailyResetIfNeeded() {
        val today = TimeFormatters.todayYmd()
        val lastReset = getPrefString("last_daily_reset_ymd", "")

        if (lastReset != today) {
            Log.d(TAG, "Performing daily reset for $today (previous: $lastReset)")
            editPrefs {
                putString("last_daily_reset_ymd", today)
                remove("paused_for_date_ymd")
                listOf("WakeUp", "Breakfast", "Lunch", "Dinner", "Sleep").forEach { anchor ->
                    remove("today_shift_date_$anchor")
                    remove("today_shift_time_$anchor")
                }
            }

            val all = reminderDao.getAllRemindersList()
            for (rem in all) {
                val resetRem = if (rem.isChainStart) {
                    calculateSingleScheduledTime(
                        rem.copy(lastAction = null, lastActionTime = null)
                    )
                } else {
                    // Dependent child steps wait for their parent each new day
                    rem.copy(
                        scheduledTime = null,
                        lastAction = null,
                        lastActionTime = null
                    )
                }
                reminderDao.updateReminder(resetRem)
                if (resetRem.isActive && resetRem.isChainStart) {
                    AlarmHelper.scheduleReminderAlarm(context, resetRem)
                } else {
                    AlarmHelper.cancelReminderAlarm(context, resetRem.id)
                }
            }
        }

        // Refresh Care Circle cloud snapshot & heartbeat on daily check
        bgScope.launch {
            syncManager.pushLiveSnapshot()
            firestoreRepo.updatePatientHeartbeat()
        }
    }

    suspend fun getReminderById(id: Int): Reminder? = reminderDao.getReminderById(id)
    suspend fun getChildrenReminders(parentId: Int): List<Reminder> = reminderDao.getChildrenReminders(parentId)
    suspend fun getAllRemindersList(): List<Reminder> = reminderDao.getAllRemindersList()

    suspend fun insertReminder(reminder: Reminder): Long {
        val id = reminderDao.insertReminder(reminder)
        val saved = reminderDao.getReminderById(id.toInt()) ?: return id
        val prepared = if (saved.isChainStart) {
            calculateSingleScheduledTime(saved)
        } else {
            // If parent is already DONE today, activate child immediately relative to parent's completion time
            val parent = saved.parentId?.let { reminderDao.getReminderById(it) }
            if (parent != null && parent.lastAction == "DONE" && parent.lastActionTime != null) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = parent.lastActionTime!!
                    add(Calendar.MINUTE, saved.offsetMinutes)
                }
                val timeStr = String.format(
                    Locale.US, "%02d:%02d",
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
                saved.copy(scheduledTime = timeStr)
            } else {
                saved.copy(scheduledTime = null)
            }
        }
        reminderDao.updateReminder(prepared)
        if (prepared.isActive && !prepared.scheduledTime.isNullOrBlank() && !isPausedForToday()) {
            AlarmHelper.scheduleReminderAlarm(context, prepared)
        }
        bgScope.launch { syncManager.pushReminder(prepared) }
        return id
    }

    suspend fun updateReminder(reminder: Reminder) {
        val stamped = reminder.copy(
            updatedByRole = "patient",
            updatedByName = getPrefString("user_name", ""),
            scheduleUpdatedAt = System.currentTimeMillis()
        )
        val calculated = if (stamped.isChainStart) {
            calculateSingleScheduledTime(stamped)
        } else {
            stamped
        }
        reminderDao.updateReminder(calculated)
        if (calculated.isActive && !calculated.scheduledTime.isNullOrBlank() && calculated.lastAction == null && !isPausedForToday()) {
            AlarmHelper.scheduleReminderAlarm(context, calculated)
        } else if (!calculated.isActive) {
            AlarmHelper.cancelReminderAlarm(context, calculated.id)
        }
        bgScope.launch { syncManager.pushReminder(calculated) }
    }

    suspend fun toggleReminderActive(reminderId: Int, active: Boolean) {
        val rem = reminderDao.getReminderById(reminderId) ?: return
        val updated = rem.copy(
            isActive = active,
            updatedByRole = "patient",
            updatedByName = getPrefString("user_name", ""),
            scheduleUpdatedAt = System.currentTimeMillis()
        )
        reminderDao.updateReminder(updated)
        if (active && !isPausedForToday() && updated.lastAction == null && !updated.scheduledTime.isNullOrBlank()) {
            AlarmHelper.scheduleReminderAlarm(context, updated)
        } else {
            AlarmHelper.cancelReminderAlarm(context, updated.id)
        }
        bgScope.launch { syncManager.pushReminder(updated) }
    }

    suspend fun deleteReminderSafely(reminderId: Int, deleteChildren: Boolean) {
        val target = reminderDao.getReminderById(reminderId)
        val directChildren = reminderDao.getChildrenReminders(reminderId)
        val deletedSyncIds = mutableListOf<String>()
        if (target != null) deletedSyncIds.add(target.syncId)

        if (deleteChildren) {
            val allDescendants = collectDescendants(reminderId)
            allDescendants.forEach { child ->
                deletedSyncIds.add(child.syncId)
                AlarmHelper.cancelReminderAlarm(context, child.id)
                reminderDao.deleteReminderById(child.id)
            }
        } else {
            // Promote direct children to standalone reminders so chains never become orphaned
            directChildren.forEach { child ->
                val promoted = calculateSingleScheduledTime(
                    child.copy(
                        parentId = null,
                        isChainStart = true,
                        anchorEvent = if (child.anchorEvent == "None") "None" else child.anchorEvent,
                        anchorTime = child.scheduledTime ?: child.anchorTime,
                        scheduleUpdatedAt = System.currentTimeMillis()
                    )
                )
                reminderDao.updateReminder(promoted)
                if (promoted.isActive && !isPausedForToday()) {
                    AlarmHelper.scheduleReminderAlarm(context, promoted)
                }
                bgScope.launch { syncManager.pushReminder(promoted) }
            }
        }
        AlarmHelper.cancelReminderAlarm(context, reminderId)
        reminderDao.deleteReminderById(reminderId)
        bgScope.launch {
            deletedSyncIds.forEach { syncManager.deleteReminder(it) }
        }
    }

    suspend fun deleteReminderById(id: Int) = deleteReminderSafely(id, deleteChildren = false)

    suspend fun clearLogs() {
        reminderDao.clearAllLogs()
    }

    /**
     * Records DONE, SNOOZED, SKIPPED, or MISSED with strict deduplication, recursive chain handling,
     * Undo support, and silent background caregiver email alerts on SKIPPED / MISSED.
     */
    suspend fun confirmReminder(
        reminderId: Int,
        action: String,
        reasonNote: String = ""
    ): UndoSnapshot? {
        val reminder = reminderDao.getReminderById(reminderId) ?: return null
        val now = System.currentTimeMillis()

        // Deduplication guard: prevent duplicate log entries within 15 seconds for the same action,
        // or double-logging terminal actions (DONE/SKIPPED/MISSED) if already completed today.
        val latestLog = reminderDao.getLatestLogForReminder(reminderId)
        if (latestLog != null && latestLog.action == action && (now - latestLog.actionedAt) < 15_000L) {
            Log.d(TAG, "Ignoring duplicate $action for reminder $reminderId within 15s")
            return null
        }
        if (action in listOf("DONE", "SKIPPED", "MISSED") &&
            reminder.lastAction == action &&
            reminder.lastActionTime != null &&
            isSameDay(reminder.lastActionTime!!, now)
        ) {
            Log.d(TAG, "Reminder $reminderId already marked $action today; skipping duplicate.")
            return null
        }

        val previousDescendants = collectDescendants(reminderId)
        val combinedNote = when {
            reasonNote.isNotBlank() -> reasonNote.trim()
            else -> reminder.notes
        }

        val log = ConfirmationLog(
            reminderId = reminder.id,
            reminderName = reminder.name,
            reminderType = reminder.type,
            scheduledAt = scheduledMillisForToday(reminder.scheduledTime) ?: now,
            action = action,
            actionedAt = now,
            notes = combinedNote
        )
        val logId = reminderDao.insertConfirmationLog(log)

        if (action == "SNOOZED") {
            val snoozeMinutes = getPrefInt("snooze_duration", 10)
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, snoozeMinutes) }
            val snoozeTime = String.format(
                Locale.US, "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE)
            )
            val snoozedReminder = reminder.copy(
                scheduledTime = snoozeTime,
                lastAction = "SNOOZED",
                lastActionTime = now
            )
            reminderDao.updateReminder(snoozedReminder)
            if (!isPausedForToday()) {
                AlarmHelper.scheduleReminderAlarm(context, snoozedReminder, forceTodayIfFuture = true)
            }
            return UndoSnapshot(
                logId = logId,
                previousReminder = reminder,
                previousDescendants = emptyList(),
                actionLabel = "Snoozed ${reminder.name} for $snoozeMinutes min"
            )
        }

        // Terminal action for today (DONE, SKIPPED, or MISSED)
        AlarmHelper.cancelReminderAlarm(context, reminder.id)
        val updatedReminder = reminder.copy(
            lastAction = action,
            lastActionTime = now
        )
        reminderDao.updateReminder(updatedReminder)

        // Re-schedule tomorrow's occurrence for independent chain-start reminders
        if (updatedReminder.isChainStart && updatedReminder.isActive) {
            val baseForTomorrow = calculateSingleScheduledTime(updatedReminder, ignoreTodayShift = true)
            AlarmHelper.scheduleReminderAlarm(context, baseForTomorrow, scheduleNextDay = true)
        }

        val directChildren = reminderDao.getChildrenReminders(reminderId)
        if (action == "DONE") {
            for (child in directChildren) {
                if (!child.isActive) continue
                val cal = Calendar.getInstance().apply {
                    add(Calendar.MINUTE, child.offsetMinutes.coerceAtLeast(1))
                }
                val targetTime = String.format(
                    Locale.US, "%02d:%02d",
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
                val activatedChild = child.copy(
                    scheduledTime = targetTime,
                    lastAction = null,
                    lastActionTime = null
                )
                reminderDao.updateReminder(activatedChild)
                if (!isPausedForToday()) {
                    AlarmHelper.scheduleReminderAlarm(context, activatedChild, forceTodayIfFuture = true)
                }
            }
        } else if (action == "SKIPPED" || action == "MISSED") {
            // Pause all recursive descendants with PAUSED_BY_PARENT so user can still choose "Run Anyway"
            for (desc in previousDescendants) {
                val pausedDesc = desc.copy(
                    scheduledTime = null,
                    lastAction = "PAUSED_BY_PARENT",
                    lastActionTime = now
                )
                reminderDao.updateReminder(pausedDesc)
                AlarmHelper.cancelReminderAlarm(context, desc.id)
            }
        }

        // Sync log, daily status, live snapshot, and (on SKIPPED/MISSED only) Caregiver Alert to Firestore
        val scheduledAtMillis = scheduledMillisForToday(reminder.scheduledTime) ?: now
        bgScope.launch {
            syncManager.publishConfirmationAndAlert(
                reminder = updatedReminder,
                action = action,
                reasonNote = reasonNote.trim(),
                actionedAtMillis = now,
                scheduledAtMillis = scheduledAtMillis
            )
        }

        val label = when (action) {
            "DONE" -> "Marked ${reminder.name} done"
            "SKIPPED" -> "Skipped ${reminder.name}"
            "MISSED" -> "Logged ${reminder.name} as missed"
            else -> "Updated ${reminder.name}"
        }

        return UndoSnapshot(
            logId = logId,
            previousReminder = reminder,
            previousDescendants = previousDescendants,
            actionLabel = label
        )
    }

    suspend fun undoAction(snapshot: UndoSnapshot) {
        reminderDao.deleteLogById(snapshot.logId.toInt())
        reminderDao.updateReminder(snapshot.previousReminder)
        if (snapshot.previousReminder.isActive &&
            snapshot.previousReminder.lastAction == null &&
            !snapshot.previousReminder.scheduledTime.isNullOrBlank() &&
            !isPausedForToday()
        ) {
            AlarmHelper.scheduleReminderAlarm(context, snapshot.previousReminder)
        } else {
            AlarmHelper.cancelReminderAlarm(context, snapshot.previousReminder.id)
        }

        for (prevChild in snapshot.previousDescendants) {
            reminderDao.updateReminder(prevChild)
            if (prevChild.isActive &&
                prevChild.lastAction == null &&
                !prevChild.scheduledTime.isNullOrBlank() &&
                !isPausedForToday()
            ) {
                AlarmHelper.scheduleReminderAlarm(context, prevChild)
            } else {
                AlarmHelper.cancelReminderAlarm(context, prevChild.id)
            }
        }
    }

    /** Allows running a child step whose parent was skipped ("Run Anyway"). */
    suspend fun overridePausedChild(reminderId: Int) {
        val child = reminderDao.getReminderById(reminderId) ?: return
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 1) }
        val soonTime = String.format(
            Locale.US, "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
        val restored = child.copy(
            scheduledTime = soonTime,
            isActive = true,
            lastAction = null,
            lastActionTime = null
        )
        reminderDao.updateReminder(restored)
        if (!isPausedForToday()) {
            AlarmHelper.scheduleReminderAlarm(context, restored, forceTodayIfFuture = true)
        }
    }

    /**
     * Shifts all pending reminders anchored to [anchorEvent] for TODAY ONLY relative to right now.
     */
    suspend fun triggerRoutineAnchorNow(anchorEvent: String): RoutineShiftSnapshot {
        val nowCal = Calendar.getInstance()
        val nowTimeStr = String.format(
            Locale.US, "%02d:%02d",
            nowCal.get(Calendar.HOUR_OF_DAY),
            nowCal.get(Calendar.MINUTE)
        )
        val prevShift = getTodayRoutineShiftTime(anchorEvent)
        editPrefs {
            putString("today_shift_date_$anchorEvent", TimeFormatters.todayYmd())
            putString("today_shift_time_$anchorEvent", nowTimeStr)
        }

        val all = reminderDao.getAllRemindersList()
        val affected = all.filter {
            it.isChainStart && it.isActive && it.anchorEvent == anchorEvent && it.lastAction == null
        }

        for (rem in affected) {
            val shifted = calculateSingleScheduledTime(rem)
            reminderDao.updateReminder(shifted)
            if (!isPausedForToday() && !shifted.scheduledTime.isNullOrBlank()) {
                AlarmHelper.scheduleReminderAlarm(context, shifted, forceTodayIfFuture = true)
            }
        }

        return RoutineShiftSnapshot(
            anchorEvent = anchorEvent,
            previousShiftTime = prevShift,
            previousReminders = affected
        )
    }

    suspend fun undoRoutineShift(snapshot: RoutineShiftSnapshot) {
        editPrefs {
            if (snapshot.previousShiftTime == null) {
                remove("today_shift_date_${snapshot.anchorEvent}")
                remove("today_shift_time_${snapshot.anchorEvent}")
            } else {
                putString("today_shift_date_${snapshot.anchorEvent}", TimeFormatters.todayYmd())
                putString("today_shift_time_${snapshot.anchorEvent}", snapshot.previousShiftTime)
            }
        }
        for (prev in snapshot.previousReminders) {
            reminderDao.updateReminder(prev)
            if (prev.isActive && prev.lastAction == null && !prev.scheduledTime.isNullOrBlank() && !isPausedForToday()) {
                AlarmHelper.scheduleReminderAlarm(context, prev)
            }
        }
    }

    suspend fun resetRoutineShift(anchorEvent: String) {
        editPrefs {
            remove("today_shift_date_$anchorEvent")
            remove("today_shift_time_$anchorEvent")
        }
        val all = reminderDao.getAllRemindersList()
        all.filter { it.isChainStart && it.anchorEvent == anchorEvent && it.lastAction == null }.forEach { rem ->
            val recalculated = calculateSingleScheduledTime(rem)
            reminderDao.updateReminder(recalculated)
            if (recalculated.isActive && !isPausedForToday()) {
                AlarmHelper.scheduleReminderAlarm(context, recalculated)
            }
        }
    }

    suspend fun recalculateAllScheduledTimes() {
        val list = reminderDao.getAllRemindersList()
        val paused = isPausedForToday()
        for (rem in list) {
            val updated = if (rem.isChainStart) calculateSingleScheduledTime(rem) else rem
            reminderDao.updateReminder(updated)
            if (!paused && updated.isActive && updated.lastAction == null && !updated.scheduledTime.isNullOrBlank()) {
                AlarmHelper.scheduleReminderAlarm(context, updated)
            } else if (!updated.isActive || paused) {
                AlarmHelper.cancelReminderAlarm(context, updated.id)
            }
        }
    }

    suspend fun rescheduleAllActiveAlarms() {
        if (isPausedForToday()) return
        val list = reminderDao.getAllRemindersList()
        for (rem in list) {
            if (rem.isActive && rem.lastAction == null && !rem.scheduledTime.isNullOrBlank()) {
                AlarmHelper.scheduleReminderAlarm(context, rem)
            } else if (rem.isActive && rem.isChainStart && rem.lastAction in listOf("DONE", "SKIPPED", "MISSED")) {
                val base = calculateSingleScheduledTime(rem, ignoreTodayShift = true)
                AlarmHelper.scheduleReminderAlarm(context, base, scheduleNextDay = true)
            }
        }
    }

    suspend fun syncMealTimesToCircle() {
        syncPatientMealAndPauseToCircle(isPausedForToday())
    }

    private suspend fun collectDescendants(parentId: Int): List<Reminder> {
        val result = mutableListOf<Reminder>()
        val queue = ArrayDeque<Int>()
        queue.add(parentId)
        val visited = mutableSetOf(parentId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val children = reminderDao.getChildrenReminders(current)
            for (child in children) {
                if (visited.add(child.id)) {
                    result.add(child)
                    queue.add(child.id)
                }
            }
        }
        return result
    }

    fun calculateSingleScheduledTime(
        reminder: Reminder,
        ignoreTodayShift: Boolean = false
    ): Reminder {
        if (!reminder.isChainStart) return reminder
        if (reminder.anchorEvent == "None") {
            return reminder.copy(scheduledTime = reminder.anchorTime)
        }

        val todayShift = if (!ignoreTodayShift) getTodayRoutineShiftTime(reminder.anchorEvent) else null
        val anchorBaseTime = todayShift ?: when (reminder.anchorEvent) {
            "WakeUp" -> getPrefString("meal_wakeup", "07:00")
            "Breakfast" -> getPrefString("meal_breakfast", "08:00")
            "Lunch" -> getPrefString("meal_lunch", "13:00")
            "Dinner" -> getPrefString("meal_dinner", "20:00")
            "Sleep" -> getPrefString("meal_sleep", "22:00")
            else -> reminder.anchorTime
        }

        val parts = anchorBaseTime.split(":")
        if (parts.size != 2) return reminder.copy(scheduledTime = reminder.anchorTime)

        val hour = parts[0].toIntOrNull() ?: 8
        val minute = parts[1].toIntOrNull() ?: 0

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }

        val offset = reminder.offsetMinutes
        when (reminder.direction) {
            "Before" -> cal.add(Calendar.MINUTE, -offset)
            "After" -> cal.add(Calendar.MINUTE, offset)
        }

        val targetTime = String.format(
            Locale.US, "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
        return reminder.copy(scheduledTime = targetTime)
    }

    private fun scheduledMillisForToday(time24: String?): Long? {
        if (time24.isNullOrBlank()) return null
        val parts = time24.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun isSameDay(t1: Long, t2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * Independently installs one Care Pack even if other reminders already exist.
     * Skips duplicate reminder names and preserves multi-step parent->child links.
     * Returns the number of new reminders added.
     */
    suspend fun installCarePack(packId: String): Int {
        val existingByName = reminderDao.getAllRemindersList()
            .associateBy { it.name.trim().lowercase(Locale.ROOT) }
        var addedCount = 0

        suspend fun ensureReminder(reminder: Reminder): Int {
            val key = reminder.name.trim().lowercase(Locale.ROOT)
            val existing = existingByName[key]
            if (existing != null) return existing.id
            val insertedId = insertReminder(reminder).toInt()
            addedCount++
            return insertedId
        }

        when (packId) {
            PACK_DIABETIC -> {
                ensureReminder(
                    Reminder(
                        name = "Morning Blood Sugar Check",
                        type = "Medical",
                        anchorEvent = "WakeUp",
                        direction = "Fixed",
                        offsetMinutes = 0,
                        notes = "Check fasting glucose before breakfast.",
                        isChainStart = true
                    )
                )
                val metforminId = ensureReminder(
                    Reminder(
                        name = "Metformin 500mg",
                        type = "Medical",
                        anchorEvent = "Breakfast",
                        direction = "Before",
                        offsetMinutes = 15,
                        notes = "Take 15 min before breakfast with water.",
                        isChainStart = true
                    )
                )
                ensureReminder(
                    Reminder(
                        name = "Insulin Dose",
                        type = "Medical",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 30,
                        notes = "Take after completing Metformin & breakfast.",
                        parentId = metforminId,
                        isChainStart = false
                    )
                )
                ensureReminder(
                    Reminder(
                        name = "Evening Glucose Check",
                        type = "Medical",
                        anchorEvent = "Dinner",
                        direction = "Before",
                        offsetMinutes = 10,
                        notes = "Check blood sugar before dinner.",
                        isChainStart = true
                    )
                )
            }

            PACK_BP -> {
                ensureReminder(
                    Reminder(
                        name = "Morning BP Pill",
                        type = "Medical",
                        anchorEvent = "WakeUp",
                        direction = "After",
                        offsetMinutes = 10,
                        notes = "Take with a full glass of water.",
                        isChainStart = true
                    )
                )
                val eveningBpId = ensureReminder(
                    Reminder(
                        name = "Evening BP Pill",
                        type = "Medical",
                        anchorEvent = "Dinner",
                        direction = "After",
                        offsetMinutes = 20,
                        notes = "Take 20 min after dinner.",
                        isChainStart = true
                    )
                )
                ensureReminder(
                    Reminder(
                        name = "Blood Pressure Check",
                        type = "Medical",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 40,
                        notes = "Sit calmly for 2 minutes, then record reading.",
                        parentId = eveningBpId,
                        isChainStart = false
                    )
                )
            }

            PACK_SCHOOL -> {
                val wakeId = ensureReminder(
                    Reminder(
                        name = "Morning Wake Up",
                        type = "Kids",
                        anchorEvent = "WakeUp",
                        direction = "Fixed",
                        offsetMinutes = 0,
                        notes = "Stretch and drink a glass of warm water.",
                        isChainStart = true
                    )
                )
                val brushId = ensureReminder(
                    Reminder(
                        name = "Brush Teeth",
                        type = "Kids",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 10,
                        notes = "2 minutes thorough brushing.",
                        parentId = wakeId,
                        isChainStart = false
                    )
                )
                val breakfastId = ensureReminder(
                    Reminder(
                        name = "Eat Breakfast",
                        type = "Kids",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 15,
                        notes = "Healthy breakfast before school.",
                        parentId = brushId,
                        isChainStart = false
                    )
                )
                ensureReminder(
                    Reminder(
                        name = "Multivitamin Drop",
                        type = "Kids",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 5,
                        notes = "Take right after eating breakfast.",
                        parentId = breakfastId,
                        isChainStart = false
                    )
                )
                ensureReminder(
                    Reminder(
                        name = "Leave for School Bus",
                        type = "Kids",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 25,
                        notes = "Check school bag and water bottle.",
                        parentId = breakfastId,
                        isChainStart = false
                    )
                )
            }

            PACK_HYDRATION -> {
                val slots = listOf(
                    "08:30" to "Morning Glass of Water",
                    "11:00" to "Mid-Morning Water",
                    "14:30" to "Afternoon Water",
                    "17:30" to "Evening Water"
                )
                slots.forEach { (time, title) ->
                    ensureReminder(
                        Reminder(
                            name = title,
                            type = "Hydration",
                            anchorEvent = "None",
                            anchorTime = time,
                            direction = "Fixed",
                            notes = "Drink one full glass of water.",
                            isChainStart = true
                        )
                    )
                }
            }

            SCENARIO_THYROID -> {
                val thyroidId = ensureReminder(
                    Reminder(
                        name = "Thyroid Pill",
                        type = "Medical",
                        anchorEvent = "WakeUp",
                        direction = "Fixed",
                        offsetMinutes = 0,
                        notes = "Take on an empty stomach with plain water.",
                        isChainStart = true
                    )
                )
                ensureReminder(
                    Reminder(
                        name = "Safe to Eat Breakfast",
                        type = "Meal",
                        anchorEvent = "None",
                        direction = "After",
                        offsetMinutes = 45,
                        notes = "45 minutes have passed since Thyroid Pill.",
                        parentId = thyroidId,
                        isChainStart = false
                    )
                )
            }
        }

        recalculateAllScheduledTimes()
        return addedCount
    }

    companion object {
        private const val TAG = "ReminderRepository"
        const val PACK_DIABETIC = "diabetic"
        const val PACK_BP = "bp"
        const val PACK_SCHOOL = "school"
        const val PACK_HYDRATION = "hydration"
        const val SCENARIO_THYROID = "thyroid_example"
    }
}
