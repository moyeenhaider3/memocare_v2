package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.PairingDirection
import com.example.analytics.ReminderCreateSource
import com.example.data.ConfirmationLog
import com.example.data.Reminder
import com.example.data.ReminderRepository
import com.example.data.RoutineShiftSnapshot
import com.example.data.UndoSnapshot
import com.example.firebase.CareCircle
import com.example.firebase.CircleInvite
import com.example.firebase.DraftReminderItem
import com.example.firebase.FamilyNote
import com.example.firebase.FirestoreErrorHandler
import com.example.firebase.JoinRequest
import com.example.firebase.OperationType
import com.example.ui.components.ConfirmedTemplateStep
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.TimeFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class MemoCarePrefsState(
    val userName: String = "",
    val userPhone: String = "",
    val caregiverName: String = "",
    val themeMode: MemoCareThemeMode = MemoCareThemeMode.WARM_LIGHT,
    val textSize: String = "Large",
    val ttsEnabled: Boolean = true,
    val ttsSlowSpeed: Boolean = true,
    val snoozeDuration: Int = 10,
    val escalationDelay: Int = 5,
    val mealWakeup: String = "07:00",
    val mealBreakfast: String = "08:00",
    val mealLunch: String = "13:00",
    val mealDinner: String = "20:00",
    val mealSleep: String = "22:00",
    val onboardingComplete: Boolean = false,
    val isPausedToday: Boolean = false,
    val todayShifts: Map<String, String> = emptyMap()
)

sealed class UiFeedbackEvent {
    data class ActionWithUndo(val snapshot: UndoSnapshot) : UiFeedbackEvent()
    data class ShiftWithUndo(val snapshot: RoutineShiftSnapshot, val message: String) : UiFeedbackEvent()
    data class Message(val text: String) : UiFeedbackEvent()
}

data class ChainTreeNode(
    val reminder: Reminder,
    val depth: Int,
    val parentName: String?,
    val children: List<ChainTreeNode>
)

