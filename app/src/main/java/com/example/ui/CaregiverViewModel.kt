package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.firebase.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class CaregiverUiState(
    val isLoading: Boolean = true,
    val circles: List<CareCircle> = emptyList(),
    val selectedCircleId: String = "",
    val selectedCircle: CareCircle? = null,
    val liveSync: LiveSyncSnapshot? = null,
    val reminders: List<SyncedReminder> = emptyList(),
    val alerts: List<CaregiverAlert> = emptyList(),
    val logs: List<SyncedLog> = emptyList(),
    val notes: List<FamilyNote> = emptyList(),
    val unreadAlertCount: Int = 0,
    val isActionBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class CaregiverViewModel(
    private val appContext: Context,
    private val uid: String,
    private val firestoreRepo: CareCircleFirestoreRepository
) : ViewModel() {

    private val _selectedCircleId = MutableStateFlow("")
    private val _actionBusy = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private val myCirclesFlow: StateFlow<List<CareCircle>> =
        firestoreRepo.observeMyCircles(uid)
            .map { circles -> circles.filter { it.patientUid != uid } }
            .catch { error ->
                val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                if (error is CancellationException && fsEx == null) throw error
                _errorMessage.value = FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles")
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val resolvedCircleIdFlow: Flow<String> = combine(myCirclesFlow, _selectedCircleId) { circles, selected ->
        when {
            selected.isNotBlank() && circles.any { it.id == selected } -> selected
            circles.isNotEmpty() -> circles.first().id
            else -> ""
        }
    }.distinctUntilChanged()

    private val liveSyncFlow: Flow<LiveSyncSnapshot?> = resolvedCircleIdFlow.flatMapLatest { circleId ->
        if (circleId.isBlank()) flowOf(null)
        else firestoreRepo.observeLiveSync(circleId).catch { error ->
            val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
            if (error is CancellationException && fsEx == null) throw error
            FirestoreErrorHandler.handleFirestoreError(error, OperationType.GET, "care_circles/$circleId/sync/live")
            emit(null)
        }
    }

    private val remindersFlow: Flow<List<SyncedReminder>> = resolvedCircleIdFlow.flatMapLatest { circleId ->
        if (circleId.isBlank()) flowOf(emptyList())
        else firestoreRepo.observeReminders(circleId, uid)
            .map { list -> list.filter { !it.deleted } }
            .catch { error ->
                val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                if (error is CancellationException && fsEx == null) throw error
                FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$circleId/reminders")
                emit(emptyList())
            }
    }

    private val alertsFlow: Flow<List<CaregiverAlert>> = resolvedCircleIdFlow.flatMapLatest { circleId ->
        if (circleId.isBlank()) flowOf(emptyList())
        else firestoreRepo.observeAlerts(circleId, uid)
            .onEach { list ->
                val unread = list.filter { !it.acknowledged }
                if (unread.isNotEmpty()) {
                    CaregiverNotificationHelper.notifyNewUnreadAlerts(appContext, unread)
                }
            }
            .catch { error ->
                val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
                if (error is CancellationException && fsEx == null) throw error
                FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$circleId/alerts")
                emit(emptyList())
            }
    }

    private val logsFlow: Flow<List<SyncedLog>> = resolvedCircleIdFlow.flatMapLatest { circleId ->
        if (circleId.isBlank()) flowOf(emptyList())
        else firestoreRepo.observeLogs(circleId, uid).catch { error ->
            val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
            if (error is CancellationException && fsEx == null) throw error
            FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$circleId/logs")
            emit(emptyList())
        }
    }

    private val notesFlow: Flow<List<FamilyNote>> = resolvedCircleIdFlow.flatMapLatest { circleId ->
        if (circleId.isBlank()) flowOf(emptyList())
        else firestoreRepo.observeNotes(circleId, uid).catch { error ->
            val fsEx = FirestoreErrorHandler.extractFirestoreException(error)
            if (error is CancellationException && fsEx == null) throw error
            FirestoreErrorHandler.handleFirestoreError(error, OperationType.LIST, "care_circles/$circleId/notes")
            emit(emptyList())
        }
    }

    private val dataFlow = combine(
        myCirclesFlow,
        resolvedCircleIdFlow,
        liveSyncFlow,
        remindersFlow,
        alertsFlow
    ) { circles, activeId, liveSync, reminders, alerts ->
        CaregiverUiState(
            isLoading = false,
            circles = circles,
            selectedCircleId = activeId,
            selectedCircle = circles.firstOrNull { it.id == activeId },
            liveSync = liveSync,
            reminders = reminders,
            alerts = alerts,
            unreadAlertCount = alerts.count { !it.acknowledged }
        )
    }

    val uiState: StateFlow<CaregiverUiState> = combine(
        dataFlow,
        logsFlow,
        notesFlow,
        _actionBusy,
        _errorMessage,
        _statusBanner
    ) { values ->
        val base = values[0] as CaregiverUiState
        @Suppress("UNCHECKED_CAST")
        val logs = values[1] as List<SyncedLog>
        @Suppress("UNCHECKED_CAST")
        val notes = values[2] as List<FamilyNote>
        val busy = values[3] as Boolean
        val error = values[4] as String?
        val banner = values[5] as String?
        base.copy(
            logs = logs,
            notes = notes,
            isActionBusy = busy,
            errorMessage = error,
            statusBanner = banner
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CaregiverUiState())

    fun selectCircle(circleId: String) {
        _selectedCircleId.value = circleId
        viewModelScope.launch {
            firestoreRepo.updateUserPreferences(activeCircleId = circleId)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
        _errorMessage.value = null
    }

    fun joinCircleByCode(code: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _actionBusy.value = true
            _errorMessage.value = null
            val res = firestoreRepo.joinCircleByCode(code)
            _actionBusy.value = false
            res.onSuccess { circle ->
                _selectedCircleId.value = circle.id
                _statusBanner.value = "Connected to ${circle.patientName}'s Care Circle."
                onSuccess()
            }.onFailure { err ->
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(err)
            }
        }
    }

    fun leaveSelectedCircle() {
        val circle = uiState.value.selectedCircle ?: return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = firestoreRepo.leaveCircle(circle.id)
            _actionBusy.value = false
            res.onSuccess {
                _selectedCircleId.value = ""
                _statusBanner.value = "Left ${circle.patientName}'s Care Circle."
            }.onFailure { err ->
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(err)
            }
        }
    }

    fun acknowledgeAlert(alertId: String) {
        val circleId = uiState.value.selectedCircleId.ifBlank { return }
        viewModelScope.launch {
            firestoreRepo.acknowledgeAlert(circleId, alertId)
                .onSuccess { _statusBanner.value = "Marked alert as reviewed." }
                .onFailure { _errorMessage.value = FirestoreErrorHandler.friendlyMessage(it) }
        }
    }

    fun acknowledgeAllUnreadAlerts() {
        val circleId = uiState.value.selectedCircleId.ifBlank { return }
        val unread = uiState.value.alerts.filter { !it.acknowledged }
        if (unread.isEmpty()) return
        viewModelScope.launch {
            _actionBusy.value = true
            unread.forEach { alert ->
                firestoreRepo.acknowledgeAlert(circleId, alert.id)
            }
            _actionBusy.value = false
            _statusBanner.value = "All alerts marked as reviewed."
        }
    }

    fun sendFamilyNote(message: String) {
        val circle = uiState.value.selectedCircle ?: return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = firestoreRepo.sendFamilyNote(
                circleId = circle.id,
                memberUids = circle.memberUids,
                message = message
            )
            _actionBusy.value = false
            res.onSuccess {
                _statusBanner.value = "Gentle note sent to ${circle.patientName}'s Today screen."
            }.onFailure {
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(it)
            }
        }
    }

    fun saveRemoteReminder(
        existingSyncId: String?,
        title: String,
        category: String,
        anchor: Boolean,
        anchorEvent: String,
        direction: String,
        anchorTime: String,
        parentSyncId: String,
        delayMinutes: Int,
        repeatDays: String,
        notes: String
    ) {
        val circle = uiState.value.selectedCircle ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            _errorMessage.value = "Please enter a name for the reminder."
            return
        }
        viewModelScope.launch {
            _actionBusy.value = true
            val anchorType = CareCircleConstants.encodeAnchorType(anchorEvent, direction, repeatDays)
            val caregiverName = firestoreRepo.currentDisplayName()
            val payload = SyncedReminder(
                syncId = existingSyncId ?: "rem_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                circleId = circle.id,
                memberUids = circle.memberUids,
                title = cleanTitle,
                category = category.ifBlank { "Medical" },
                anchor = anchor,
                active = true,
                deleted = false,
                anchorType = anchorType,
                anchorTime = anchorTime.ifBlank { "08:00" },
                parentSyncId = if (anchor) "" else parentSyncId,
                delayMinutes = delayMinutes.coerceIn(0, 1440),
                escalationMinutes = 5,
                dosageOrNote = notes.trim(),
                scheduleUpdatedAt = System.currentTimeMillis(),
                updatedByUid = uid,
                updatedByName = caregiverName,
                updatedByRole = CareCircleConstants.ROLE_CAREGIVER
            )
            val res = if (existingSyncId == null) {
                firestoreRepo.createReminderAsCaregiver(circle.id, payload).map { Unit }
            } else {
                firestoreRepo.updateReminderAsCaregiver(circle.id, payload)
            }
            _actionBusy.value = false
            res.onSuccess {
                _statusBanner.value = if (existingSyncId == null) {
                    "Added \"$cleanTitle\" to ${circle.patientName}'s routines."
                } else {
                    "Updated \"$cleanTitle\" for ${circle.patientName}."
                }
            }.onFailure {
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(it)
            }
        }
    }

    fun toggleRemoteReminderActive(reminder: SyncedReminder, active: Boolean) {
        val circle = uiState.value.selectedCircle ?: return
        viewModelScope.launch {
            firestoreRepo.updateReminderAsCaregiver(
                circle.id,
                reminder.copy(active = active)
            ).onFailure {
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(it)
            }
        }
    }

    fun deleteRemoteReminder(reminder: SyncedReminder) {
        val circle = uiState.value.selectedCircle ?: return
        viewModelScope.launch {
            _actionBusy.value = true
            // Soft-delete flag notifies Patient's sync manager to cancel exact alarm cleanly
            val res = firestoreRepo.updateReminderAsCaregiver(
                circle.id,
                reminder.copy(deleted = true, active = false)
            )
            _actionBusy.value = false
            res.onSuccess {
                _statusBanner.value = "Removed \"${reminder.title}\" from ${circle.patientName}'s schedule."
            }.onFailure {
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(it)
            }
        }
    }

    fun installRemoteCarePack(packId: String) {
        val circle = uiState.value.selectedCircle ?: return
        val existingTitles = uiState.value.reminders.map { it.title.trim().lowercase() }.toSet()
        val caregiverName = firestoreRepo.currentDisplayName()

        viewModelScope.launch {
            _actionBusy.value = true
            var added = 0

            suspend fun addStep(
                title: String,
                category: String,
                anchor: Boolean,
                anchorEvent: String,
                direction: String,
                anchorTime: String = "08:00",
                parentSyncId: String = "",
                delayMinutes: Int = 0,
                notes: String = ""
            ): String {
                if (title.trim().lowercase() in existingTitles) {
                    return uiState.value.reminders.firstOrNull {
                        it.title.trim().equals(title.trim(), ignoreCase = true)
                    }?.syncId.orEmpty()
                }
                val syncId = "rem_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val rem = SyncedReminder(
                    syncId = syncId,
                    circleId = circle.id,
                    memberUids = circle.memberUids,
                    title = title,
                    category = category,
                    anchor = anchor,
                    active = true,
                    deleted = false,
                    anchorType = CareCircleConstants.encodeAnchorType(anchorEvent, direction, "1,2,3,4,5,6,7"),
                    anchorTime = anchorTime,
                    parentSyncId = parentSyncId,
                    delayMinutes = delayMinutes,
                    escalationMinutes = 5,
                    dosageOrNote = notes,
                    scheduleUpdatedAt = System.currentTimeMillis(),
                    updatedByUid = uid,
                    updatedByName = caregiverName,
                    updatedByRole = CareCircleConstants.ROLE_CAREGIVER
                )
                firestoreRepo.createReminderAsCaregiver(circle.id, rem).onSuccess { added++ }
                return syncId
            }

            when (packId) {
                "diabetic" -> {
                    addStep("Morning Blood Sugar Check", "Medical", true, "WakeUp", "Fixed", notes = "Check fasting glucose before breakfast.")
                    val metId = addStep("Metformin 500mg", "Medical", true, "Breakfast", "Before", delayMinutes = 15, notes = "Take 15 min before breakfast with water.")
                    addStep("Insulin Dose", "Medical", false, "None", "After", parentSyncId = metId, delayMinutes = 30, notes = "Take after Metformin & breakfast.")
                    addStep("Evening Glucose Check", "Medical", true, "Dinner", "Before", delayMinutes = 10, notes = "Check blood sugar before dinner.")
                }
                "bp" -> {
                    addStep("Morning BP Pill", "Medical", true, "WakeUp", "After", delayMinutes = 10, notes = "Take with a full glass of water.")
                    val eveId = addStep("Evening BP Pill", "Medical", true, "Dinner", "After", delayMinutes = 20, notes = "Take 20 min after dinner.")
                    addStep("Blood Pressure Check", "Medical", false, "None", "After", parentSyncId = eveId, delayMinutes = 40, notes = "Sit calmly 2 min, then record reading.")
                }
                "hydration" -> {
                    listOf(
                        "08:30" to "Morning Glass of Water",
                        "11:00" to "Mid-Morning Water",
                        "14:30" to "Afternoon Water",
                        "17:30" to "Evening Water"
                    ).forEach { (time, title) ->
                        addStep(title, "Hydration", true, "None", "Fixed", anchorTime = time, notes = "Drink one full glass of water.")
                    }
                }
            }

            _actionBusy.value = false
            _statusBanner.value = if (added > 0) {
                "Added $added Care Pack reminders to ${circle.patientName}'s schedule."
            } else {
                "Those Care Pack reminders are already active for ${circle.patientName}."
            }
        }
    }

    fun updateMealTimesAndPause(
        paused: Boolean,
        breakfastHour: Int,
        breakfastMinute: Int,
        lunchHour: Int,
        lunchMinute: Int,
        dinnerHour: Int,
        dinnerMinute: Int
    ) {
        val circle = uiState.value.selectedCircle ?: return
        viewModelScope.launch {
            _actionBusy.value = true
            val res = firestoreRepo.updateCircleMealTimesAndPause(
                circleId = circle.id,
                remindersPaused = paused,
                breakfastHour = breakfastHour,
                breakfastMinute = breakfastMinute,
                lunchHour = lunchHour,
                lunchMinute = lunchMinute,
                dinnerHour = dinnerHour,
                dinnerMinute = dinnerMinute
            )
            _actionBusy.value = false
            res.onSuccess {
                _statusBanner.value = "Synced meal times & pause status to ${circle.patientName}'s phone."
            }.onFailure {
                _errorMessage.value = FirestoreErrorHandler.friendlyMessage(it)
            }
        }
    }
}
