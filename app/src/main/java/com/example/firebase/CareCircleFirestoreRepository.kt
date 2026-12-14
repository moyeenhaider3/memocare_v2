package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.security.MessageDigest
import java.util.Date
import java.util.UUID

sealed class JoinCodeOutcome {
    data class AlreadyMember(val circle: CareCircle) : JoinCodeOutcome()
    data class RequestPendingApproval(val circleId: String, val patientName: String, val code: String) : JoinCodeOutcome()
}

class CareCircleFirestoreRepository(
    context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    private val localRateLimitPrefs =
        context.applicationContext.getSharedPreferences("memocare_invite_rl", Context.MODE_PRIVATE)

    fun currentUserIdOrNull(): String? = auth.currentUser?.uid

    fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun currentDisplayName(): String =
        auth.currentUser?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "MemoCare User"

    fun currentEmail(): String = auth.currentUser?.email.orEmpty()

    private fun usersCol() = db.collection("users")
    private fun fcmTokensCol(uid: String) = usersCol().document(uid).collection("fcm_tokens")
    private fun rateLimitsCol() = db.collection("invite_rate_limits")
    private fun invitesCol() = db.collection("circle_invites")
    private fun circlesCol() = db.collection("care_circles")
    private fun joinRequestsCol(circleId: String) = circlesCol().document(circleId).collection("join_requests")
    private fun liveSyncDoc(circleId: String) = circlesCol().document(circleId).collection("sync").document("live")
    private fun remindersCol(circleId: String) = circlesCol().document(circleId).collection("reminders")
    private fun logsCol(circleId: String) = circlesCol().document(circleId).collection("logs")
    private fun alertsCol(circleId: String) = circlesCol().document(circleId).collection("alerts")
    private fun notesCol(circleId: String) = circlesCol().document(circleId).collection("notes")

    // ─── User Profile & FCM Tokens ───────────────────────────────────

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
            val defaultTrialEnd = System.currentTimeMillis() + 30L * 24L * 60L * 60L * 1000L
            val profile = UserProfile(
                uid = uid,
                displayName = preferredDisplayName.ifBlank { currentDisplayName() }.take(100),
                email = (user?.email ?: "").take(160),
                photoUrl = (user?.photoUrl?.toString() ?: "").take(500),
                role = CareCircleConstants.ROLE_UNSET,
                activeCircleId = "",
                phoneNumber = preferredPhone.take(32),
                backgroundAlertsEnabled = true,
                subscriptionTier = "trial",
                trialEndsAtMillis = defaultTrialEnd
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
        backgroundAlertsEnabled: Boolean? = null,
        subscriptionTier: String? = null,
        trialEndsAtMillis: Long? = null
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
            subscriptionTier?.takeIf { it in listOf("free", "trial", "gold") }?.let {
                updates["subscriptionTier"] = it
            }
            trialEndsAtMillis?.let { updates["trialEndsAtMillis"] = it.coerceAtLeast(0L) }
            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun registerFcmToken(token: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (token.length < 10) return Result.success(Unit)
        val tokenId = tokenDocId(token)
        val path = "users/$uid/fcm_tokens/$tokenId"
        return try {
            fcmTokensCol(uid).document(tokenId).set(
                mapOf(
                    "token" to token.take(512),
                    "platform" to "android",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFcmToken(token: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val tokenId = tokenDocId(token)
        return runCatching {
            fcmTokensCol(uid).document(tokenId).delete().await()
            Unit
        }
    }

    private fun tokenDocId(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        return "tok_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

    // ─── Rate Limiting for Invite Code Attempts ──────────────────────

    private suspend fun checkRateLimitOrThrow(uid: String) {
        val now = System.currentTimeMillis()
        val localLockedUntil = localRateLimitPrefs.getLong("locked_until_$uid", 0L)
        if (localLockedUntil > now) {
            val secs = ((localLockedUntil - now) / 1000L).coerceAtLeast(1L)
            throw IllegalStateException("Too many code attempts. Please wait ${formatCooldown(secs)} before trying again.")
        }
        val snap = runCatching { rateLimitsCol().document(uid).get().await() }.getOrNull()
        val remoteLockedUntil = snap?.toObject(InviteRateLimit::class.java, estimate)?.lockedUntil?.toDate()?.time ?: 0L
        if (remoteLockedUntil > now) {
            localRateLimitPrefs.edit().putLong("locked_until_$uid", remoteLockedUntil).apply()
            val secs = ((remoteLockedUntil - now) / 1000L).coerceAtLeast(1L)
            throw IllegalStateException("Too many code attempts. Please wait ${formatCooldown(secs)} before trying again.")
        }
    }

    private suspend fun recordFailedInviteAttempt(uid: String) {
        val now = System.currentTimeMillis()
        val windowMs = 15L * 60L * 1000L
        val prevWindowStart = localRateLimitPrefs.getLong("window_start_$uid", 0L)
        val prevCount = if (now - prevWindowStart <= windowMs) {
            localRateLimitPrefs.getInt("failed_count_$uid", 0)
        } else {
            0
        }
        val windowStart = if (prevCount == 0) now else prevWindowStart
        val newCount = (prevCount + 1).coerceAtMost(50)
        val lockSeconds = when {
            newCount >= 8 -> 900L // 15 min
            newCount >= 6 -> 120L // 2 min
            newCount >= 5 -> 30L  // 30 sec
            else -> 0L
        }
        val lockedUntilMs = if (lockSeconds > 0L) now + lockSeconds * 1000L else now

        localRateLimitPrefs.edit()
            .putLong("window_start_$uid", windowStart)
            .putInt("failed_count_$uid", newCount)
            .putLong("locked_until_$uid", lockedUntilMs)
            .apply()

        runCatching {
            rateLimitsCol().document(uid).set(
                mapOf(
                    "uid" to uid,
                    "failedCount" to newCount,
                    "windowStartedAt" to Timestamp(Date(windowStart)),
                    "lockedUntil" to Timestamp(Date(lockedUntilMs)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun resetInviteRateLimit(uid: String) {
        localRateLimitPrefs.edit()
            .remove("window_start_$uid")
            .remove("failed_count_$uid")
            .remove("locked_until_$uid")
            .apply()
        runCatching {
            rateLimitsCol().document(uid).set(
                mapOf(
                    "uid" to uid,
                    "failedCount" to 0,
                    "windowStartedAt" to FieldValue.serverTimestamp(),
                    "lockedUntil" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private fun formatCooldown(seconds: Long): String {
        return if (seconds >= 60L) {
            val mins = (seconds + 59L) / 60L
            "$mins minute${if (mins == 1L) "" else "s"}"
        } else {
            "$seconds second${if (seconds == 1L) "" else "s"}"
        }
    }

    // ─── Caregiver-First Setup (Create Draft Circle & Invite Link) ───

    suspend fun createCaregiverDraftInvite(
        patientName: String,
        draftReminders: List<DraftReminderItem>,
        caregiverDisplayName: String = ""
    ): Result<CircleInvite> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val safePatient = patientName.trim().ifBlank { "Loved One" }.take(100)
        val safeCaregiver = caregiverDisplayName.trim().ifBlank { currentDisplayName() }.take(100)
        val expiry = CareCircleConstants.defaultInviteExpiry()
        val draftMaps = draftReminders
            .filter { it.title.isNotBlank() }
            .take(20)
            .map { it.toMap() }

        return try {
            var chosenCode = CareCircleConstants.generateInviteCode()
            repeat(6) {
                val candidate = CareCircleConstants.generateInviteCode()
                val existing = runCatching { invitesCol().document(candidate).get().await() }.getOrNull()
                if (existing == null || !existing.exists()) {
                    chosenCode = candidate
                    return@repeat
                }
            }

            val invite = CircleInvite(
                id = chosenCode,
                code = chosenCode,
                direction = CareCircleConstants.INVITE_DIR_CAREGIVER_TO_PATIENT,
                caregiverUid = uid,
                caregiverName = safeCaregiver,
                patientName = safePatient,
                draftReminders = draftMaps,
                active = true,
                consumed = false,
                claimedByPatientUid = "",
                claimedCircleId = "",
                expiresAt = expiry
            )
            invitesCol().document(chosenCode).set(invite.toCaregiverDraftCreateMap()).await()
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "circle_invites")
            Result.failure(e)
        }
    }

    fun observeMyCaregiverDraftInvites(uid: String): Flow<List<CircleInvite>> =
        invitesCol()
            .whereEqualTo("direction", CareCircleConstants.INVITE_DIR_CAREGIVER_TO_PATIENT)
            .whereEqualTo("caregiverUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(CircleInvite::class.java, estimate) }
                    .filter { it.active && !it.consumed && !it.isExpired() }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    /**
     * Looks up a caregiver-first invite code with rate-limiting and expiry checks for Patient review.
     */
    suspend fun lookupCaregiverDraftInvite(rawCode: String): Result<CircleInvite> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val code = CareCircleConstants.normalizeInviteCode(rawCode)
        if (!CareCircleConstants.isValidInviteCode(code)) {
            return Result.failure(IllegalArgumentException("Please enter a valid 6-character invite code."))
        }
        return try {
            checkRateLimitOrThrow(uid)
            val snap = invitesCol().document(code).get().await()
            if (!snap.exists()) {
                recordFailedInviteAttempt(uid)
                return Result.failure(IllegalArgumentException("No family invite found for code $code. Please double-check the 6 characters."))
            }
            val invite = snap.toObject(CircleInvite::class.java, estimate)
                ?: return Result.failure(IllegalArgumentException("Invite code is invalid."))
            if (invite.direction != CareCircleConstants.INVITE_DIR_CAREGIVER_TO_PATIENT) {
                return Result.failure(IllegalArgumentException("This is a Patient Care Circle code meant for a Caregiver to enter in Caregiver Mode."))
            }
            if (invite.caregiverUid == uid) {
                return Result.failure(IllegalArgumentException("This is your own Caregiver invite. Share it with your loved one's separate Google account on their phone."))
            }
            if (!invite.active || invite.consumed) {
                return Result.failure(IllegalArgumentException("This invite link has already been used or canceled. Ask your caregiver for a fresh invite."))
            }
            if (invite.isExpired()) {
                return Result.failure(IllegalArgumentException("This invite expired after 72 hours for security. Ask your caregiver to send a new link."))
            }
            resetInviteRateLimit(uid)
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Patient explicitly approves a Caregiver-first invite:
     * 1. Marks the invite consumed & claimed by this patient.
     * 2. Creates or updates `care_circles/{patientUid}` with the approved caregiver in `memberUids` & `caregiverUids`.
     * 3. Ensures the patient's user profile is set to `patient`.
     */
    suspend fun approveCaregiverDraftAsPatient(
        invite: CircleInvite,
        patientName: String,
        patientPhone: String = "",
        breakfastHour: Int = 8,
        breakfastMinute: Int = 0,
        lunchHour: Int = 13,
        lunchMinute: Int = 0,
        dinnerHour: Int = 20,
        dinnerMinute: Int = 0
    ): Result<CareCircle> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (invite.caregiverUid.isBlank() || invite.caregiverUid == uid) {
            return Result.failure(IllegalArgumentException("Invalid caregiver invite."))
        }
        val safePatientName = patientName.trim().ifBlank { invite.patientName }.ifBlank { currentDisplayName() }.take(100)
        val safeCaregiverName = invite.caregiverName.trim().ifBlank { "Family Caregiver" }.take(100)
        val circlePath = "care_circles/$uid"
        return try {
            // 1. Claim the caregiver-first invite (enforces non-expired, single-use in firestore.rules)
            invitesCol().document(invite.code).update(
                mapOf(
                    "active" to false,
                    "consumed" to true,
                    "claimedByPatientUid" to uid,
                    "claimedCircleId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Create or update the patient's own Care Circle with approved caregiver
            val circleRef = circlesCol().document(uid)
            val snap = circleRef.get().await()
            val circle: CareCircle = if (snap.exists()) {
                val existing = snap.toObject(CareCircle::class.java, estimate)
                val mergedMembers = ((existing?.memberUids ?: listOf(uid)) + uid + invite.caregiverUid).distinct().take(12)
                val mergedCaregivers = ((existing?.caregiverUids ?: emptyList()) + invite.caregiverUid).distinct().take(10)
                val mergedNames = (existing?.caregiverNames ?: emptyMap()).toMutableMap().apply {
                    put(invite.caregiverUid, safeCaregiverName)
                }
                circleRef.update(
                    mapOf(
                        "patientName" to safePatientName,
                        "memberUids" to mergedMembers,
                        "caregiverUids" to mergedCaregivers,
                        "caregiverNames" to mergedNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                (existing ?: CareCircle(id = uid, patientUid = uid)).copy(
                    id = uid,
                    patientName = safePatientName,
                    memberUids = mergedMembers,
                    caregiverUids = mergedCaregivers,
                    caregiverNames = mergedNames
                )
            } else {
                val patientInviteCode = allocateUniquePatientInviteCode(uid, safePatientName)
                val newCircle = CareCircle(
                    id = uid,
                    patientUid = uid,
                    patientName = safePatientName,
                    patientPhone = patientPhone.trim().take(32),
                    inviteCode = patientInviteCode,
                    memberUids = listOf(uid, invite.caregiverUid),
                    caregiverUids = listOf(invite.caregiverUid),
                    caregiverNames = mapOf(invite.caregiverUid to safeCaregiverName),
                    remindersPaused = false,
                    breakfastHour = breakfastHour.coerceIn(0, 23),
                    breakfastMinute = breakfastMinute.coerceIn(0, 59),
                    lunchHour = lunchHour.coerceIn(0, 23),
                    lunchMinute = lunchMinute.coerceIn(0, 59),
                    dinnerHour = dinnerHour.coerceIn(0, 23),
                    dinnerMinute = dinnerMinute.coerceIn(0, 59)
                )
                circleRef.set(newCircle.toCreateMap()).await()
                newCircle
            }

            updateUserRole(CareCircleConstants.ROLE_PATIENT, uid)
            Result.success(circle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, circlePath)
            Result.failure(e)
        }
    }

    // ─── Patient Care Circle Lifecycle & 6-Char Invite Codes ─────────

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
            val code = allocateUniquePatientInviteCode(uid, safeName)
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

    private suspend fun allocateUniquePatientInviteCode(patientUid: String, patientName: String): String {
        val expiry = CareCircleConstants.defaultInviteExpiry()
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
                    direction = CareCircleConstants.INVITE_DIR_PATIENT_TO_CAREGIVER,
                    active = true,
                    consumed = false,
                    expiresAt = expiry
                )
                inviteRef.set(invite.toPatientInviteCreateMap()).await()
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
                direction = CareCircleConstants.INVITE_DIR_PATIENT_TO_CAREGIVER,
                active = true,
                consumed = false,
                expiresAt = expiry
            ).toPatientInviteCreateMap()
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
            val newCode = allocateUniquePatientInviteCode(uid, safeName)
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
            val circleRef = circlesCol().document(uid)
            circleRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(caregiverUid),
                    "caregiverUids" to FieldValue.arrayRemove(caregiverUid),
                    "caregiverNames.$caregiverUid" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Clean up any prior join_request doc so re-requesting requires a new code
            runCatching { joinRequestsCol(uid).document(caregiverUid).delete().await() }
            // Immediately backfill subcollection memberUids so queries stay clean
            val remainingMembers = getMemberUidsForPatientCircle()
            backfillMemberUids(remainingMembers)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ─── Consent-Gated Join Requests (6-Char Fallback Flow) ──────────

    /**
     * Submits a rate-limited, consent-gated Caregiver join request for a Patient's 6-character code.
     * Caregiver CANNOT access any patient data until the patient explicitly approves the request.
     */
    suspend fun submitJoinRequestByCode(
        rawCode: String,
        caregiverDisplayName: String = ""
    ): Result<JoinCodeOutcome> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val code = CareCircleConstants.normalizeInviteCode(rawCode)
        if (!CareCircleConstants.isValidInviteCode(code)) {
            return Result.failure(IllegalArgumentException("Please enter a valid 6-character Care Circle code."))
        }
        val invitePath = "circle_invites/$code"
        return try {
            checkRateLimitOrThrow(uid)

            val inviteSnap = invitesCol().document(code).get().await()
            if (!inviteSnap.exists()) {
                recordFailedInviteAttempt(uid)
                return Result.failure(IllegalArgumentException("No Care Circle found with code $code. Please check the letters and try again."))
            }
            val invite = inviteSnap.toObject(CircleInvite::class.java, estimate)
                ?: return Result.failure(IllegalArgumentException("Invite code is invalid."))

            if (invite.direction == CareCircleConstants.INVITE_DIR_CAREGIVER_TO_PATIENT) {
                return Result.failure(IllegalArgumentException("This is a Caregiver-created setup link meant for the Patient to open in Patient Mode."))
            }
            if (!invite.active) {
                return Result.failure(IllegalArgumentException("This Care Circle code has been refreshed. Ask your loved one for the latest code."))
            }
            if (invite.isExpired()) {
                return Result.failure(IllegalArgumentException("This Care Circle code expired after 72 hours. Ask your loved one to tap Refresh Code in Settings."))
            }
            if (invite.patientUid == uid) {
                return Result.failure(IllegalArgumentException("That is your own Patient Care Circle code. Caregiver Mode connects to a loved one's separate Google account — switch to Patient Mode to manage your own circle, or sign in with a second Google account to join as a caregiver."))
            }

            // If already an approved member, go straight in
            val circleRef = circlesCol().document(invite.circleId)
            val alreadyMember = runCatching { circleRef.get().await() }.getOrNull()
            if (alreadyMember != null && alreadyMember.exists()) {
                val existingCircle = alreadyMember.toObject(CareCircle::class.java, estimate)
                if (existingCircle != null && uid in existingCircle.memberUids) {
                    resetInviteRateLimit(uid)
                    updateUserRole(CareCircleConstants.ROLE_CAREGIVER, existingCircle.id)
                    return Result.success(JoinCodeOutcome.AlreadyMember(existingCircle))
                }
            }

            val safeName = caregiverDisplayName.trim().ifBlank { currentDisplayName() }.take(100)
            val req = JoinRequest(
                id = uid,
                circleId = invite.circleId,
                caregiverUid = uid,
                caregiverName = safeName,
                caregiverEmail = currentEmail().take(160),
                inviteCode = code,
                status = CareCircleConstants.JOIN_STATUS_PENDING
            )
            joinRequestsCol(invite.circleId).document(uid).set(req.toCreateMap()).await()
            resetInviteRateLimit(uid)
            updateUserRole(CareCircleConstants.ROLE_CAREGIVER)
            Result.success(
                JoinCodeOutcome.RequestPendingApproval(
                    circleId = invite.circleId,
                    patientName = invite.patientName.ifBlank { "your loved one" },
                    code = code
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, invitePath)
            Result.failure(e)
        }
    }

    fun observePendingJoinRequests(patientUid: String): Flow<List<JoinRequest>> =
        joinRequestsCol(patientUid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(JoinRequest::class.java, estimate) }
                    .filter { it.status == CareCircleConstants.JOIN_STATUS_PENDING }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun approveJoinRequest(request: JoinRequest): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val circlePath = "care_circles/$uid"
        return try {
            val circleRef = circlesCol().document(uid)
            val snap = circleRef.get().await()
            val existing = snap.toObject(CareCircle::class.java, estimate)
                ?: return Result.failure(IllegalStateException("Care Circle not initialized yet."))
            val newMembers = (existing.memberUids + uid + request.caregiverUid).distinct().take(12)
            val newCaregivers = (existing.caregiverUids + request.caregiverUid).distinct().take(10)
            val newNames = existing.caregiverNames.toMutableMap().apply {
                put(request.caregiverUid, request.caregiverName.ifBlank { "Family Caregiver" }.take(100))
            }

            circleRef.update(
                mapOf(
                    "memberUids" to newMembers,
                    "caregiverUids" to newCaregivers,
                    "caregiverNames" to newNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            joinRequestsCol(uid).document(request.caregiverUid).update(
                mapOf(
                    "status" to CareCircleConstants.JOIN_STATUS_APPROVED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            backfillMemberUids(newMembers)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, circlePath)
            Result.failure(e)
        }
    }

    suspend fun declineJoinRequest(caregiverUid: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles/$uid/join_requests/$caregiverUid"
        return try {
            joinRequestsCol(uid).document(caregiverUid).update(
                mapOf(
                    "status" to CareCircleConstants.JOIN_STATUS_DECLINED,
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

    suspend fun syncCaregiverAlertStatusToCircles(
        tier: String,
        trialEndsAtMillis: Long
    ): Result<Unit> {
        val uid = currentUserIdOrNull() ?: return Result.success(Unit)
        val safeTier = tier.takeIf { it in listOf("free", "trial", "gold") } ?: "trial"
        return try {
            val circlesSnap = circlesCol().whereArrayContains("memberUids", uid).get().await()
            val caregiverCircles = circlesSnap.documents
                .mapNotNull { it.toObject(CareCircle::class.java, estimate) }
                .filter { it.patientUid != uid && uid in it.caregiverUids }

            val entry = mapOf(
                "tier" to safeTier,
                "trialEndsAtMillis" to trialEndsAtMillis.coerceAtLeast(0L),
                "updatedAtMillis" to System.currentTimeMillis()
            )
            for (circle in caregiverCircles) {
                runCatching {
                    circlesCol().document(circle.id).update(
                        mapOf(
                            "caregiverAlertStatus.$uid" to entry,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchCaregiverCirclesWithSyncTimestamps(): Result<List<Pair<CareCircle, Long?>>> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "care_circles"
        return try {
            val circlesSnap = circlesCol().whereArrayContains("memberUids", uid).get().await()
            val caregiverCircles = circlesSnap.documents
                .mapNotNull { it.toObject(CareCircle::class.java, estimate) }
                .filter { it.patientUid != uid }
            val result = caregiverCircles.map { circle ->
                val liveSnap = runCatching {
                    liveSyncDoc(circle.id).get().await().toObject(LiveSyncSnapshot::class.java, estimate)
                }.getOrNull()
                val latestSyncMs = listOfNotNull(
                    liveSnap?.updatedAt?.toDate()?.time,
                    circle.lastActiveAt?.toDate()?.time
                ).maxOrNull()
                circle to latestSyncMs
            }
            Result.success(result)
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
