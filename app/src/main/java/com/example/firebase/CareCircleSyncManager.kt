package com.example.firebase

import android.content.Context
import android.util.Log
import com.example.data.Reminder
import com.example.data.ReminderDao
import com.example.receiver.AlarmHelper
import com.example.util.TimeFormatters
import kotlinx.coroutines.CancellationException
import java.util.Locale

/**
 * Conflict-safe two-way sync bridge between Patient Room storage and Care Circle Firestore.
 * Schedule fields merge by latest `scheduleUpdatedAt`; daily completion status is owned by Patient.
 */
class CareCircleSyncManager(
    private val context: Context,
    private val reminderDao: ReminderDao,
    private val firestoreRepo: CareCircleFirestoreRepository
) {
    private val prefs = context.getSharedPreferences("memocare_prefs", Context.MODE_PRIVATE)

    suspend fun pushReminder(reminder: Reminder) {
        val uid = firestoreRepo.currentUserIdOrNull() ?: return
        try {
            val all = reminderDao.getAllRemindersList()
            val byId = all.associateBy { it.id }
            val memberUids = firestoreRepo.getMemberUidsForPatientCircle().ifEmpty { listOf(uid) }
            val patientName = prefs.getString("user_name", "").orEmpty().ifBlank { firestoreRepo.currentDisplayName() }
            val synced = reminder.toSyncedReminder(uid, memberUids, byId, patientName)
            firestoreRepo.upsertReminderFromPatient(synced)
            pushLiveSnapshot()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to push reminder ${reminder.syncId}", e)
        }
    }

    suspend fun deleteReminder(syncId: String) {
        val uid = firestoreRepo.currentUserIdOrNull() ?: return
        try {
            firestoreRepo.deleteReminderDoc(uid, syncId)
            pushLiveSnapshot()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete synced reminder $syncId", e)
        }
    }

    suspend fun publishConfirmationAndAlert(
        reminder: Reminder,
        action: String,
        reasonNote: String,
        actionedAtMillis: Long,
        scheduledAtMillis: Long
    ) {
        val uid = firestoreRepo.currentUserIdOrNull() ?: return
        try {
            val memberUids = firestoreRepo.getMemberUidsForPatientCircle().ifEmpty { listOf(uid) }
            val patientName = prefs.getString("user_name", "").orEmpty().ifBlank { firestoreRepo.currentDisplayName() }

            // 1. Push adherence log
            firestoreRepo.publishLog(
                SyncedLog(
                    circleId = uid,
                    memberUids = memberUids,
                    reminderSyncId = reminder.syncId,
                    reminderTitle = reminder.name,
                    category = reminder.type,
                    action = action,
                    skipReason = reasonNote,
                    actionedAtMillis = actionedAtMillis,
                    scheduledAtMillis = scheduledAtMillis
                )
            )

            // 2. Push updated reminder completion state
            val all = reminderDao.getAllRemindersList()
            val byId = all.associateBy { it.id }
            val synced = reminder.toSyncedReminder(uid, memberUids, byId, patientName)
            firestoreRepo.upsertReminderFromPatient(synced)

            // 3. Low-fatigue policy: emit Caregiver Alert ONLY on SKIPPED or MISSED
            if (action == CareCircleConstants.ALERT_SKIPPED || action == CareCircleConstants.ALERT_MISSED) {
                firestoreRepo.publishAlert(
                    CaregiverAlert(
                        circleId = uid,
                        memberUids = memberUids,
                        reminderSyncId = reminder.syncId,
                        reminderTitle = reminder.name,
                        category = reminder.type,
                        alertType = action,
                        skipReason = reasonNote,
                        patientName = patientName,
                        acknowledged = false,
                        occurredAtMillis = actionedAtMillis
                    )
                )
            }

            // 4. Refresh single-doc live snapshot + heartbeat
            pushLiveSnapshot()
            firestoreRepo.updatePatientHeartbeat()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to publish action $action to Care Circle", e)
        }
    }

    suspend fun pushAllLocalRemindersAndLiveSnapshot() {
        val uid = firestoreRepo.currentUserIdOrNull() ?: return
        try {
            val all = reminderDao.getAllRemindersList()
            val byId = all.associateBy { it.id }
            val memberUids = firestoreRepo.getMemberUidsForPatientCircle().ifEmpty { listOf(uid) }
            val patientName = prefs.getString("user_name", "").orEmpty().ifBlank { firestoreRepo.currentDisplayName() }
            for (rem in all) {
                firestoreRepo.upsertReminderFromPatient(rem.toSyncedReminder(uid, memberUids, byId, patientName))
            }
            pushLiveSnapshot()
            firestoreRepo.updatePatientHeartbeat()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Full Care Circle push failed", e)
        }
    }

    suspend fun pushLiveSnapshot() {
        val uid = firestoreRepo.currentUserIdOrNull() ?: return
        try {
            val all = reminderDao.getAllRemindersList()
            val active = all.filter { it.isActive }
            val done = active.count { it.lastAction == "DONE" }
            val skipped = active.count { it.lastAction == "SKIPPED" }
            val missed = active.count { it.lastAction == "MISSED" }
            val adherence = if (active.isEmpty()) 100 else ((done * 100) / active.size).coerceIn(0, 100)
            val paused = prefs.getString("paused_for_date_ymd", "") == TimeFormatters.todayYmd()
            val patientName = prefs.getString("user_name", "").orEmpty().ifBlank { firestoreRepo.currentDisplayName() }

            val pending = active
                .filter { it.lastAction == null || it.lastAction == "SNOOZED" }
                .sortedBy { it.scheduledTime ?: "99:99" }
            val next = pending.firstOrNull()

            val items = active.sortedBy { it.scheduledTime ?: "99:99" }.take(60).map { rem ->
                val timeLabel = rem.scheduledTime?.let { TimeFormatters.formatTime12Hour(it) }
                    ?: if (!rem.isChainStart) "+${rem.offsetMinutes}m after step" else TimeFormatters.formatTime12Hour(rem.anchorTime)
                LiveSummaryItem(
                    syncId = rem.syncId,
                    title = rem.name,
                    category = rem.type,
                    timeLabel = timeLabel,
                    status = rem.lastAction ?: "UPCOMING",
                    updatedByName = if (rem.updatedByRole == "caregiver") rem.updatedByName else ""
                ).toMap()
            }

            firestoreRepo.publishLiveSync(
                LiveSyncSnapshot(
                    circleId = uid,
                    patientUid = uid,
                    patientName = patientName,
                    todayDateYmd = TimeFormatters.todayYmd(),
                    totalActiveCount = active.size,
                    doneTodayCount = done,
                    skippedTodayCount = skipped,
                    missedTodayCount = missed,
                    adherencePercent = adherence,
                    remindersPaused = paused,
                    nextReminderTitle = next?.name.orEmpty(),
                    nextReminderTimeLabel = next?.scheduledTime?.let { TimeFormatters.formatTime12Hour(it) }.orEmpty(),
                    summaryItems = items
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Live snapshot push failed", e)
        }
    }

    /**
     * Reconciles caregiver remote edits from Firestore into local Patient Room DB without
     * overwriting Patient's daily completion state (`lastAction`, `lastActionTime`).
     */
    suspend fun applyRemoteRemindersToLocal(
        remoteReminders: List<SyncedReminder>,
        recalculateTime: (Reminder) -> Reminder,
        isPausedToday: () -> Boolean
    ) {
        if (remoteReminders.isEmpty()) return
        val anchorsFirst = remoteReminders.sortedByDescending { it.anchor }
        var anyChanged = false

        for (remote in anchorsFirst) {
            if (remote.syncId.isBlank()) continue
            val local = reminderDao.getReminderBySyncId(remote.syncId)

            if (remote.deleted) {
                if (local != null) {
                    AlarmHelper.cancelReminderAlarm(context, local.id)
                    reminderDao.deleteReminderById(local.id)
                    anyChanged = true
                }
                continue
            }

            val (anchorEvent, direction, repeatDays) = CareCircleConstants.decodeAnchorType(remote.anchorType)
            val resolvedParentId = if (!remote.anchor && remote.parentSyncId.isNotBlank()) {
                reminderDao.getReminderBySyncId(remote.parentSyncId)?.id
            } else {
                null
            }

            if (local == null) {
                // Only insert remotely added items created by a caregiver (or cloud backup restore)
                val newRem = Reminder(
                    syncId = remote.syncId,
                    name = remote.title.ifBlank { "Routine Step" },
                    type = remote.category.ifBlank { "Medical" },
                    anchorEvent = anchorEvent,
                    anchorTime = remote.anchorTime.ifBlank { "08:00" },
                    offsetMinutes = remote.delayMinutes,
                    direction = direction,
                    notes = remote.dosageOrNote,
                    parentId = resolvedParentId,
                    isChainStart = remote.anchor || resolvedParentId == null,
                    repeatDays = repeatDays,
                    isActive = remote.active,
                    lastAction = remote.lastAction.takeIf { it.isNotBlank() && remote.lastActionDateYmd == TimeFormatters.todayYmd() },
                    lastActionTime = remote.lastActionTime.takeIf { it > 0L && remote.lastActionDateYmd == TimeFormatters.todayYmd() },
                    updatedByName = remote.updatedByName,
                    updatedByRole = remote.updatedByRole,
                    scheduleUpdatedAt = remote.scheduleUpdatedAt
                )
                val insertedId = reminderDao.insertReminder(newRem).toInt()
                val inserted = reminderDao.getReminderById(insertedId) ?: continue
                val computed = if (inserted.isChainStart) recalculateTime(inserted) else inserted
                reminderDao.updateReminder(computed)
                if (computed.isActive && !computed.scheduledTime.isNullOrBlank() && computed.lastAction == null && !isPausedToday()) {
                    AlarmHelper.scheduleReminderAlarm(context, computed)
                }
                anyChanged = true
            } else if (remote.scheduleUpdatedAt > local.scheduleUpdatedAt) {
                // Conflict-safe split merge: update schedule fields only, preserve Patient daily status!
                val merged = local.copy(
                    name = remote.title.ifBlank { local.name },
                    type = remote.category.ifBlank { local.type },
                    anchorEvent = anchorEvent,
                    anchorTime = remote.anchorTime.ifBlank { local.anchorTime },
                    offsetMinutes = remote.delayMinutes,
                    direction = direction,
                    notes = remote.dosageOrNote,
                    parentId = resolvedParentId,
                    isChainStart = remote.anchor || resolvedParentId == null,
                    repeatDays = repeatDays,
                    isActive = remote.active,
                    updatedByName = remote.updatedByName,
                    updatedByRole = remote.updatedByRole,
                    scheduleUpdatedAt = remote.scheduleUpdatedAt
                )
                val computed = if (merged.isChainStart) recalculateTime(merged) else merged
                reminderDao.updateReminder(computed)
                if (computed.isActive && !computed.scheduledTime.isNullOrBlank() && computed.lastAction == null && !isPausedToday()) {
                    AlarmHelper.scheduleReminderAlarm(context, computed)
                } else if (!computed.isActive) {
                    AlarmHelper.cancelReminderAlarm(context, computed.id)
                }
                anyChanged = true
            }
        }

        if (anyChanged) {
            pushLiveSnapshot()
        }
    }

    /**
     * Applies Care Circle shared meal times & pause flag when changed remotely by a caregiver.
     * Returns true if local prefs changed and alarms need recalculation.
     */
    fun applyRemoteCircleSettings(circle: CareCircle): Boolean {
        val newBreakfast = String.format(Locale.US, "%02d:%02d", circle.breakfastHour, circle.breakfastMinute)
        val newLunch = String.format(Locale.US, "%02d:%02d", circle.lunchHour, circle.lunchMinute)
        val newDinner = String.format(Locale.US, "%02d:%02d", circle.dinnerHour, circle.dinnerMinute)

        val curBreakfast = prefs.getString("meal_breakfast", "08:00")
        val curLunch = prefs.getString("meal_lunch", "13:00")
        val curDinner = prefs.getString("meal_dinner", "20:00")
        val curPaused = prefs.getString("paused_for_date_ymd", "") == TimeFormatters.todayYmd()

        var changed = false
        val editor = prefs.edit()
        if (curBreakfast != newBreakfast) {
            editor.putString("meal_breakfast", newBreakfast)
            changed = true
        }
        if (curLunch != newLunch) {
            editor.putString("meal_lunch", newLunch)
            changed = true
        }
        if (curDinner != newDinner) {
            editor.putString("meal_dinner", newDinner)
            changed = true
        }
        if (curPaused != circle.remindersPaused) {
            if (circle.remindersPaused) {
                editor.putString("paused_for_date_ymd", TimeFormatters.todayYmd())
            } else {
                editor.remove("paused_for_date_ymd")
            }
            changed = true
        }
        if (changed) editor.apply()
        return changed
    }

    private fun Reminder.toSyncedReminder(
        uid: String,
        memberUids: List<String>,
        byId: Map<Int, Reminder>,
        patientName: String
    ): SyncedReminder {
        val parentSyncId = parentId?.let { byId[it]?.syncId }.orEmpty()
        val safeAction = when (lastAction) {
            "DONE", "SNOOZED", "SKIPPED", "MISSED" -> lastAction.orEmpty()
            else -> ""
        }
        val actionDate = if (safeAction.isNotBlank() && lastActionTime != null) TimeFormatters.todayYmd() else ""
        val escalation = prefs.getInt("escalation_delay", 5).coerceIn(1, 180)
        return SyncedReminder(
            syncId = syncId,
            circleId = uid,
            memberUids = memberUids,
            title = name,
            category = type,
            anchor = isChainStart,
            active = isActive,
            deleted = false,
            anchorType = CareCircleConstants.encodeAnchorType(anchorEvent, direction, repeatDays),
            anchorTime = anchorTime,
            parentSyncId = parentSyncId,
            delayMinutes = offsetMinutes.coerceIn(0, 1440),
            escalationMinutes = escalation,
            dosageOrNote = notes,
            lastAction = safeAction,
            lastActionTime = lastActionTime ?: 0L,
            lastActionDateYmd = actionDate,
            scheduleUpdatedAt = scheduleUpdatedAt,
            updatedByUid = uid,
            updatedByName = updatedByName.ifBlank { patientName },
            updatedByRole = CareCircleConstants.ROLE_PATIENT
        )
    }

    companion object {
        private const val TAG = "CareCircleSyncManager"
    }
}
