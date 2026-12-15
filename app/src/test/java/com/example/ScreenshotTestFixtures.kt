package com.example

import com.example.billing.BillingEntitlementState
import com.example.billing.SubscriptionTier
import com.example.data.ConfirmationLog
import com.example.data.Reminder
import com.example.firebase.AppUpgradeConfig
import com.example.firebase.CareCircle
import com.example.firebase.CareCircleConstants
import com.example.firebase.CaregiverAlert
import com.example.firebase.CircleInvite
import com.example.firebase.DraftReminderItem
import com.example.firebase.FamilyNote
import com.example.firebase.JoinRequest
import com.example.firebase.LiveSummaryItem
import com.example.firebase.LiveSyncSnapshot
import com.example.firebase.SyncedLog
import com.example.firebase.SyncedReminder
import com.example.ui.CaregiverUiState
import com.example.ui.MemoCarePrefsState
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.TimeFormatters
import com.google.firebase.Timestamp
import java.util.Date

/**
 * Deterministic, prescription-safe (zero real drug names/doses), non-PHI demo fixtures
 * used by [MemoCareScreenshotsTest] to prefill every screen state cleanly for screenshot capture.
 */
object ScreenshotTestFixtures {

    const val DEMO_PATIENT_UID = "demo_patient_margaret"
    const val DEMO_CAREGIVER_UID = "demo_caregiver_sara"
    const val DEMO_PATIENT_NAME = "Margaret"
    const val DEMO_CAREGIVER_NAME = "Sara"
    const val DEMO_INVITE_CODE = "MC4K9P"

    private const val HOUR_MS = 60L * 60L * 1000L
    private const val DAY_MS = 24L * HOUR_MS

    fun basePrefs(
        userName: String = DEMO_PATIENT_NAME,
        isPausedToday: Boolean = false
    ): MemoCarePrefsState = MemoCarePrefsState(
        userName = userName,
        userPhone = "+1 555-014-8920",
        caregiverName = DEMO_CAREGIVER_NAME,
        themeMode = MemoCareThemeMode.WARM_LIGHT,
        textSize = "Medium",
        ttsEnabled = true,
        ttsSlowSpeed = true,
        snoozeDuration = 10,
        escalationDelay = 5,
        mealWakeup = "07:00",
        mealBreakfast = "08:00",
        mealLunch = "13:00",
        mealDinner = "19:30",
        mealSleep = "22:00",
        onboardingComplete = true,
        isPausedToday = isPausedToday
    )

    fun activePatientReminders(nowMillis: Long = System.currentTimeMillis()): List<Reminder> {
        val morningDoneAt = nowMillis - 90L * 60L * 1000L
        return listOf(
            Reminder(
                id = 1,
                syncId = "rem_morning_step",
                name = "Morning Routine Tablet",
                type = "Medical",
                anchorEvent = "WakeUp",
                anchorTime = "07:00",
                offsetMinutes = 15,
                direction = "After",
                notes = "Take with a full glass of water before breakfast.",
                parentId = null,
                isChainStart = true,
                scheduledTime = "07:15",
                isActive = true,
                lastAction = "DONE",
                lastActionTime = morningDoneAt,
                updatedByName = DEMO_CAREGIVER_NAME,
                updatedByRole = "caregiver"
            ),
            Reminder(
                id = 2,
                syncId = "rem_breakfast_followup",
                name = "After-Breakfast Supplement",
                type = "Medical",
                anchorEvent = "Breakfast",
                anchorTime = "08:00",
                offsetMinutes = 30,
                direction = "After",
                notes = "Scheduled 30 min after Morning Routine Tablet.",
                parentId = 1,
                isChainStart = false,
                scheduledTime = "08:30",
                isActive = true,
                lastAction = null,
                lastActionTime = null,
                updatedByName = DEMO_CAREGIVER_NAME,
                updatedByRole = "caregiver"
            ),
            Reminder(
                id = 3,
                syncId = "rem_midday_water",
                name = "Midday Hydration Check-In",
                type = "Hydration",
                anchorEvent = "Lunch",
                anchorTime = "13:00",
                offsetMinutes = 0,
                direction = "At",
                notes = "Drink one full glass of water with lunch.",
                parentId = null,
                isChainStart = true,
                scheduledTime = "13:00",
                isActive = true,
                lastAction = null,
                lastActionTime = null
            ),
            Reminder(
                id = 4,
                syncId = "rem_evening_check",
                name = "Evening Routine Check-In",
                type = "Medical",
                anchorEvent = "Dinner",
                anchorTime = "19:30",
                offsetMinutes = 15,
                direction = "After",
                notes = "Confirm evening step from your personal schedule.",
                parentId = null,
                isChainStart = true,
                scheduledTime = "19:45",
                isActive = true,
                lastAction = null,
                lastActionTime = null
            )
        )
    }

