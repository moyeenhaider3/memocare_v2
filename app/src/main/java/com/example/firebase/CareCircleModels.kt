package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.SecureRandom
import java.util.Date

object CareCircleConstants {
    const val ROLE_PATIENT = "patient"
    const val ROLE_CAREGIVER = "caregiver"
    const val ROLE_UNSET = "unset"

    const val ALERT_SKIPPED = "SKIPPED"
    const val ALERT_MISSED = "MISSED"

    const val INVITE_DIR_PATIENT_TO_CAREGIVER = "patient_to_caregiver"
    const val INVITE_DIR_CAREGIVER_TO_PATIENT = "caregiver_to_patient"

    const val JOIN_STATUS_PENDING = "PENDING"
    const val JOIN_STATUS_APPROVED = "APPROVED"
    const val JOIN_STATUS_DECLINED = "DECLINED"

    const val INVITE_TTL_MILLIS = 72L * 60L * 60L * 1000L // 72 hours
    const val OFFLINE_ALERT_THRESHOLD_MILLIS = 6L * 60L * 60L * 1000L // 6 hours
    const val TRIAL_ADVANCE_NOTICE_DAYS = 7

    // Excludes ambiguous O, I, 0, 1 while matching ^[A-Z2-9]{6}$ in firestore.rules
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    fun generateInviteCode(): String {
        val sb = StringBuilder(6)
        repeat(6) {
            sb.append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    fun normalizeInviteCode(raw: String): String {
        return raw.uppercase().filter { it in 'A'..'Z' || it in '2'..'9' }.take(6)
    }

    fun isValidInviteCode(code: String): Boolean {
        return code.length == 6 && code.all { it in 'A'..'Z' || it in '2'..'9' }
    }

    fun defaultInviteExpiry(): Timestamp = Timestamp(Date(System.currentTimeMillis() + INVITE_TTL_MILLIS))

    fun encodeAnchorType(anchorEvent: String, direction: String, repeatDays: String): String {
        val cleanEvent = anchorEvent.ifBlank { "None" }.take(10)
        val cleanDir = direction.ifBlank { "Fixed" }.take(6)
        val cleanDays = repeatDays.trim()
        val encoded = if (cleanDays.isBlank() || cleanDays == "1,2,3,4,5,6,7") {
            "$cleanEvent|$cleanDir"
        } else {
            "$cleanEvent|$cleanDir|$cleanDays"
        }
        return encoded.take(32)
    }

    fun decodeAnchorType(encoded: String): Triple<String, String, String> {
        val parts = encoded.split("|")
        val event = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "None"
        val direction = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Fixed"
        val days = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "1,2,3,4,5,6,7"
        return Triple(event, direction, days)
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val role: String = CareCircleConstants.ROLE_UNSET,
    val activeCircleId: String = "",
    val phoneNumber: String = "",
    val backgroundAlertsEnabled: Boolean = true,
    val subscriptionTier: String = "trial",
    val trialEndsAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "displayName" to displayName.take(100),
        "email" to email.take(160),
        "photoUrl" to photoUrl.take(500),
        "role" to role.takeIf { it in listOf("patient", "caregiver", "unset") }.orEmpty().ifBlank { "unset" },
        "activeCircleId" to activeCircleId.take(128),
        "phoneNumber" to phoneNumber.take(32),
        "backgroundAlertsEnabled" to backgroundAlertsEnabled,
        "subscriptionTier" to subscriptionTier.takeIf { it in listOf("free", "trial", "gold") }.orEmpty().ifBlank { "trial" },
        "trialEndsAtMillis" to trialEndsAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

/**
 * A caregiver-drafted starter reminder stored inside a caregiver-first invite until the
 * patient reviews and explicitly approves it.
 */
data class DraftReminderItem(
    val draftId: String = "",
    val title: String = "",
    val category: String = "Medical",
    val anchorEvent: String = "None",
    val anchorTime: String = "08:00",
    val direction: String = "Fixed",
    val offsetMinutes: Int = 0,
    val notes: String = "",
    val repeatDays: String = "1,2,3,4,5,6,7",
    val selectedForApproval: Boolean = true
) {
    fun toMap(): Map<String, Any> = mapOf(
        "draftId" to draftId.take(64),
        "title" to title.trim().take(120),
        "category" to category.ifBlank { "Medical" }.take(40),
        "anchorEvent" to anchorEvent.ifBlank { "None" }.take(20),
        "anchorTime" to anchorTime.ifBlank { "08:00" }.take(16),
        "direction" to direction.ifBlank { "Fixed" }.take(12),
        "offsetMinutes" to offsetMinutes.coerceIn(0, 1440),
        "notes" to notes.trim().take(240),
        "repeatDays" to repeatDays.ifBlank { "1,2,3,4,5,6,7" }.take(24)
    )

    companion object {
        fun fromMap(map: Map<*, *>): DraftReminderItem = DraftReminderItem(
            draftId = (map["draftId"] as? String).orEmpty(),
            title = (map["title"] as? String).orEmpty(),
            category = (map["category"] as? String).orEmpty().ifBlank { "Medical" },
            anchorEvent = (map["anchorEvent"] as? String).orEmpty().ifBlank { "None" },
            anchorTime = (map["anchorTime"] as? String).orEmpty().ifBlank { "08:00" },
            direction = (map["direction"] as? String).orEmpty().ifBlank { "Fixed" },
            offsetMinutes = ((map["offsetMinutes"] as? Number)?.toInt() ?: 0).coerceIn(0, 1440),
            notes = (map["notes"] as? String).orEmpty(),
            repeatDays = (map["repeatDays"] as? String).orEmpty().ifBlank { "1,2,3,4,5,6,7" },
            selectedForApproval = true
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CircleInvite(
    @DocumentId val id: String = "",
    val code: String = "",
    val circleId: String = "",
    val patientUid: String = "",
    val patientName: String = "",
    val direction: String = CareCircleConstants.INVITE_DIR_PATIENT_TO_CAREGIVER,
    val caregiverUid: String = "",
    val caregiverName: String = "",
    val draftReminders: List<Map<String, Any>> = emptyList(),
    val active: Boolean = true,
    val consumed: Boolean = false,
    val claimedByPatientUid: String = "",
    val claimedCircleId: String = "",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedDraftReminders(): List<DraftReminderItem> =
        draftReminders.map { DraftReminderItem.fromMap(it) }.filter { it.title.isNotBlank() }

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt ?: return false
        return exp.toDate().time <= nowMillis
    }

    fun toPatientInviteCreateMap(): Map<String, Any> = mapOf(
        "code" to code,
        "circleId" to circleId,
        "patientUid" to patientUid,
        "patientName" to patientName.ifBlank { "Loved One" }.take(100),
        "direction" to CareCircleConstants.INVITE_DIR_PATIENT_TO_CAREGIVER,
        "active" to active,
        "consumed" to false,
        "expiresAt" to (expiresAt ?: CareCircleConstants.defaultInviteExpiry()),
        "createdAt" to FieldValue.serverTimestamp()
    )

    fun toCaregiverDraftCreateMap(): Map<String, Any> = mapOf(
        "code" to code,
        "direction" to CareCircleConstants.INVITE_DIR_CAREGIVER_TO_PATIENT,
        "caregiverUid" to caregiverUid,
        "caregiverName" to caregiverName.ifBlank { "Family Caregiver" }.take(100),
        "patientName" to patientName.ifBlank { "Loved One" }.take(100),
        "draftReminders" to draftReminders.take(20),
        "active" to true,
        "consumed" to false,
        "claimedByPatientUid" to "",
        "claimedCircleId" to "",
        "expiresAt" to (expiresAt ?: CareCircleConstants.defaultInviteExpiry()),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class JoinRequest(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val caregiverUid: String = "",
    val caregiverName: String = "",
    val caregiverEmail: String = "",
    val inviteCode: String = "",
    val status: String = CareCircleConstants.JOIN_STATUS_PENDING,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "circleId" to circleId,
        "caregiverUid" to caregiverUid,
        "caregiverName" to caregiverName.ifBlank { "Family Caregiver" }.take(100),
        "caregiverEmail" to caregiverEmail.take(160),
        "inviteCode" to inviteCode,
        "status" to CareCircleConstants.JOIN_STATUS_PENDING,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class InviteRateLimit(
    @DocumentId val id: String = "",
    val uid: String = "",
    val failedCount: Int = 0,
    val windowStartedAt: Timestamp? = null,
    val lockedUntil: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CaregiverAlertNoticeKind {
    ENDING_SOON,
    PAUSED
}

data class CaregiverAlertNotice(
    val caregiverUid: String,
    val caregiverName: String,
    val kind: CaregiverAlertNoticeKind,
    val daysRemaining: Int
)

@Keep
@IgnoreExtraProperties
data class CareCircle(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val patientName: String = "",
    val patientPhone: String = "",
    val inviteCode: String = "",
    val memberUids: List<String> = emptyList(),
    val caregiverUids: List<String> = emptyList(),
    val caregiverNames: Map<String, String> = emptyMap(),
    val caregiverAlertStatus: Map<String, Map<String, Any>> = emptyMap(),
    val remindersPaused: Boolean = false,
    val breakfastHour: Int = 8,
    val breakfastMinute: Int = 0,
    val lunchHour: Int = 13,
    val lunchMinute: Int = 0,
    val dinnerHour: Int = 20,
    val dinnerMinute: Int = 0,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /**
     * Returns advance-warning or paused notices for active caregivers so the patient is
     * clearly informed before and after a caregiver's automatic missed-dose alerts pause.
     */
    fun caregiverAlertNotices(nowMillis: Long = System.currentTimeMillis()): List<CaregiverAlertNotice> {
        val dayMs = 24L * 60L * 60L * 1000L
        return caregiverUids.mapNotNull { cgUid ->
            val raw = caregiverAlertStatus[cgUid] ?: return@mapNotNull null
            val tier = (raw["tier"] as? String).orEmpty()
            val trialEnds = (raw["trialEndsAtMillis"] as? Number)?.toLong() ?: 0L
            val name = caregiverNames[cgUid]?.takeIf { it.isNotBlank() } ?: "Your caregiver"
            when (tier) {
                "gold" -> null
                "free" -> CaregiverAlertNotice(
                    caregiverUid = cgUid,
                    caregiverName = name,
                    kind = CaregiverAlertNoticeKind.PAUSED,
                    daysRemaining = 0
                )
                "trial" -> {
                    if (trialEnds <= 0L) return@mapNotNull null
                    val remainingMs = (trialEnds - nowMillis).coerceAtLeast(0L)
                    val remainingDays = if (remainingMs == 0L) 0 else ((remainingMs + dayMs - 1L) / dayMs).toInt()
                    when {
                        remainingDays == 0 -> CaregiverAlertNotice(
                            caregiverUid = cgUid,
                            caregiverName = name,
                            kind = CaregiverAlertNoticeKind.PAUSED,
                            daysRemaining = 0
                        )
                        remainingDays <= CareCircleConstants.TRIAL_ADVANCE_NOTICE_DAYS -> CaregiverAlertNotice(
                            caregiverUid = cgUid,
                            caregiverName = name,
                            kind = CaregiverAlertNoticeKind.ENDING_SOON,
                            daysRemaining = remainingDays
                        )
                        else -> null
                    }
                }
                else -> null
            }
        }
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "patientUid" to patientUid,
        "patientName" to patientName.ifBlank { "Loved One" }.take(100),
        "patientPhone" to patientPhone.take(32),
        "inviteCode" to inviteCode,
        "memberUids" to memberUids.distinct().take(12),
        "caregiverUids" to caregiverUids.distinct().take(10),
        "caregiverNames" to caregiverNames.entries.take(10).associate { it.key to it.value.take(100) },
        "caregiverAlertStatus" to caregiverAlertStatus,
        "remindersPaused" to remindersPaused,
        "breakfastHour" to breakfastHour.coerceIn(0, 23),
        "breakfastMinute" to breakfastMinute.coerceIn(0, 59),
        "lunchHour" to lunchHour.coerceIn(0, 23),
        "lunchMinute" to lunchMinute.coerceIn(0, 59),
        "dinnerHour" to dinnerHour.coerceIn(0, 23),
        "dinnerMinute" to dinnerMinute.coerceIn(0, 59),
        "lastActiveAt" to FieldValue.serverTimestamp(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

data class LiveSummaryItem(
    val syncId: String = "",
    val title: String = "",
    val category: String = "Medical",
    val timeLabel: String = "",
    val status: String = "",
    val updatedByName: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "syncId" to syncId.take(128),
        "title" to title.take(120),
        "category" to category.take(40),
        "timeLabel" to timeLabel.take(40),
        "status" to status.take(24),
        "updatedByName" to updatedByName.take(100)
    )

    companion object {
        fun fromMap(map: Map<*, *>): LiveSummaryItem = LiveSummaryItem(
            syncId = (map["syncId"] as? String).orEmpty(),
            title = (map["title"] as? String).orEmpty(),
            category = (map["category"] as? String).orEmpty().ifBlank { "Medical" },
            timeLabel = (map["timeLabel"] as? String).orEmpty(),
            status = (map["status"] as? String).orEmpty(),
            updatedByName = (map["updatedByName"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class LiveSyncSnapshot(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val patientUid: String = "",
    val patientName: String = "",
    val todayDateYmd: String = "",
    val totalActiveCount: Int = 0,
    val doneTodayCount: Int = 0,
    val skippedTodayCount: Int = 0,
    val missedTodayCount: Int = 0,
    val adherencePercent: Int = -1,
    val remindersPaused: Boolean = false,
    val nextReminderTitle: String = "",
    val nextReminderTimeLabel: String = "",
    val summaryItems: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSummaryItems(): List<LiveSummaryItem> = summaryItems.map { LiveSummaryItem.fromMap(it) }

    fun toWriteMap(): Map<String, Any> = mapOf(
        "circleId" to circleId,
        "patientUid" to patientUid,
        "patientName" to patientName.take(100),
        "todayDateYmd" to todayDateYmd.take(16),
        "totalActiveCount" to totalActiveCount.coerceIn(0, 200),
        "doneTodayCount" to doneTodayCount.coerceIn(0, 200),
        "skippedTodayCount" to skippedTodayCount.coerceIn(0, 200),
        "missedTodayCount" to missedTodayCount.coerceIn(0, 200),
        "adherencePercent" to adherencePercent.coerceIn(-1, 100),
        "remindersPaused" to remindersPaused,
        "nextReminderTitle" to nextReminderTitle.take(120),
        "nextReminderTimeLabel" to nextReminderTimeLabel.take(40),
        "summaryItems" to summaryItems.take(60),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SyncedReminder(
    @DocumentId val id: String = "",
    val syncId: String = "",
    val circleId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "Medical",
    val anchor: Boolean = true,
    val active: Boolean = true,
    val deleted: Boolean = false,
    val anchorType: String = "None|Fixed",
    val anchorTime: String = "08:00",
    val parentSyncId: String = "",
    val delayMinutes: Int = 0,
    val escalationMinutes: Int = 5,
    val dosageOrNote: String = "",
    val lastAction: String = "",
    val lastActionTime: Long = 0L,
    val lastActionDateYmd: String = "",
    val scheduleUpdatedAt: Long = 0L,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedByRole: String = CareCircleConstants.ROLE_PATIENT,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "syncId" to syncId.take(128),
        "circleId" to circleId,
        "memberUids" to memberUids.distinct().take(12),
        "title" to title.ifBlank { "Routine Step" }.take(120),
        "category" to category.ifBlank { "Medical" }.take(40),
        "anchor" to anchor,
        "active" to active,
        "deleted" to deleted,
        "anchorType" to anchorType.take(32),
        "anchorTime" to anchorTime.take(16),
        "parentSyncId" to parentSyncId.take(128),
        "delayMinutes" to delayMinutes.coerceIn(0, 1440),
        "escalationMinutes" to escalationMinutes.coerceIn(1, 180),
        "dosageOrNote" to dosageOrNote.take(240),
        "lastAction" to lastAction.takeIf { it in listOf("", "DONE", "SNOOZED", "SKIPPED", "MISSED") }.orEmpty(),
        "lastActionTime" to lastActionTime.coerceAtLeast(0L),
        "lastActionDateYmd" to lastActionDateYmd.take(16),
        "scheduleUpdatedAt" to scheduleUpdatedAt.coerceAtLeast(0L),
        "updatedByUid" to updatedByUid.take(128),
        "updatedByName" to updatedByName.take(100),
        "updatedByRole" to updatedByRole.takeIf { it in listOf("patient", "caregiver") }.orEmpty().ifBlank { "patient" },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toPatientUpdateMap(): Map<String, Any> = mapOf(
        "syncId" to syncId.take(128),
        "circleId" to circleId,
        "memberUids" to memberUids.distinct().take(12),
        "title" to title.ifBlank { "Routine Step" }.take(120),
        "category" to category.ifBlank { "Medical" }.take(40),
        "anchor" to anchor,
        "active" to active,
        "deleted" to deleted,
        "anchorType" to anchorType.take(32),
        "anchorTime" to anchorTime.take(16),
        "parentSyncId" to parentSyncId.take(128),
        "delayMinutes" to delayMinutes.coerceIn(0, 1440),
        "escalationMinutes" to escalationMinutes.coerceIn(1, 180),
        "dosageOrNote" to dosageOrNote.take(240),
        "lastAction" to lastAction.takeIf { it in listOf("", "DONE", "SNOOZED", "SKIPPED", "MISSED") }.orEmpty(),
        "lastActionTime" to lastActionTime.coerceAtLeast(0L),
        "lastActionDateYmd" to lastActionDateYmd.take(16),
        "scheduleUpdatedAt" to scheduleUpdatedAt.coerceAtLeast(0L),
        "updatedByUid" to updatedByUid.take(128),
        "updatedByName" to updatedByName.take(100),
        "updatedByRole" to "patient",
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toCaregiverScheduleUpdateMap(): Map<String, Any> = mapOf(
        "title" to title.ifBlank { "Routine Step" }.take(120),
        "category" to category.ifBlank { "Medical" }.take(40),
        "anchor" to anchor,
        "active" to active,
        "deleted" to deleted,
        "anchorType" to anchorType.take(32),
        "anchorTime" to anchorTime.take(16),
        "parentSyncId" to parentSyncId.take(128),
        "delayMinutes" to delayMinutes.coerceIn(0, 1440),
        "escalationMinutes" to escalationMinutes.coerceIn(1, 180),
        "dosageOrNote" to dosageOrNote.take(240),
        "scheduleUpdatedAt" to scheduleUpdatedAt.coerceAtLeast(0L),
        "updatedByUid" to updatedByUid.take(128),
        "updatedByName" to updatedByName.take(100),
        "updatedByRole" to "caregiver",
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SyncedLog(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val memberUids: List<String> = emptyList(),
    val reminderSyncId: String = "",
    val reminderTitle: String = "",
    val category: String = "Medical",
    val action: String = "DONE",
    val skipReason: String = "",
    val actionedAtMillis: Long = 0L,
    val scheduledAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "circleId" to circleId,
        "memberUids" to memberUids.distinct().take(12),
        "reminderSyncId" to reminderSyncId.take(128),
        "reminderTitle" to reminderTitle.ifBlank { "Routine Step" }.take(120),
        "category" to category.ifBlank { "Medical" }.take(40),
        "action" to action.takeIf { it in listOf("DONE", "SNOOZED", "SKIPPED", "MISSED") }.orEmpty().ifBlank { "DONE" },
        "skipReason" to skipReason.take(200),
        "actionedAtMillis" to actionedAtMillis.coerceAtLeast(0L),
        "scheduledAtMillis" to scheduledAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CaregiverAlert(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val memberUids: List<String> = emptyList(),
    val reminderSyncId: String = "",
    val reminderTitle: String = "",
    val category: String = "Medical",
    val alertType: String = CareCircleConstants.ALERT_SKIPPED,
    val skipReason: String = "",
    val patientName: String = "",
    val acknowledged: Boolean = false,
    val acknowledgedByUid: String = "",
    val acknowledgedByName: String = "",
    val acknowledgedAtMillis: Long = 0L,
    val occurredAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "circleId" to circleId,
        "memberUids" to memberUids.distinct().take(12),
        "reminderSyncId" to reminderSyncId.take(128),
        "reminderTitle" to reminderTitle.ifBlank { "Routine Step" }.take(120),
        "category" to category.ifBlank { "Medical" }.take(40),
        "alertType" to alertType.takeIf { it in listOf("SKIPPED", "MISSED") }.orEmpty().ifBlank { "SKIPPED" },
        "skipReason" to skipReason.take(200),
        "patientName" to patientName.take(100),
        "acknowledged" to false,
        "acknowledgedByUid" to "",
        "acknowledgedByName" to "",
        "acknowledgedAtMillis" to 0L,
        "occurredAtMillis" to occurredAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FamilyNote(
    @DocumentId val id: String = "",
    val circleId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderName: String = "",
    val message: String = "",
    val dismissed: Boolean = false,
    val sentAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "circleId" to circleId,
        "memberUids" to memberUids.distinct().take(12),
        "senderUid" to senderUid.take(128),
        "senderName" to senderName.ifBlank { "Family Caregiver" }.take(100),
        "message" to message.trim().take(280),
        "dismissed" to false,
        "sentAtMillis" to sentAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp()
    )
}
