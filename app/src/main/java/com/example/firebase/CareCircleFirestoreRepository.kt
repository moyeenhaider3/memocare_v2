package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CareCircleFirestoreRepository(
    context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun currentUserIdOrNull(): String? = auth.currentUser?.uid

    fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun currentDisplayName(): String =
        auth.currentUser?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "MemoCare User"

    private fun usersCol() = db.collection("users")
    private fun invitesCol() = db.collection("circle_invites")
    private fun circlesCol() = db.collection("care_circles")
    private fun liveSyncDoc(circleId: String) = circlesCol().document(circleId).collection("sync").document("live")
    private fun remindersCol(circleId: String) = circlesCol().document(circleId).collection("reminders")
    private fun logsCol(circleId: String) = circlesCol().document(circleId).collection("logs")
    private fun alertsCol(circleId: String) = circlesCol().document(circleId).collection("alerts")
    private fun notesCol(circleId: String) = circlesCol().document(circleId).collection("notes")

    // ─── User Profile ────────────────────────────────────────────────

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        usersCol().document(uid).snapshots().map { snap ->
            if (!snap.exists()) null else snap.toObject(UserProfile::class.java, estimate)
        }

    suspend fun ensureUserProfile(
        preferredDisplayName: String = "",
        preferredPhone: String = ""
    ): Result<UserProfile> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid"
        return try {
            val ref = usersCol().document(uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, estimate)
                if (existing != null) return Result.success(existing)
            }
            val user = auth.currentUser
            val profile = UserProfile(
                uid = uid,
                displayName = preferredDisplayName.ifBlank { currentDisplayName() }.take(100),
                email = (user?.email ?: "").take(160),
                photoUrl = (user?.photoUrl?.toString() ?: "").take(500),
                role = CareCircleConstants.ROLE_UNSET,
                activeCircleId = "",
                phoneNumber = preferredPhone.take(32),
                backgroundAlertsEnabled = true
            )
            ref.set(profile.toCreateMap()).await()
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserRole(role: String, activeCircleId: String = ""): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val safeRole = role.takeIf { it in listOf("patient", "caregiver", "unset") } ?: "patient"
        val path = "users/$uid"
        return try {
            val userRef = usersCol().document(uid)
            if (!userRef.get().await().exists()) {
                ensureUserProfile().getOrThrow()
            }
            val updates = mutableMapOf<String, Any>(
                "role" to safeRole,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (activeCircleId.isNotBlank()) {
                updates["activeCircleId"] = activeCircleId.take(128)
            }
            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        displayName: String? = null,
        phoneNumber: String? = null,
        activeCircleId: String? = null,
        backgroundAlertsEnabled: Boolean? = null
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid"
        return try {
            val userRef = usersCol().document(uid)
            if (!userRef.get().await().exists()) {
                ensureUserProfile(
                    preferredDisplayName = displayName.orEmpty(),
                    preferredPhone = phoneNumber.orEmpty()
                ).getOrThrow()
            }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.let { updates["displayName"] = it.trim().take(100) }
            phoneNumber?.let { updates["phoneNumber"] = it.trim().take(32) }
            activeCircleId?.let { updates["activeCircleId"] = it.trim().take(128) }
            backgroundAlertsEnabled?.let { updates["backgroundAlertsEnabled"] = it }
            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ─── Care Circle Lifecycle & 6-Char Invite Codes ─────────────────

    suspend fun ensurePatientCircle(
        patientName: String,
        patientPhone: String,
        breakfastHour: Int = 8,
        breakfastMinute: Int = 0,
        lunchHour: Int = 13,
        lunchMinute: Int = 0,
        dinnerHour: Int = 20,
        dinnerMinute: Int = 0
    ): Result<CareCircle> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid"
        return try {
            val circleRef = circlesCol().document(uid)
            val snap = circleRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(CareCircle::class.java, estimate)
                if (existing != null) {
                    return Result.success(existing)
                }
            }
            val safeName = patientName.trim().ifBlank { currentDisplayName() }.take(100)
            val code = allocateUniqueInviteCode(uid, safeName)
            val circle = CareCircle(
                patientUid = uid,
                patientName = safeName,
                patientPhone = patientPhone.trim().take(32),
                inviteCode = code,
                memberUids = listOf(uid),
                caregiverUids = emptyList(),
                caregiverNames = emptyMap(),
                remindersPaused = false,
                breakfastHour = breakfastHour.coerceIn(0, 23),
                breakfastMinute = breakfastMinute.coerceIn(0, 59),
                lunchHour = lunchHour.coerceIn(0, 23),
                lunchMinute = lunchMinute.coerceIn(0, 59),
                dinnerHour = dinnerHour.coerceIn(0, 23),
                dinnerMinute = dinnerMinute.coerceIn(0, 59)
            )
            circleRef.set(circle.toCreateMap()).await()
            Result.success(circle.copy(id = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun allocateUniqueInviteCode(patientUid: String, patientName: String): String {
        repeat(6) {
            val candidate = CareCircleConstants.generateInviteCode()
            val inviteRef = invitesCol().document(candidate)
            val existing = runCatching { inviteRef.get().await() }.getOrNull()
            if (existing == null || !existing.exists()) {
                val invite = CircleInvite(
                    code = candidate,
                    circleId = patientUid,
                    patientUid = patientUid,
                    patientName = patientName.ifBlank { "Loved One" }.take(100),
                    active = true
                )
                inviteRef.set(invite.toCreateMap()).await()
                return candidate
            }
        }
        val fallback = CareCircleConstants.generateInviteCode()
        invitesCol().document(fallback).set(
            CircleInvite(
                code = fallback,
                circleId = patientUid,
                patientUid = patientUid,
                patientName = patientName.ifBlank { "Loved One" }.take(100),
                active = true
            ).toCreateMap()
        ).await()
        return fallback
    }

    suspend fun regenerateInviteCode(currentCode: String, patientName: String): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid"
        return try {
            val safeName = patientName.trim().ifBlank { currentDisplayName() }.take(100)
            val circleRef = circlesCol().document(uid)
            if (!circleRef.get().await().exists()) {
                val created = ensurePatientCircle(
                    patientName = safeName,
                    patientPhone = ""
                ).getOrThrow()
                return Result.success(created.inviteCode)
            }
            if (CareCircleConstants.isValidInviteCode(currentCode)) {
                runCatching {
                    invitesCol().document(currentCode).update(
                        mapOf("active" to false, "patientName" to safeName)
                    ).await()
                }
            }
            val newCode = allocateUniqueInviteCode(uid, safeName)
            circleRef.update(
                mapOf(
                    "inviteCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePatientCircleProfile(
        patientName: String,
        patientPhone: String,
        inviteCode: String
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid"
        return try {
            val safeName = patientName.trim().ifBlank { currentDisplayName() }.take(100)
            val circleRef = circlesCol().document(uid)
            if (!circleRef.get().await().exists()) {
                ensurePatientCircle(
                    patientName = safeName,
                    patientPhone = patientPhone
                ).getOrThrow()
                return Result.success(Unit)
            }
            circleRef.update(
                mapOf(
                    "patientName" to safeName,
                    "patientPhone" to patientPhone.trim().take(32),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (CareCircleConstants.isValidInviteCode(inviteCode)) {
                runCatching {
                    invitesCol().document(inviteCode).update(
                        mapOf("patientName" to safeName, "active" to true)
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCircleMealTimesAndPause(
        circleId: String,
        remindersPaused: Boolean,
        breakfastHour: Int,
        breakfastMinute: Int,
        lunchHour: Int,
        lunchMinute: Int,
        dinnerHour: Int,
        dinnerMinute: Int
    ): Result<Unit> {
        runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$circleId"
        return try {
            circlesCol().document(circleId).update(
                mapOf(
                    "remindersPaused" to remindersPaused,
                    "breakfastHour" to breakfastHour.coerceIn(0, 23),
                    "breakfastMinute" to breakfastMinute.coerceIn(0, 59),
                    "lunchHour" to lunchHour.coerceIn(0, 23),
                    "lunchMinute" to lunchMinute.coerceIn(0, 59),
                    "dinnerHour" to dinnerHour.coerceIn(0, 23),
                    "dinnerMinute" to dinnerMinute.coerceIn(0, 59),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePatientHeartbeat(): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid"
        return try {
            circlesCol().document(uid).update(
                mapOf(
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeCaregiverFromCircle(caregiverUid: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (caregiverUid == uid) return Result.failure(IllegalArgumentException("Cannot remove patient from own circle"))
        val path = "care_circles/$uid"
        return try {
            circlesCol().document(uid).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(caregiverUid),
                    "caregiverUids" to FieldValue.arrayRemove(caregiverUid),
                    "caregiverNames.$caregiverUid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinCircleByCode(rawCode: String, caregiverDisplayName: String = ""): Result<CareCircle> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val code = CareCircleConstants.normalizeInviteCode(rawCode)
        if (!CareCircleConstants.isValidInviteCode(code)) {
            return Result.failure(IllegalArgumentException("Please enter a valid 6-character Care Circle code."))
        }
        val invitePath = "circle_invites/$code"
        return try {
            val inviteSnap = invitesCol().document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No Care Circle found with code $code. Please check the letters and try again."))
            }
            val invite = inviteSnap.toObject(CircleInvite::class.java, estimate)
                ?: return Result.failure(IllegalArgumentException("Invite code is invalid."))
            if (!invite.active) {
                return Result.failure(IllegalArgumentException("This Care Circle code has been refreshed. Ask your loved one for the latest code."))
            }
            if (invite.patientUid == uid) {
                return Result.failure(IllegalArgumentException("That is your own Patient Care Circle code. Caregiver Mode connects to a loved one's separate Google account — switch to Patient Mode to manage your own circle, or sign in with a second Google account to join as a caregiver."))
            }

            val circleRef = circlesCol().document(invite.circleId)
            // Check if already a member first (succeeds only if already in memberUids)
            val alreadyMember = runCatching { circleRef.get().await() }.getOrNull()
            if (alreadyMember != null && alreadyMember.exists()) {
                val existingCircle = alreadyMember.toObject(CareCircle::class.java, estimate)
                if (existingCircle != null && uid in existingCircle.memberUids) {
                    updateUserRole(CareCircleConstants.ROLE_CAREGIVER, existingCircle.id)
                    return Result.success(existingCircle)
                }
            }

            val safeName = caregiverDisplayName.trim().ifBlank { currentDisplayName() }.take(100)
            circleRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "caregiverUids" to FieldValue.arrayUnion(uid),
                    "caregiverNames.$uid" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val joinedSnap = circleRef.get().await()
            val joinedCircle = joinedSnap.toObject(CareCircle::class.java, estimate)
                ?: return Result.failure(IllegalStateException("Joined Care Circle, but could not load details."))
            updateUserRole(CareCircleConstants.ROLE_CAREGIVER, joinedCircle.id)
            Result.success(joinedCircle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, invitePath)
            Result.failure(e)
        }
    }

    suspend fun leaveCircle(circleId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$circleId"
        return try {
            circlesCol().document(circleId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "caregiverUids" to FieldValue.arrayRemove(uid),
                    "caregiverNames.$uid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ─── Realtime Streams (All list queries include memberUids filter) ──

    fun observeMyCircles(uid: String): Flow<List<CareCircle>> =
        circlesCol()
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(CareCircle::class.java, estimate) }
                    .sortedBy { it.patientName.lowercase() }
            }

    fun observeCircle(circleId: String): Flow<CareCircle?> =
        circlesCol().document(circleId).snapshots().map { snap ->
            if (!snap.exists()) null else snap.toObject(CareCircle::class.java, estimate)
        }

    fun observeLiveSync(circleId: String): Flow<LiveSyncSnapshot?> =
        liveSyncDoc(circleId).snapshots().map { snap ->
            if (!snap.exists()) null else snap.toObject(LiveSyncSnapshot::class.java, estimate)
        }

    fun observeReminders(circleId: String, uid: String): Flow<List<SyncedReminder>> =
        remindersCol(circleId)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(SyncedReminder::class.java, estimate) }
            }

    fun observeLogs(circleId: String, uid: String): Flow<List<SyncedLog>> =
        logsCol(circleId)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(SyncedLog::class.java, estimate) }
                    .sortedByDescending { it.actionedAtMillis }
            }

    fun observeAlerts(circleId: String, uid: String): Flow<List<CaregiverAlert>> =
        alertsCol(circleId)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(CaregiverAlert::class.java, estimate) }
                    .sortedByDescending { it.occurredAtMillis }
            }

    fun observeNotes(circleId: String, uid: String): Flow<List<FamilyNote>> =
        notesCol(circleId)
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(FamilyNote::class.java, estimate) }
                    .sortedByDescending { it.sentAtMillis }
            }

    // ─── Live Sync Snapshot & Subcollection Writes ───────────────────

    suspend fun publishLiveSync(snapshot: LiveSyncSnapshot): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid/sync/live"
        return try {
            liveSyncDoc(uid).set(snapshot.copy(circleId = uid, patientUid = uid).toWriteMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertReminderFromPatient(reminder: SyncedReminder): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid/reminders/${reminder.syncId}"
        return try {
            val ref = remindersCol(uid).document(reminder.syncId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(reminder.toPatientUpdateMap()).await()
            } else {
                ref.set(reminder.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createReminderAsCaregiver(circleId: String, reminder: SyncedReminder): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val safeSyncId = reminder.syncId.ifBlank { "rem_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        val path = "care_circles/$circleId/reminders/$safeSyncId"
        return try {
            val stamped = reminder.copy(
                syncId = safeSyncId,
                circleId = circleId,
                updatedByUid = uid,
                updatedByName = reminder.updatedByName.ifBlank { currentDisplayName() }.take(100),
                updatedByRole = CareCircleConstants.ROLE_CAREGIVER,
                scheduleUpdatedAt = System.currentTimeMillis()
            )
            remindersCol(circleId).document(safeSyncId).set(stamped.toCreateMap()).await()
            Result.success(safeSyncId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReminderAsCaregiver(circleId: String, reminder: SyncedReminder): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$circleId/reminders/${reminder.syncId}"
        return try {
            val stamped = reminder.copy(
                updatedByUid = uid,
                updatedByName = reminder.updatedByName.ifBlank { currentDisplayName() }.take(100),
                updatedByRole = CareCircleConstants.ROLE_CAREGIVER,
                scheduleUpdatedAt = System.currentTimeMillis()
            )
            remindersCol(circleId).document(reminder.syncId)
                .update(stamped.toCaregiverScheduleUpdateMap())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminderDoc(circleId: String, syncId: String): Result<Unit> {
        runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$circleId/reminders/$syncId"
        return try {
            remindersCol(circleId).document(syncId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun publishLog(log: SyncedLog): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val logId = "log_${log.actionedAtMillis}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val path = "care_circles/$uid/logs/$logId"
        return try {
            logsCol(uid).document(logId).set(log.copy(circleId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Low-fatigue alert policy: ONLY emits alerts for SKIPPED or MISSED actions.
     */
    suspend fun publishAlert(alert: CaregiverAlert): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (alert.alertType !in listOf(CareCircleConstants.ALERT_SKIPPED, CareCircleConstants.ALERT_MISSED)) {
            return Result.success(Unit)
        }
        val alertId = "alt_${alert.occurredAtMillis}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val path = "care_circles/$uid/alerts/$alertId"
        return try {
            alertsCol(uid).document(alertId).set(alert.copy(circleId = uid).toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeAlert(circleId: String, alertId: String, reviewerName: String = ""): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$circleId/alerts/$alertId"
        return try {
            alertsCol(circleId).document(alertId).update(
                mapOf(
                    "acknowledged" to true,
                    "acknowledgedByUid" to uid,
                    "acknowledgedByName" to reviewerName.ifBlank { currentDisplayName() }.take(100),
                    "acknowledgedAtMillis" to System.currentTimeMillis()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendFamilyNote(
        circleId: String,
        memberUids: List<String>,
        message: String,
        senderName: String = ""
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val trimmed = message.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Please enter a short note."))
        val noteId = "note_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val path = "care_circles/$circleId/notes/$noteId"
        return try {
            val safeMembers = (memberUids + circleId + uid).distinct().take(12)
            val note = FamilyNote(
                circleId = circleId,
                memberUids = safeMembers,
                senderUid = uid,
                senderName = senderName.ifBlank { currentDisplayName() }.take(100),
                message = trimmed.take(280),
                dismissed = false,
                sentAtMillis = System.currentTimeMillis()
            )
            notesCol(circleId).document(noteId).set(note.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun dismissFamilyNote(noteId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid/notes/$noteId"
        return try {
            notesCol(uid).document(noteId).update(mapOf("dismissed" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Backfills denormalized `memberUids` on existing patient subcollections whenever
     * a caregiver joins or is removed so caregiver list queries stay 100% in sync.
     */
    suspend fun backfillMemberUids(memberUids: List<String>): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val safeMembers = (memberUids + uid).distinct().take(12)
        val path = "care_circles/$uid"
        return try {
            val collections = listOf(remindersCol(uid), logsCol(uid), alertsCol(uid), notesCol(uid))
            for (col in collections) {
                val snap = col.whereArrayContains("memberUids", uid).get().await()
                val docsToUpdate = snap.documents.filter { doc ->
                    val existing = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    existing.toSet() != safeMembers.toSet()
                }
                for (chunk in docsToUpdate.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { doc -> batch.update(doc.reference, "memberUids", safeMembers) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * One-shot unread alert fetcher for CaregiverAlertWorker (15-min background checks).
     */
    suspend fun fetchUnreadAlertsForCaregiver(): Result<List<CaregiverAlert>> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles"
        return try {
            val circlesSnap = circlesCol().whereArrayContains("memberUids", uid).get().await()
            val caregiverCircles = circlesSnap.documents
                .mapNotNull { it.toObject(CareCircle::class.java, estimate) }
                .filter { it.patientUid != uid }
            val unread = mutableListOf<CaregiverAlert>()
            for (circle in caregiverCircles) {
                val alertsSnap = alertsCol(circle.id)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                alertsSnap.documents
                    .mapNotNull { it.toObject(CaregiverAlert::class.java, estimate) }
                    .filter { !it.acknowledged }
                    .forEach { unread.add(it) }
            }
            Result.success(unread.sortedByDescending { it.occurredAtMillis })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getMemberUidsForPatientCircle(): List<String> {
        val uid = currentUserIdOrNull() ?: return emptyList()
        return runCatching {
            val snap = circlesCol().document(uid).get().await()
            val circle = snap.toObject(CareCircle::class.java, estimate)
            circle?.memberUids?.takeIf { it.isNotEmpty() } ?: listOf(uid)
        }.getOrDefault(listOf(uid))
    }
}