    fun allDonePatientReminders(nowMillis: Long = System.currentTimeMillis()): List<Reminder> =
        activePatientReminders(nowMillis).mapIndexed { index, r ->
            r.copy(
                lastAction = "DONE",
                lastActionTime = nowMillis - (4 - index) * 45L * 60L * 1000L
            )
        }

    fun patientHistoryLogs(nowMillis: Long = System.currentTimeMillis()): List<ConfirmationLog> = listOf(
        ConfirmationLog(
            id = 1,
            reminderId = 1,
            reminderName = "Morning Routine Tablet",
            reminderType = "Medical",
            scheduledAt = nowMillis - 2 * HOUR_MS,
            action = "DONE",
            actionedAt = nowMillis - 2 * HOUR_MS + 120_000L,
            notes = ""
        ),
        ConfirmationLog(
            id = 2,
            reminderId = 2,
            reminderName = "After-Breakfast Supplement",
            reminderType = "Medical",
            scheduledAt = nowMillis - 1 * HOUR_MS,
            action = "DONE",
            actionedAt = nowMillis - 1 * HOUR_MS + 180_000L,
            notes = ""
        ),
        ConfirmationLog(
            id = 3,
            reminderId = 3,
            reminderName = "Midday Hydration Check-In",
            reminderType = "Hydration",
            scheduledAt = nowMillis - DAY_MS,
            action = "DONE",
            actionedAt = nowMillis - DAY_MS + 60_000L,
            notes = ""
        ),
        ConfirmationLog(
            id = 4,
            reminderId = 4,
            reminderName = "Evening Routine Check-In",
            reminderType = "Medical",
            scheduledAt = nowMillis - DAY_MS - 3 * HOUR_MS,
            action = "SKIPPED",
            actionedAt = nowMillis - DAY_MS - 3 * HOUR_MS + 300_000L,
            notes = "Already took it earlier"
        ),
        ConfirmationLog(
            id = 5,
            reminderId = 1,
            reminderName = "Morning Routine Tablet",
            reminderType = "Medical",
            scheduledAt = nowMillis - 2 * DAY_MS,
            action = "DONE",
            actionedAt = nowMillis - 2 * DAY_MS + 90_000L,
            notes = ""
        )
    )

    fun draftReminders(): List<DraftReminderItem> = listOf(
        DraftReminderItem(
            draftId = "draft_1",
            title = "Morning Routine Tablet",
            category = "Medical",
            anchorEvent = "Breakfast",
            anchorTime = "08:00",
            direction = "Before",
            offsetMinutes = 15,
            notes = "Take with water per prescription label."
        ),
        DraftReminderItem(
            draftId = "draft_2",
            title = "Evening Routine Check-In",
            category = "Medical",
            anchorEvent = "Dinner",
            anchorTime = "19:30",
            direction = "After",
            offsetMinutes = 15,
            notes = "Take after dinner."
        ),
        DraftReminderItem(
            draftId = "draft_3",
            title = "Midday Glass of Water",
            category = "Hydration",
            anchorEvent = "Lunch",
            anchorTime = "13:00",
            direction = "At",
            offsetMinutes = 0,
            notes = "Gentle hydration reminder."
        )
    )

    fun caregiverDraftInvite(nowMillis: Long = System.currentTimeMillis()): CircleInvite = CircleInvite(
        id = DEMO_INVITE_CODE,
        code = DEMO_INVITE_CODE,
        direction = CareCircleConstants.INVITE_DIR_CAREGIVER_TO_PATIENT,
        caregiverUid = DEMO_CAREGIVER_UID,
        caregiverName = DEMO_CAREGIVER_NAME,
        patientName = DEMO_PATIENT_NAME,
        draftReminders = draftReminders().map { it.toMap() },
        active = true,
        consumed = false,
        expiresAt = Timestamp(Date(nowMillis + CareCircleConstants.INVITE_TTL_MILLIS))
    )

    fun pendingJoinRequest(nowMillis: Long = System.currentTimeMillis()): JoinRequest = JoinRequest(
        id = "cg_david_uid",
        circleId = DEMO_PATIENT_UID,
        caregiverUid = "cg_david_uid",
        caregiverName = "David (Son)",
        caregiverEmail = "david.family@example.com",
        inviteCode = DEMO_INVITE_CODE,
        status = CareCircleConstants.JOIN_STATUS_PENDING,
        createdAt = Timestamp(Date(nowMillis - 10 * 60_000L))
    )