class CareViewModel(
    val repository: ReminderRepository,
    private val appContext: Context
) : ViewModel() {

    val allReminders: StateFlow<List<Reminder>> = repository.allReminders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val allLogs: StateFlow<List<ConfirmationLog>> = repository.allLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _prefsState = MutableStateFlow(readPrefsState())
    val prefsState: StateFlow<MemoCarePrefsState> = _prefsState.asStateFlow()

    private val _feedback = MutableSharedFlow<UiFeedbackEvent>(extraBufferCapacity = 8)
    val feedback = _feedback.asSharedFlow()

    private val _patientCircle = MutableStateFlow<CareCircle?>(null)
    val patientCircle: StateFlow<CareCircle?> = _patientCircle.asStateFlow()

    private val _activeFamilyNotes = MutableStateFlow<List<FamilyNote>>(emptyList())
    val activeFamilyNotes: StateFlow<List<FamilyNote>> = _activeFamilyNotes.asStateFlow()

    private val _pendingJoinRequests = MutableStateFlow<List<JoinRequest>>(emptyList())
    val pendingJoinRequests: StateFlow<List<JoinRequest>> = _pendingJoinRequests.asStateFlow()

    private val _pendingDraftInvite = MutableStateFlow<CircleInvite?>(null)
    val pendingDraftInvite: StateFlow<CircleInvite?> = _pendingDraftInvite.asStateFlow()

    private val _inviteLookupError = MutableStateFlow<String?>(null)
    val inviteLookupError: StateFlow<String?> = _inviteLookupError.asStateFlow()

    private val _careCircleBusy = MutableStateFlow(false)
    val careCircleBusy: StateFlow<Boolean> = _careCircleBusy.asStateFlow()

    private var boundUid: String? = null
    private var circleSyncJob: Job? = null
    private var reminderSyncJob: Job? = null
    private var notesSyncJob: Job? = null
    private var joinReqSyncJob: Job? = null
    private var lastKnownMembers: Set<String> = emptySet()

    init {
        onAppForegrounded()
    }

    fun onAppForegrounded() {
        viewModelScope.launch {
            repository.performDailyResetIfNeeded()
            refreshPrefs()
        }
    }

    internal fun seedCloudStateForTesting(
        circle: CareCircle? = null,
        notes: List<FamilyNote> = emptyList(),
        joinRequests: List<JoinRequest> = emptyList(),
        prefsOverride: MemoCarePrefsState? = null
    ) {
        _patientCircle.value = circle
        _activeFamilyNotes.value = notes
        _pendingJoinRequests.value = joinRequests
        if (prefsOverride != null) {
            _prefsState.value = prefsOverride
        }
    }

    /**
     * Binds live two-way Care Circle sync for the signed-in Patient UID.
     * Ensures the patient's Care Circle + 6-char invite code exists, pushes local schedules,
     * listens for caregiver remote routine edits, shared meal/pause changes, and gentle Family Notes.
     */
    fun bindPatientCloudSync(uid: String) {
        if (boundUid == uid && circleSyncJob?.isActive == true) return
        detachCloudSync()
        boundUid = uid

        viewModelScope.launch {
            val prefs = _prefsState.value
            val (bh, bm) = parseHourMin(prefs.mealBreakfast, 8, 0)
            val (lh, lm) = parseHourMin(prefs.mealLunch, 13, 0)
            val (dh, dm) = parseHourMin(prefs.mealDinner, 20, 0)

            val ensureRes = repository.firestoreRepo.ensurePatientCircle(
                patientName = prefs.userName,
                patientPhone = prefs.userPhone,
                breakfastHour = bh,
                breakfastMinute = bm,
                lunchHour = lh,
                lunchMinute = lm,
                dinnerHour = dh,
                dinnerMinute = dm
            )
            ensureRes.onSuccess { circle ->
                _patientCircle.value = circle
                lastKnownMembers = circle.memberUids.toSet()
                if (prefs.userName.isBlank() && circle.patientName.isNotBlank()) {
                    repository.editPrefs { putString("user_name", circle.patientName) }
                    refreshPrefs()
                }
                repository.syncManager.pushAllLocalRemindersAndLiveSnapshot()
            }.onFailure { error ->
                _feedback.tryEmit(UiFeedbackEvent.Message(FirestoreErrorHandler.friendlyMessage(error)))
            }

            // 1. Observe Care Circle doc for new/removed caregivers & remote meal/pause changes
            circleSyncJob = launch {
                repository.firestoreRepo.observeCircle(uid)
                    .catch { error ->
                        val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                        if (error is CancellationException && fsEx == null) throw error
                        FirestoreErrorHandler.handleFirestoreError(error, OperationType.GET, "care_circles/$uid")
                    }
                    .collect { circle ->
                        if (circle == null) return@collect
                        _patientCircle.value = circle

                        // Backfill memberUids on subcollections whenever Care Circle membership changes
                        val currentMembers = circle.memberUids.toSet()
                        if (currentMembers != lastKnownMembers) {
                            lastKnownMembers = currentMembers
                            repository.firestoreRepo.backfillMemberUids(circle.memberUids)
                        }

                        // Sync remote caregiver pause/meal changes into local alarms
                        if (repository.syncManager.applyRemoteCircleSettings(circle)) {
                            refreshPrefs()
                            repository.recalculateAllScheduledTimes()
                        }
                    }
            }

            // 2. Observe two-way remote routine changes from caregivers
            reminderSyncJob = launch {
                repository.firestoreRepo.observeReminders(uid, uid)
                    .catch { error ->
                        val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                        if (error is CancellationException && fsEx == null) throw error
                        FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$uid/reminders")
                    }
                    .collect { remoteList ->
                        repository.syncManager.applyRemoteRemindersToLocal(
                            remoteReminders = remoteList,
                            recalculateTime = { rem -> repository.calculateSingleScheduledTime(rem) },
                            isPausedToday = { repository.isPausedForToday() }
                        )
                    }
            }

            // 3. Observe Gentle Family Notes for Today screen banner
            notesSyncJob = launch {
                repository.firestoreRepo.observeNotes(uid, uid)
                    .catch { error ->
                        val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                        if (error is CancellationException && fsEx == null) throw error
                        FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$uid/notes")
                    }
                    .collect { notes ->
                        _activeFamilyNotes.value = notes.filter { !it.dismissed }
                    }
            }

            // 4. Observe pending Caregiver join requests for explicit patient consent
            joinReqSyncJob = launch {
                repository.firestoreRepo.observePendingJoinRequests(uid)
                    .catch { error ->
                        val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                        if (error is CancellationException && fsEx == null) throw error
                        FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$uid/join_requests")
                    }
                    .collect { reqs ->
                        _pendingJoinRequests.value = reqs
                    }
            }
        }
    }

    fun detachCloudSync() {
        circleSyncJob?.cancel()
        reminderSyncJob?.cancel()
        notesSyncJob?.cancel()
        joinReqSyncJob?.cancel()
        circleSyncJob = null
        reminderSyncJob = null
        notesSyncJob = null
        joinReqSyncJob = null
        boundUid = null
        lastKnownMembers = emptySet()
        _pendingJoinRequests.value = emptyList()
    }

    override fun onCleared() {
        detachCloudSync()
        super.onCleared()
    }

    fun refreshPrefs() {
        _prefsState.value = readPrefsState()
    }

    private fun readPrefsState(): MemoCarePrefsState {
        return MemoCarePrefsState(
            userName = repository.getPrefString("user_name", ""),
            userPhone = repository.getPrefString("user_phone", ""),
            caregiverName = repository.getPrefString("caregiver_name", ""),
            themeMode = repository.getThemeMode(),
            textSize = repository.getPrefString("text_size", "Large"),
            ttsEnabled = repository.getPrefBoolean("tts_enabled", true),
            ttsSlowSpeed = repository.getPrefBoolean("tts_slow_speed", true),
            snoozeDuration = repository.getPrefInt("snooze_duration", 10),
            escalationDelay = repository.getPrefInt("escalation_delay", 5),
            mealWakeup = repository.getPrefString("meal_wakeup", "07:00"),
            mealBreakfast = repository.getPrefString("meal_breakfast", "08:00"),
            mealLunch = repository.getPrefString("meal_lunch", "13:00"),
            mealDinner = repository.getPrefString("meal_dinner", "20:00"),
            mealSleep = repository.getPrefString("meal_sleep", "22:00"),
            onboardingComplete = repository.getPrefBoolean("onboarding_complete", false),
            isPausedToday = repository.isPausedForToday(),
            todayShifts = repository.getAllTodayShifts()
        )
    }

    fun markReminderAction(reminderId: Int, action: String, reasonNote: String = "") {
        viewModelScope.launch {
            val snapshot = repository.confirmReminder(reminderId, action, reasonNote)
            refreshPrefs()
            if (snapshot != null) {
                _feedback.tryEmit(UiFeedbackEvent.ActionWithUndo(snapshot))
            }
        }
    }

    fun undoReminderAction(snapshot: UndoSnapshot) {
        viewModelScope.launch {
            repository.undoAction(snapshot)
            refreshPrefs()
            _feedback.tryEmit(UiFeedbackEvent.Message("Undone"))
        }
    }

    fun overridePausedChild(reminderId: Int, name: String) {
        viewModelScope.launch {
            repository.overridePausedChild(reminderId)
            _feedback.tryEmit(UiFeedbackEvent.Message("$name is ready now"))
        }
    }

    fun triggerMealShiftNow(anchorEvent: String) {
        viewModelScope.launch {
            val snap = repository.triggerRoutineAnchorNow(anchorEvent)
            refreshPrefs()
            val label = TimeFormatters.anchorLabel(anchorEvent)
            val count = snap.previousReminders.size
            val msg = if (count == 0) {
                "$label logged for today"
            } else {
                "Adjusted $count $label reminder${if (count == 1) "" else "s"} for today"
            }
            _feedback.tryEmit(UiFeedbackEvent.ShiftWithUndo(snap, msg))
        }
    }

    fun undoMealShift(snapshot: RoutineShiftSnapshot) {
        viewModelScope.launch {
            repository.undoRoutineShift(snapshot)
            refreshPrefs()
            _feedback.tryEmit(UiFeedbackEvent.Message("Restored normal routine times"))
        }
    }

    fun resetMealShift(anchorEvent: String) {
        viewModelScope.launch {
            repository.resetRoutineShift(anchorEvent)
            refreshPrefs()
            _feedback.tryEmit(UiFeedbackEvent.Message("Restored ${TimeFormatters.anchorLabel(anchorEvent)} time"))
        }
    }

    fun setPausedToday(paused: Boolean) {
        viewModelScope.launch {
            repository.setPausedForToday(paused)
            refreshPrefs()
            _feedback.tryEmit(
                UiFeedbackEvent.Message(
                    if (paused) "All alerts paused for today. Resumes tomorrow."
                    else "Alerts resumed for today."
                )
            )
        }
    }

    fun toggleReminderActive(reminderId: Int, active: Boolean) {
        viewModelScope.launch {
            repository.toggleReminderActive(reminderId, active)
        }
    }

    fun deleteReminder(reminderId: Int, deleteChildren: Boolean) {
        viewModelScope.launch {
            repository.deleteReminderSafely(reminderId, deleteChildren)
            _feedback.tryEmit(UiFeedbackEvent.Message("Reminder deleted"))
        }
    }

    fun installConfirmedTemplate(steps: List<ConfirmedTemplateStep>, templateTitle: String) {
        viewModelScope.launch {
            val added = repository.installConfirmedTemplateSteps(steps)
            if (added > 0) {
                MemoCareAnalytics.trackFirstReminderCreated(appContext, ReminderCreateSource.TEMPLATE)
            }
            val msg = if (added > 0) {
                "Added $added reminder${if (added == 1) "" else "s"} from $templateTitle"
            } else {
                "Those reminders are already in your routines"
            }
            _feedback.tryEmit(UiFeedbackEvent.Message(msg))
        }
    }

    fun createOnboardingFirstReminder(
        name: String,
        category: String = "Medical",
        anchorEvent: String = "None",
        time24: String = "08:00",
        direction: String = "Fixed",
        offsetMinutes: Int = 0,
        notes: String = "",
        onCreated: () -> Unit = {}
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch {
            val rem = Reminder(
                name = cleanName,
                type = category.ifBlank { "Medical" },
                notes = notes.trim(),
                anchorEvent = anchorEvent,
                anchorTime = time24,
                direction = direction,
                offsetMinutes = offsetMinutes,
                isChainStart = true,
                repeatDays = "1,2,3,4,5,6,7",
                isActive = true
            )
            repository.insertReminder(rem)
            MemoCareAnalytics.trackFirstReminderCreated(appContext, ReminderCreateSource.ONBOARDING)
            onCreated()
        }
    }

    fun lookupCaregiverDraftInvite(code: String, onFound: (CircleInvite) -> Unit = {}) {
        viewModelScope.launch {
            _careCircleBusy.value = true
            _inviteLookupError.value = null
            val res = repository.firestoreRepo.lookupCaregiverDraftInvite(code)
            _careCircleBusy.value = false
            res.onSuccess { invite ->
                _pendingDraftInvite.value = invite
                onFound(invite)
            }.onFailure { err ->
                _inviteLookupError.value = FirestoreErrorHandler.friendlyMessage(err)
            }
        }
    }

    fun clearPendingDraftInvite() {
        _pendingDraftInvite.value = null
        _inviteLookupError.value = null
    }

    fun approveCaregiverDraftInvite(
        invite: CircleInvite,
        approvedDrafts: List<DraftReminderItem>,
        patientName: String,
        onApproved: () -> Unit
    ) {
        viewModelScope.launch {
            _careCircleBusy.value = true
            _inviteLookupError.value = null
            val prefs = _prefsState.value
            val cleanName = patientName.trim().ifBlank { invite.patientName }.ifBlank { prefs.userName }
            val (bh, bm) = parseHourMin(prefs.mealBreakfast, 8, 0)
            val (lh, lm) = parseHourMin(prefs.mealLunch, 13, 0)
            val (dh, dm) = parseHourMin(prefs.mealDinner, 20, 0)

            val res = repository.firestoreRepo.approveCaregiverDraftAsPatient(
                invite = invite,
                patientName = cleanName,
                patientPhone = prefs.userPhone,
                breakfastHour = bh,
                breakfastMinute = bm,
                lunchHour = lh,
                lunchMinute = lm,
                dinnerHour = dh,
                dinnerMinute = dm
            )
            res.onSuccess { circle ->
                if (cleanName.isNotBlank()) {
                    repository.editPrefs { putString("user_name", cleanName) }
                }
                val importedCount = repository.importApprovedDraftReminders(approvedDrafts, invite.caregiverName)
                if (importedCount > 0) {
                    MemoCareAnalytics.trackFirstReminderCreated(appContext, ReminderCreateSource.CAREGIVER_DRAFT)
                }
                MemoCareAnalytics.trackPairingDone(appContext, PairingDirection.CAREGIVER_FIRST)
                _patientCircle.value = circle
                _pendingDraftInvite.value = null
                refreshPrefs()
                repository.syncManager.pushAllLocalRemindersAndLiveSnapshot()
                _feedback.tryEmit(
                    UiFeedbackEvent.Message("Connected with ${invite.caregiverName.ifBlank { "your caregiver" }}!")
                )
                onApproved()
            }.onFailure { err ->
                _inviteLookupError.value = FirestoreErrorHandler.friendlyMessage(err)
            }
            _careCircleBusy.value = false
        }
    }

    fun approveJoinRequest(request: JoinRequest) {
        viewModelScope.launch {
            _careCircleBusy.value = true
            repository.firestoreRepo.approveJoinRequest(request)
                .onSuccess {
                    MemoCareAnalytics.trackPairingDone(appContext, PairingDirection.PATIENT_FIRST)
                    _feedback.tryEmit(
                        UiFeedbackEvent.Message("Approved ${request.caregiverName.ifBlank { "caregiver" }} to join your Care Circle")
                    )
                }
                .onFailure {
                    _feedback.tryEmit(UiFeedbackEvent.Message(FirestoreErrorHandler.friendlyMessage(it)))
                }
            _careCircleBusy.value = false
        }
    }

    fun declineJoinRequest(request: JoinRequest) {
        viewModelScope.launch {
            _careCircleBusy.value = true
            repository.firestoreRepo.declineJoinRequest(request.caregiverUid)
                .onSuccess {
                    _feedback.tryEmit(
                        UiFeedbackEvent.Message("Declined request from ${request.caregiverName.ifBlank { "caregiver" }}")
                    )
                }
                .onFailure {
                    _feedback.tryEmit(UiFeedbackEvent.Message(FirestoreErrorHandler.friendlyMessage(it)))
                }
            _careCircleBusy.value = false
        }
    }

    fun updateThemeMode(mode: MemoCareThemeMode) {
        repository.editPrefs {
            putString("theme_mode", mode.prefValue)
            putBoolean("contrast_mode", mode == MemoCareThemeMode.HIGH_CONTRAST)
        }
        refreshPrefs()
    }

    fun updateTextSize(size: String) {
        repository.editPrefs { putString("text_size", size) }
        refreshPrefs()
    }

    fun updateTtsSettings(enabled: Boolean? = null, slowSpeed: Boolean? = null) {
        repository.editPrefs {
            enabled?.let { putBoolean("tts_enabled", it) }
            slowSpeed?.let { putBoolean("tts_slow_speed", it) }
        }
        refreshPrefs()
    }

    fun updatePatientCareProfile(userName: String, userPhone: String) {
        val cleanName = userName.trim()
        val cleanPhone = userPhone.trim()
        repository.editPrefs {
            putString("user_name", cleanName)
            putString("user_phone", cleanPhone)
        }
        refreshPrefs()
        viewModelScope.launch {
            _careCircleBusy.value = true
            val inviteCode = _patientCircle.value?.inviteCode.orEmpty()
            repository.firestoreRepo.updateUserPreferences(displayName = cleanName, phoneNumber = cleanPhone)
            repository.firestoreRepo.updatePatientCircleProfile(cleanName, cleanPhone, inviteCode)
                .onSuccess {
                    repository.syncManager.pushLiveSnapshot()
                    _feedback.tryEmit(UiFeedbackEvent.Message("Care Circle profile saved"))
                }
                .onFailure {
                    _feedback.tryEmit(UiFeedbackEvent.Message(FirestoreErrorHandler.friendlyMessage(it)))
                }
            _careCircleBusy.value = false
        }
    }

    fun regenerateCareCircleCode() {
        if (_careCircleBusy.value) return
        val currentCode = _patientCircle.value?.inviteCode.orEmpty()
        val name = _prefsState.value.userName
        viewModelScope.launch {
            _careCircleBusy.value = true
            repository.firestoreRepo.regenerateInviteCode(currentCode, name)
                .onSuccess { newCode ->
                    _feedback.tryEmit(UiFeedbackEvent.Message("New Care Circle code ready: $newCode"))
                }
                .onFailure {
                    _feedback.tryEmit(UiFeedbackEvent.Message(FirestoreErrorHandler.friendlyMessage(it)))
                }
            _careCircleBusy.value = false
        }
    }

    fun removeCaregiver(caregiverUid: String, caregiverName: String) {
        viewModelScope.launch {
            _careCircleBusy.value = true
            repository.firestoreRepo.removeCaregiverFromCircle(caregiverUid)
                .onSuccess {
                    _feedback.tryEmit(UiFeedbackEvent.Message("Removed $caregiverName from your Care Circle"))
                }
                .onFailure {
                    _feedback.tryEmit(UiFeedbackEvent.Message(FirestoreErrorHandler.friendlyMessage(it)))
                }
            _careCircleBusy.value = false
        }
    }

    fun dismissFamilyNote(noteId: String) {
        viewModelScope.launch {
            repository.firestoreRepo.dismissFamilyNote(noteId)
        }
    }

    fun updateTimingPrefs(snoozeMinutes: Int, escalationMinutes: Int) {
        repository.editPrefs {
            putInt("snooze_duration", snoozeMinutes)
            putInt("escalation_delay", escalationMinutes)
        }
        refreshPrefs()
    }

    fun updateMealTime(prefKey: String, newTime24: String) {
        repository.editPrefs { putString(prefKey, newTime24) }
        refreshPrefs()
        viewModelScope.launch {
            repository.recalculateAllScheduledTimes()
            repository.syncMealTimesToCircle()
        }
    }

    fun completeOnboarding() {
        repository.editPrefs { putBoolean("onboarding_complete", true) }
        refreshPrefs()
    }

    fun clearAllLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            _feedback.tryEmit(UiFeedbackEvent.Message("Log history cleared"))
        }
    }

    private fun parseHourMin(time24: String, defH: Int, defM: Int): Pair<Int, Int> {
        val parts = time24.split(":")
        return if (parts.size == 2) {
            (parts[0].toIntOrNull() ?: defH) to (parts[1].toIntOrNull() ?: defM)
        } else defH to defM
    }

    companion object {
        /** Builds true recursive chains of any depth (2, 3, 4+ steps) safely without cycles. */
        fun buildChainTrees(reminders: List<Reminder>): List<ChainTreeNode> {
            val byId = reminders.associateBy { it.id }
            val childrenByParent = reminders
                .filter { it.parentId != null && byId.containsKey(it.parentId) }
                .groupBy { it.parentId!! }

            val roots = reminders
                .filter { it.parentId == null || !byId.containsKey(it.parentId) }
                .sortedWith(
                    compareBy<Reminder> { TimeFormatters.minutesOfDay(it.scheduledTime) ?: Int.MAX_VALUE }
                        .thenBy { it.id }
                )

            fun buildNode(rem: Reminder, depth: Int, visited: MutableSet<Int>): ChainTreeNode {
                visited.add(rem.id)
                val kids = childrenByParent[rem.id]
                    .orEmpty()
                    .filter { !visited.contains(it.id) }
                    .sortedBy { it.offsetMinutes }
                    .map { child -> buildNode(child, depth + 1, visited) }
                val parentName = rem.parentId?.let { byId[it]?.name }
                return ChainTreeNode(
                    reminder = rem,
                    depth = depth,
                    parentName = parentName,
                    children = kids
                )
            }

            val visited = mutableSetOf<Int>()
            return roots.map { root -> buildNode(root, 0, visited) }
        }

        fun flattenTree(nodes: List<ChainTreeNode>): List<ChainTreeNode> {
            val out = mutableListOf<ChainTreeNode>()
            fun walk(node: ChainTreeNode) {
                out.add(node)
                node.children.forEach { walk(it) }
            }
            nodes.forEach { walk(it) }
            return out
        }

        fun factory(repository: ReminderRepository, appContext: Context): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CareViewModel(repository, appContext.applicationContext) as T
                }
            }
        }
    }
}