    fun gentleFamilyNote(nowMillis: Long = System.currentTimeMillis()): FamilyNote = FamilyNote(
        id = "note_sara_1",
        circleId = DEMO_PATIENT_UID,
        memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
        senderUid = DEMO_CAREGIVER_UID,
        senderName = DEMO_CAREGIVER_NAME,
        message = "Good morning Mom! Take your time with breakfast — I'll call after lunch.",
        dismissed = false,
        sentAtMillis = nowMillis - 20 * 60_000L
    )

    fun careCircle(
        nowMillis: Long = System.currentTimeMillis(),
        lastActiveOffsetMs: Long = 12 * 60_000L,
        caregiverAlertStatus: Map<String, Map<String, Any>> = emptyMap(),
        remindersPaused: Boolean = false
    ): CareCircle = CareCircle(
        id = DEMO_PATIENT_UID,
        patientUid = DEMO_PATIENT_UID,
        patientName = DEMO_PATIENT_NAME,
        patientPhone = "+1 555-014-8920",
        inviteCode = DEMO_INVITE_CODE,
        memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
        caregiverUids = listOf(DEMO_CAREGIVER_UID),
        caregiverNames = mapOf(DEMO_CAREGIVER_UID to DEMO_CAREGIVER_NAME),
        caregiverAlertStatus = caregiverAlertStatus,
        remindersPaused = remindersPaused,
        breakfastHour = 8,
        breakfastMinute = 0,
        lunchHour = 13,
        lunchMinute = 0,
        dinnerHour = 19,
        dinnerMinute = 30,
        lastActiveAt = Timestamp(Date(nowMillis - lastActiveOffsetMs))
    )

    fun syncedReminders(nowMillis: Long = System.currentTimeMillis()): List<SyncedReminder> {
        val todayYmd = TimeFormatters.todayYmd()
        return listOf(
            SyncedReminder(
                id = "rem_morning_step",
                syncId = "rem_morning_step",
                circleId = DEMO_PATIENT_UID,
                memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
                title = "Morning Routine Tablet",
                category = "Medical",
                anchor = true,
                active = true,
                anchorType = "Breakfast|Before",
                anchorTime = "07:45",
                dosageOrNote = "With a full glass of water",
                lastAction = "DONE",
                lastActionTime = nowMillis - 90 * 60_000L,
                lastActionDateYmd = todayYmd,
                updatedByName = DEMO_CAREGIVER_NAME,
                updatedByRole = "caregiver"
            ),
            SyncedReminder(
                id = "rem_breakfast_followup",
                syncId = "rem_breakfast_followup",
                circleId = DEMO_PATIENT_UID,
                memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
                title = "After-Breakfast Supplement",
                category = "Medical",
                anchor = false,
                active = true,
                parentSyncId = "rem_morning_step",
                delayMinutes = 30,
                anchorTime = "08:30",
                dosageOrNote = "30 min after morning step",
                lastAction = "DONE",
                lastActionTime = nowMillis - 45 * 60_000L,
                lastActionDateYmd = todayYmd,
                updatedByName = DEMO_CAREGIVER_NAME,
                updatedByRole = "caregiver"
            ),
            SyncedReminder(
                id = "rem_midday_water",
                syncId = "rem_midday_water",
                circleId = DEMO_PATIENT_UID,
                memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
                title = "Midday Hydration Check-In",
                category = "Hydration",
                anchor = true,
                active = true,
                anchorType = "Lunch|At",
                anchorTime = "13:00",
                dosageOrNote = "One glass of water with lunch",
                lastAction = "",
                lastActionDateYmd = "",
                updatedByName = DEMO_PATIENT_NAME,
                updatedByRole = "patient"
            ),
            SyncedReminder(
                id = "rem_evening_check",
                syncId = "rem_evening_check",
                circleId = DEMO_PATIENT_UID,
                memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
                title = "Evening Routine Check-In",
                category = "Medical",
                anchor = true,
                active = true,
                anchorType = "Dinner|After",
                anchorTime = "19:45",
                dosageOrNote = "Take after dinner",
                lastAction = "",
                lastActionDateYmd = "",
                updatedByName = DEMO_CAREGIVER_NAME,
                updatedByRole = "caregiver"
            )
        )
    }

    fun caregiverAlerts(nowMillis: Long = System.currentTimeMillis()): List<CaregiverAlert> = listOf(
        CaregiverAlert(
            id = "alert_1",
            circleId = DEMO_PATIENT_UID,
            memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
            reminderSyncId = "rem_evening_check",
            reminderTitle = "Evening Routine Check-In",
            category = "Medical",
            alertType = CareCircleConstants.ALERT_SKIPPED,
            skipReason = "Not feeling well today",
            patientName = DEMO_PATIENT_NAME,
            acknowledged = false,
            occurredAtMillis = nowMillis - 25 * 60_000L
        ),
        CaregiverAlert(
            id = "alert_2",
            circleId = DEMO_PATIENT_UID,
            memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
            reminderSyncId = "rem_midday_water",
            reminderTitle = "Midday Hydration Check-In",
            category = "Hydration",
            alertType = CareCircleConstants.ALERT_MISSED,
            skipReason = "",
            patientName = DEMO_PATIENT_NAME,
            acknowledged = false,
            occurredAtMillis = nowMillis - 2 * HOUR_MS
        )
    )

    fun syncedLogs(nowMillis: Long = System.currentTimeMillis()): List<SyncedLog> = listOf(
        SyncedLog(
            id = "slog_1",
            circleId = DEMO_PATIENT_UID,
            memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
            reminderSyncId = "rem_morning_step",
            reminderTitle = "Morning Routine Tablet",
            category = "Medical",
            action = "DONE",
            actionedAtMillis = nowMillis - 90 * 60_000L
        ),
        SyncedLog(
            id = "slog_2",
            circleId = DEMO_PATIENT_UID,
            memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
            reminderSyncId = "rem_breakfast_followup",
            reminderTitle = "After-Breakfast Supplement",
            category = "Medical",
            action = "DONE",
            actionedAtMillis = nowMillis - 45 * 60_000L
        ),
        SyncedLog(
            id = "slog_3",
            circleId = DEMO_PATIENT_UID,
            memberUids = listOf(DEMO_PATIENT_UID, DEMO_CAREGIVER_UID),
            reminderSyncId = "rem_evening_check",
            reminderTitle = "Evening Routine Check-In",
            category = "Medical",
            action = "SKIPPED",
            skipReason = "Not feeling well today",
            actionedAtMillis = nowMillis - DAY_MS
        )
    )

    fun caregiverUiStateHealthy(nowMillis: Long = System.currentTimeMillis()): CaregiverUiState {
        val circle = careCircle(nowMillis = nowMillis, lastActiveOffsetMs = 10 * 60_000L)
        val live = LiveSyncSnapshot(
            id = "live",
            circleId = DEMO_PATIENT_UID,
            patientUid = DEMO_PATIENT_UID,
            patientName = DEMO_PATIENT_NAME,
            todayDateYmd = TimeFormatters.todayYmd(),
            totalActiveCount = 4,
            doneTodayCount = 2,
            skippedTodayCount = 0,
            missedTodayCount = 0,
            adherencePercent = 50,
            remindersPaused = false,
            nextReminderTitle = "Midday Hydration Check-In",
            nextReminderTimeLabel = "1:00 PM",
            summaryItems = listOf(
                LiveSummaryItem("rem_morning_step", "Morning Routine Tablet", "Medical", "7:45 AM", "DONE").toMap(),
                LiveSummaryItem("rem_breakfast_followup", "After-Breakfast Supplement", "Medical", "8:30 AM", "DONE").toMap(),
                LiveSummaryItem("rem_midday_water", "Midday Hydration Check-In", "Hydration", "1:00 PM", "PENDING").toMap()
            ),
            updatedAt = Timestamp(Date(nowMillis - 10 * 60_000L))
        )
        return CaregiverUiState(
            isLoading = false,
            isOnline = true,
            circles = listOf(circle),
            selectedCircleId = circle.id,
            selectedCircle = circle,
            liveSync = live,
            reminders = syncedReminders(nowMillis),
            alerts = caregiverAlerts(nowMillis),
            logs = syncedLogs(nowMillis),
            notes = listOf(gentleFamilyNote(nowMillis)),
            unreadAlertCount = 2
        )
    }

    fun caregiverUiStateOffline6h(nowMillis: Long = System.currentTimeMillis()): CaregiverUiState {
        val staleMs = 7 * HOUR_MS
        val circle = careCircle(nowMillis = nowMillis, lastActiveOffsetMs = staleMs)
        val staleLive = LiveSyncSnapshot(
            id = "live",
            circleId = DEMO_PATIENT_UID,
            patientUid = DEMO_PATIENT_UID,
            patientName = DEMO_PATIENT_NAME,
            todayDateYmd = TimeFormatters.todayYmd(),
            totalActiveCount = 4,
            doneTodayCount = 0,
            skippedTodayCount = 0,
            missedTodayCount = 0,
            adherencePercent = -1,
            remindersPaused = false,
            nextReminderTitle = "Morning Routine Tablet",
            nextReminderTimeLabel = "7:45 AM",
            updatedAt = Timestamp(Date(nowMillis - staleMs))
        )
        return CaregiverUiState(
            isLoading = false,
            isOnline = true,
            circles = listOf(circle),
            selectedCircleId = circle.id,
            selectedCircle = circle,
            liveSync = staleLive,
            reminders = emptyList(),
            alerts = emptyList(),
            logs = syncedLogs(nowMillis),
            unreadAlertCount = 0
        )
    }

    fun entitlementActiveTrial(daysLeft: Int = 24): BillingEntitlementState = BillingEntitlementState(
        tier = SubscriptionTier.TRIAL,
        isSubscribed = false,
        daysRemainingInTrial = daysLeft,
        localizedRecurringPrice = "$4.99 / month",
        billingAvailable = true
    )

    fun entitlementTrialEndingSoon(): BillingEntitlementState = BillingEntitlementState(
        tier = SubscriptionTier.TRIAL,
        isSubscribed = false,
        daysRemainingInTrial = 5,
        localizedRecurringPrice = "$4.99 / month",
        billingAvailable = true
    )

    fun entitlementFreeViewOnly(): BillingEntitlementState = BillingEntitlementState(
        tier = SubscriptionTier.FREE,
        isSubscribed = false,
        daysRemainingInTrial = 0,
        localizedRecurringPrice = "$4.99 / month",
        billingAvailable = true
    )

    fun skippedParentPatientReminders(nowMillis: Long = System.currentTimeMillis()): List<Reminder> {
        val skippedAt = nowMillis - 45L * 60L * 1000L
        return activePatientReminders(nowMillis).map { r ->
            when (r.id) {
                1 -> r.copy(
                    lastAction = "SKIPPED",
                    lastActionTime = skippedAt
                )
                2 -> r.copy(
                    lastAction = "PAUSED_BY_PARENT",
                    lastActionTime = skippedAt
                )
                else -> r
            }
        }
    }

    fun caregiverUiStateMultiParentPaused(nowMillis: Long = System.currentTimeMillis()): CaregiverUiState {
        val base = caregiverUiStateHealthy(nowMillis)
        val arthurCircle = base.selectedCircle!!.copy(
            id = "demo_patient_arthur",
            patientUid = "demo_patient_arthur",
            patientName = "Arthur",
            patientPhone = "+1 555-019-3310",
            inviteCode = "AR8P2N",
            lastActiveAt = Timestamp(Date(nowMillis - 12 * 60_000L))
        )
        val pausedLive = base.liveSync?.copy(
            remindersPaused = true,
            nextReminderTitle = "Paused for today",
            nextReminderTimeLabel = "Resumes tomorrow"
        )
        return base.copy(
            circles = listOf(base.selectedCircle!!, arthurCircle),
            liveSync = pausedLive,
            alerts = emptyList(),
            unreadAlertCount = 0
        )
    }

    fun entitlementActivePro(): BillingEntitlementState = BillingEntitlementState(
        tier = SubscriptionTier.GOLD,
        isSubscribed = true,
        daysRemainingInTrial = 0,
        localizedRecurringPrice = "$4.99 / month",
        billingAvailable = true
    )

    fun optionalUpgradeConfig(): AppUpgradeConfig = AppUpgradeConfig(
        latestVersionCode = 12,
        latestVersionName = "2.1.0",
        minSupportedVersionCode = 9,
        isMajorUpgrade = false,
        title = "Update Available",
        description = "A newer version of MemoCare is available with smoother Care Circle sync and accessibility improvements.",
        ctaText = "Update Now",
        laterText = "Later"
    )

    fun forceUpgradeConfig(): AppUpgradeConfig = AppUpgradeConfig(
        latestVersionCode = 13,
        latestVersionName = "3.0.0",
        minSupportedVersionCode = 13,
        isMajorUpgrade = true,
        title = "Major Update Required",
        description = "Please update MemoCare to keep real-time Care Circle sync and alarm reliability working smoothly.",
        ctaText = "Update Now"
    )
}
