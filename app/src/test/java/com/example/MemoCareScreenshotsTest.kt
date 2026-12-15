package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CtaTextTier
import com.example.billing.BillingManager
import com.example.data.AppDatabase
import com.example.data.ReminderRepository
import com.example.firebase.AppUpgradeDialog
import com.example.ui.AddDraftReminderDialog
import com.example.ui.AlertTakeoverScreen
import com.example.ui.AuthScreen
import com.example.ui.CareViewModel
import com.example.ui.CaregiverAlertsTab
import com.example.ui.CaregiverLogAndSettingsTab
import com.example.ui.CaregiverOverviewTab
import com.example.ui.CaregiverRoutinesTab
import com.example.ui.CaregiverSetupWizardScreen
import com.example.ui.GuidedPermissionsScreen
import com.example.ui.HistoryScreen
import com.example.ui.JoinCareCircleScreen
import com.example.ui.ManualSetupScreen
import com.example.ui.MemoCareGuideScreen
import com.example.ui.OnboardingScreen
import com.example.ui.PatientInviteApprovalScreen
import com.example.ui.PremiumPaywallScreen
import com.example.ui.RemoteReminderEditorDialog
import com.example.ui.RoleSelectionScreen
import com.example.ui.RoutinesScreen
import com.example.ui.RunAnywaySafetyDialog
import com.example.ui.SendFamilyNoteDialog
import com.example.ui.SettingsScreen
import com.example.ui.TodayScreen
import com.example.ui.components.PrescriptionTemplateDialog
import com.example.ui.components.SafeRoutineTemplates
import com.example.ui.components.SkipReasonDialog
import com.example.ui.theme.MemoCareThemeMode
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File

/**
 * Automated Roborazzi screenshot capture suite covering all 45 documented MemoCare screens,
 * UI states, dialogs, and key accessibility/theme variations.
 *
 * Run via:
 *   ./gradlew :app:recordRoborazziDebug --tests "com.example.MemoCareScreenshotsTest"
 *
 * Outputs organized PNGs directly into `<repo_root>/screenshots/<feature_folder>/<name>.png`
 * matching `screenshots/README.md` 1:1.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class MemoCareScreenshotsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: ReminderRepository
    private lateinit var billingManager: BillingManager
    private lateinit var viewModelStore: ViewModelStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        viewModelStore = ViewModelStore()
        // Default to healthy alarm/notification permissions for clean Play Store hero shots.
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ReminderRepository(db.reminderDao(), context)
        billingManager = BillingManager.getInstance(context)
        billingManager.setEntitlementForTesting(ScreenshotTestFixtures.entitlementActiveTrial())
    }

    @After
    fun tearDown() {
        // Cancel all ViewModel scopes BEFORE closing Room DB so Flow collectors exit cleanly.
        viewModelStore.clear()
        db.close()
    }

    private fun screenshotPath(relativePath: String): String {
        val rootDir = File("..").canonicalFile
        val outFile = File(File(rootDir, "screenshots"), relativePath)
        outFile.parentFile?.mkdirs()
        return outFile.absolutePath
    }

    private fun createSeededViewModel(
        populateReminders: Boolean = true,
        allDone: Boolean = false,
        skippedParent: Boolean = false,
        populateLogs: Boolean = true,
        withFamilyNote: Boolean = false,
        withConsentAndTrialNotice: Boolean = false,
        isPausedToday: Boolean = false
    ): CareViewModel {
        val now = System.currentTimeMillis()
        runBlocking {
            if (populateReminders) {
                val items = when {
                    skippedParent -> ScreenshotTestFixtures.skippedParentPatientReminders(now)
                    allDone -> ScreenshotTestFixtures.allDonePatientReminders(now)
                    else -> ScreenshotTestFixtures.activePatientReminders(now)
                }
                items.forEach { db.reminderDao().insertReminder(it) }
            }
            if (populateLogs) {
                ScreenshotTestFixtures.patientHistoryLogs(now).forEach {
                    db.reminderDao().insertConfirmationLog(it)
                }
            }
        }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CareViewModel(repository, context) as T
            }
        }
        val vm = ViewModelProvider(viewModelStore, factory)[CareViewModel::class.java]
        val alertStatus = if (withConsentAndTrialNotice) {
            mapOf(
                ScreenshotTestFixtures.DEMO_CAREGIVER_UID to mapOf(
                    "tier" to "trial",
                    "trialEndsAtMillis" to (now + 5L * 24L * 60L * 60L * 1000L),
                    "updatedAtMillis" to now
                )
            )
        } else {
            emptyMap()
        }
        vm.seedCloudStateForTesting(
            circle = ScreenshotTestFixtures.careCircle(
                nowMillis = now,
                caregiverAlertStatus = alertStatus
            ),
            notes = if (withFamilyNote) listOf(ScreenshotTestFixtures.gentleFamilyNote(now)) else emptyList(),
            joinRequests = if (withConsentAndTrialNotice) listOf(ScreenshotTestFixtures.pendingJoinRequest(now)) else emptyList(),
            prefsOverride = ScreenshotTestFixtures.basePrefs(isPausedToday = isPausedToday)
        )
        return vm
    }

    private fun captureScreen(
        relativePath: String,
        themeMode: MemoCareThemeMode = MemoCareThemeMode.WARM_LIGHT,
        textSizePref: String = "Medium",
        isDialogCapture: Boolean = false,
        afterCompose: (() -> Unit)? = null,
        content: @Composable () -> Unit
    ) {
        composeRule.setContent {
            MyApplicationTheme(
                themeMode = themeMode,
                textSizePref = textSizePref
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    content()
                }
            }
        }
        composeRule.waitForIdle()
        afterCompose?.invoke()
        composeRule.waitForIdle()

        val target = screenshotPath(relativePath)
        if (isDialogCapture) {
            composeRule.onNode(isDialog()).captureRoboImage(target)
        } else {
            composeRule.onRoot().captureRoboImage(target)
        }
    }

    // ─── Domain 01: Onboarding & Auth ────────────────────────────────

    @Test
    fun d01_01_auth_google_signin() = captureScreen(
        "01_onboarding_and_auth/01_auth__google_signin__light_md.png"
    ) {
        AuthScreen(skipAutoSignIn = true)
    }

    @Test
    fun d01_02_role_selection_default() = captureScreen(
        "01_onboarding_and_auth/02_role_selection__default__light_md.png"
    ) {
        RoleSelectionScreen(
            displayName = ScreenshotTestFixtures.DEMO_CAREGIVER_NAME,
            isBusy = false,
            errorMessage = null,
            pendingInviteCode = null,
            onSelectPatient = {},
            onSelectCaregiver = {},
            onSignOut = {}
        )
    }

    @Test
    fun d01_03_role_selection_pending_invite() = captureScreen(
        "01_onboarding_and_auth/03_role_selection__pending_invite_banner__light_md.png"
    ) {
        RoleSelectionScreen(
            displayName = ScreenshotTestFixtures.DEMO_PATIENT_NAME,
            isBusy = false,
            errorMessage = null,
            pendingInviteCode = ScreenshotTestFixtures.DEMO_INVITE_CODE,
            onSelectPatient = {},
            onSelectCaregiver = {},
            onSignOut = {}
        )
    }

    @Test
    fun d01_04_patient_onboarding_first_reminder() {
        val vm = createSeededViewModel(populateReminders = false, populateLogs = false)
        captureScreen("01_onboarding_and_auth/04_patient_onboarding__first_reminder__light_md.png") {
            OnboardingScreen(viewModel = vm, onComplete = {})
        }
    }

    @Test
    fun d01_05_guided_permissions_checklist() = captureScreen(
        "01_onboarding_and_auth/05_guided_permissions__checklist_and_test_alert__light_md.png"
    ) {
        GuidedPermissionsScreen(
            isStandalone = false,
            finishButtonLabel = "Start Using MemoCare",
            onFinish = {}
        )
    }

    // ─── Domain 02: Family Pairing & Consent ─────────────────────────

    @Test
    fun d02_01_caregiver_wizard_step1() = captureScreen(
        "02_family_pairing/01_caregiver_wizard__step1_draft_reminders__light_md.png"
    ) {
        CaregiverSetupWizardScreen(
            isBusy = false,
            errorMessage = null,
            onCreateDraftInvite = { _, _, _ -> },
            onDone = {},
            onBack = {},
            initialPatientName = ScreenshotTestFixtures.DEMO_PATIENT_NAME,
            initialDrafts = ScreenshotTestFixtures.draftReminders(),
            initialConfirmedFromPrescription = true
        )
    }

    @Test
    fun d02_02_caregiver_wizard_add_draft_dialog() = captureScreen(
        "02_family_pairing/02_caregiver_wizard__add_draft_dialog__light_md.png",
        isDialogCapture = true
    ) {
        AddDraftReminderDialog(onDismiss = {}, onAdd = {})
    }

    @Test
    fun d02_03_caregiver_wizard_step2_share_link() = captureScreen(
        "02_family_pairing/03_caregiver_wizard__step2_share_https_link__light_md.png"
    ) {
        CaregiverSetupWizardScreen(
            isBusy = false,
            errorMessage = null,
            onCreateDraftInvite = { _, _, _ -> },
            onDone = {},
            onBack = {},
            initialCreatedInvite = ScreenshotTestFixtures.caregiverDraftInvite(),
            initialPatientName = ScreenshotTestFixtures.DEMO_PATIENT_NAME,
            initialDrafts = ScreenshotTestFixtures.draftReminders()
        )
    }

    @Test
    fun d02_04_join_circle_code_entry() = captureScreen(
        "02_family_pairing/04_join_circle__code_entry__light_md.png"
    ) {
        JoinCareCircleScreen(
            isBusy = false,
            errorMessage = null,
            pendingApprovalMessage = null,
            pendingDraftInvites = listOf(ScreenshotTestFixtures.caregiverDraftInvite()),
            canCancel = true,
            onStartSetupWizard = {},
            onJoinWithCode = {},
            onSwitchToPatientMode = {},
            onBack = {}
        )
    }

    @Test
    fun d02_05_join_circle_pending_approval() = captureScreen(
        "02_family_pairing/05_join_circle__pending_approval__light_md.png"
    ) {
        JoinCareCircleScreen(
            isBusy = false,
            errorMessage = null,
            pendingApprovalMessage = "Request sent to Margaret. Waiting for them to tap Approve on their phone.",
            pendingDraftInvites = emptyList(),
            canCancel = true,
            onStartSetupWizard = {},
            onJoinWithCode = {},
            onSwitchToPatientMode = {},
            onBack = {}
        )
    }

    @Test
    fun d02_06_patient_invite_approval() = captureScreen(
        "02_family_pairing/06_patient_invite_approval__consent_and_drafts__light_md.png"
    ) {
        PatientInviteApprovalScreen(
            invite = ScreenshotTestFixtures.caregiverDraftInvite(),
            defaultPatientName = ScreenshotTestFixtures.DEMO_PATIENT_NAME,
            isBusy = false,
            errorMessage = null,
            onApprove = { _, _ -> },
            onDecline = {}
        )
    }

    // ─── Domain 03: Patient Today & Safety ───────────────────────────

    @Test
    fun d03_01_today_active_spotlight() {
        val vm = createSeededViewModel(populateReminders = true, withFamilyNote = true)
        captureScreen("03_patient_today/01_today__active_spotlight_and_chain__light_md.png") {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_02_today_empty_zero_state() {
        val vm = createSeededViewModel(populateReminders = false, populateLogs = false)
        captureScreen("03_patient_today/02_today__empty_zero_state__light_md.png") {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_03_today_all_done_celebration() {
        val vm = createSeededViewModel(populateReminders = true, allDone = true)
        captureScreen("03_patient_today/03_today__all_done_celebration__light_md.png") {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_04_today_consent_and_trial_notice() {
        val vm = createSeededViewModel(
            populateReminders = true,
            withConsentAndTrialNotice = true
        )
        captureScreen("03_patient_today/04_today__consent_request_and_trial_notice__light_md.png") {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_05_skip_reason_dialog() = captureScreen(
        "03_patient_today/05_skip_reason__dialog__light_md.png",
        isDialogCapture = true
    ) {
        SkipReasonDialog(
            reminderName = "Morning Routine Tablet",
            careCircleConnected = true,
            onConfirmSkip = {},
            onDismiss = {}
        )
    }

    @Test
    fun d03_06_run_anyway_safety_dialog() = captureScreen(
        "03_patient_today/06_run_anyway__safety_warning_dialog__light_md.png",
        isDialogCapture = true
    ) {
        RunAnywaySafetyDialog(
            reminderName = "After-Breakfast Supplement",
            skippedParentName = "Morning Routine Tablet",
            onConfirmRunAnyway = {},
            onDismiss = {}
        )
    }

    // ─── Domain 04: Patient Routines & Full-Screen Alert ─────────────

    @Test
    fun d04_01_routines_my_chains() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen("04_patient_routines_and_alert/01_routines__my_chains__light_md.png") {
            RoutinesScreen(
                viewModel = vm,
                onAddReminder = {},
                onAddFollowUpStep = {},
                onEditReminder = {},
                onOpenGuide = {}
            )
        }
    }

    @Test
    fun d04_02_routines_safe_templates() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen(
            relativePath = "04_patient_routines_and_alert/02_routines__safe_templates__light_md.png",
            afterCompose = {
                composeRule.onNodeWithTag("routines_tab_templates").performClick()
            }
        ) {
            RoutinesScreen(
                viewModel = vm,
                onAddReminder = {},
                onAddFollowUpStep = {},
                onEditReminder = {},
                onOpenGuide = {}
            )
        }
    }

    @Test
    fun d04_03_template_prescription_confirm_dialog() = captureScreen(
        "04_patient_routines_and_alert/03_template__prescription_confirm_dialog__light_md.png",
        isDialogCapture = true
    ) {
        PrescriptionTemplateDialog(
            template = SafeRoutineTemplates.all.first(),
            onDismiss = {},
            onConfirmSave = {}
        )
    }

    @Test
    fun d04_04_manual_setup_step1() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen("04_patient_routines_and_alert/04_manual_setup__step1_what__light_md.png") {
            ManualSetupScreen(
                viewModel = vm,
                onSaved = {},
                onBack = {}
            )
        }
    }

    @Test
    fun d04_05_alert_takeover_active_alarm() = captureScreen(
        "04_patient_routines_and_alert/05_alert_takeover__active_spoken_alarm__dark_md.png",
        themeMode = MemoCareThemeMode.WARM_NIGHT
    ) {
        AlertTakeoverScreen(
            isPreview = false,
            isTestAlert = false,
            reminderName = "Morning Routine Tablet",
            reminderNotes = "Take with a full glass of water before breakfast.",
            reminderType = "Medical",
            nextStepPreview = "Next: After-Breakfast Supplement in 30 min",
            snoozeMinutes = 10,
            isMuted = false,
            onToggleMute = {},
            onReplayVoice = {},
            onDone = {},
            onSnooze = {},
            onRequestSkip = {},
            clockTextOverride = "8:05 AM"
        )
    }

    @Test
    fun d04_06_alert_takeover_test_preview() = captureScreen(
        "04_patient_routines_and_alert/06_alert_takeover__test_alert_preview__dark_md.png",
        themeMode = MemoCareThemeMode.WARM_NIGHT
    ) {
        AlertTakeoverScreen(
            isPreview = false,
            isTestAlert = true,
            reminderName = "5-Second Test Alert",
            reminderNotes = "Your phone woke up and spoke aloud cleanly. Alarms are ready!",
            reminderType = "Medical",
            nextStepPreview = null,
            snoozeMinutes = 10,
            isMuted = false,
            onToggleMute = {},
            onReplayVoice = {},
            onDone = {},
            onSnooze = {},
            onRequestSkip = {},
            clockTextOverride = "9:41 AM"
        )
    }

    // ─── Domain 05: Patient Care Log, Settings & Guide ───────────────

    @Test
    fun d05_01_history_adherence_and_pdf() {
        val vm = createSeededViewModel(populateReminders = true, populateLogs = true)
        captureScreen("05_patient_history_and_settings/01_history__adherence_and_doctor_pdf__light_md.png") {
            HistoryScreen(viewModel = vm)
        }
    }

    @Test
    fun d05_02_history_empty_state() {
        val vm = createSeededViewModel(populateReminders = false, populateLogs = false)
        captureScreen("05_patient_history_and_settings/02_history__empty_state__light_md.png") {
            HistoryScreen(viewModel = vm)
        }
    }

    @Test
    fun d05_03_settings_comfort_and_care_circle() {
        val vm = createSeededViewModel(populateReminders = true, withConsentAndTrialNotice = true)
        captureScreen("05_patient_history_and_settings/03_settings__comfort_and_care_circle__light_md.png") {
            SettingsScreen(
                viewModel = vm,
                onOpenGuide = {},
                onOpenPaywall = {},
                onSwitchToCaregiverMode = {},
                onSignOut = {}
            )
        }
    }

    @Test
    fun d05_04_guide_family_how_it_works() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen("05_patient_history_and_settings/04_guide__family_how_it_works__light_md.png") {
            MemoCareGuideScreen(viewModel = vm, onBack = {})
        }
    }

    // ─── Domain 06: Caregiver Mode ───────────────────────────────────

    @Test
    fun d06_01_caregiver_overview_synced_healthy() = captureScreen(
        "06_caregiver_mode/01_caregiver_overview__synced_healthy__light_md.png"
    ) {
        CaregiverOverviewTab(
            state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
            onSelectCircle = {},
            onCallPatient = {},
            onOpenSendNote = {},
            onOpenAlerts = {},
            onAcknowledgeAlert = {},
            onTogglePause = {},
            onConnectAnother = {}
        )
    }

    @Test
    fun d06_02_caregiver_overview_offline_6h_warning() = captureScreen(
        "06_caregiver_mode/02_caregiver_overview__offline_6h_warning__light_md.png"
    ) {
        CaregiverOverviewTab(
            state = ScreenshotTestFixtures.caregiverUiStateOffline6h(),
            onSelectCircle = {},
            onCallPatient = {},
            onOpenSendNote = {},
            onOpenAlerts = {},
            onAcknowledgeAlert = {},
            onTogglePause = {},
            onConnectAnother = {}
        )
    }

    @Test
    fun d06_03_caregiver_overview_trial_ending_7d() {
        billingManager.setEntitlementForTesting(ScreenshotTestFixtures.entitlementTrialEndingSoon())
        captureScreen("06_caregiver_mode/03_caregiver_overview__trial_ending_7d__light_md.png") {
            CaregiverOverviewTab(
                state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
                onSelectCircle = {},
                onCallPatient = {},
                onOpenSendNote = {},
                onOpenAlerts = {},
                onAcknowledgeAlert = {},
                onTogglePause = {},
                onConnectAnother = {}
            )
        }
    }

    @Test
    fun d06_04_caregiver_overview_free_view_only() {
        billingManager.setEntitlementForTesting(ScreenshotTestFixtures.entitlementFreeViewOnly())
        captureScreen("06_caregiver_mode/04_caregiver_overview__free_view_only__light_md.png") {
            CaregiverOverviewTab(
                state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
                onSelectCircle = {},
                onCallPatient = {},
                onOpenSendNote = {},
                onOpenAlerts = {},
                onAcknowledgeAlert = {},
                onTogglePause = {},
                onConnectAnother = {}
            )
        }
    }

    @Test
    fun d06_05_caregiver_alerts_unread() = captureScreen(
        "06_caregiver_mode/05_caregiver_alerts__unread_skipped_and_missed__light_md.png"
    ) {
        CaregiverAlertsTab(
            state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
            onCallPatient = {},
            onOpenSendNote = {},
            onAcknowledgeAlert = {},
            onAcknowledgeAll = {}
        )
    }

    @Test
    fun d06_06_caregiver_alerts_all_caught_up() = captureScreen(
        "06_caregiver_mode/06_caregiver_alerts__all_caught_up__light_md.png"
    ) {
        val caughtUpState = ScreenshotTestFixtures.caregiverUiStateHealthy().copy(
            alerts = emptyList(),
            unreadAlertCount = 0
        )
        CaregiverAlertsTab(
            state = caughtUpState,
            onCallPatient = {},
            onOpenSendNote = {},
            onAcknowledgeAlert = {},
            onAcknowledgeAll = {}
        )
    }

    @Test
    fun d06_07_caregiver_routines_remote_chains() = captureScreen(
        "06_caregiver_mode/07_caregiver_routines__remote_chains_and_meals__light_md.png"
    ) {
        CaregiverRoutinesTab(
            state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
            onSaveReminder = { _, _, _, _, _, _, _, _, _, _, _ -> },
            onToggleActive = { _, _ -> },
            onDeleteReminder = {},
            onInstallConfirmedTemplate = { _, _ -> },
            onUpdateMealTimes = { _, _, _, _, _, _ -> }
        )
    }

    @Test
    fun d06_08_caregiver_log_settings_free_pdf() = captureScreen(
        "06_caregiver_mode/08_caregiver_log_settings__free_pdf_and_more__light_md.png"
    ) {
        CaregiverLogAndSettingsTab(
            state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
            themeMode = MemoCareThemeMode.WARM_LIGHT,
            textSizePref = "Medium",
            backgroundAlertsEnabled = true,
            onThemeModeChange = {},
            onTextSizeChange = {},
            onToggleBackgroundAlerts = {},
            onConnectAnother = {},
            onLeaveCircle = {},
            onSwitchToPatientMode = {},
            onSignOut = {}
        )
    }

    @Test
    fun d06_09_caregiver_send_note_dialog() = captureScreen(
        "06_caregiver_mode/09_caregiver_send_note__dialog__light_md.png",
        isDialogCapture = true
    ) {
        SendFamilyNoteDialog(
            patientName = ScreenshotTestFixtures.DEMO_PATIENT_NAME,
            onSend = {},
            onDismiss = {}
        )
    }

    @Test
    fun d06_10_caregiver_remote_editor_dialog() = captureScreen(
        "06_caregiver_mode/10_caregiver_remote_editor__dialog__light_md.png",
        isDialogCapture = true
    ) {
        val list = ScreenshotTestFixtures.syncedReminders()
        RemoteReminderEditorDialog(
            initial = list.first(),
            availableParents = list,
            onSave = { _, _, _, _, _, _, _, _, _ -> },
            onDismiss = {}
        )
    }

    // ─── Domain 07: Pricing, System Modals & Accessibility Showcase ──

    @Test
    fun d07_01_paywall_active_trial() {
        billingManager.setEntitlementForTesting(ScreenshotTestFixtures.entitlementActiveTrial(daysLeft = 24))
        captureScreen("07_pricing_system_and_themes/01_paywall__active_30d_trial__light_md.png") {
            PremiumPaywallScreen(onBack = {})
        }
    }

    @Test
    fun d07_02_paywall_post_trial_free_view_only() {
        billingManager.setEntitlementForTesting(ScreenshotTestFixtures.entitlementFreeViewOnly())
        captureScreen("07_pricing_system_and_themes/02_paywall__post_trial_free_view_only__light_md.png") {
            PremiumPaywallScreen(onBack = {})
        }
    }

    @Test
    fun d07_03_app_upgrade_optional_dialog() = captureScreen(
        "07_pricing_system_and_themes/03_app_upgrade__optional_update_dialog__light_md.png",
        isDialogCapture = true
    ) {
        AppUpgradeDialog(
            config = ScreenshotTestFixtures.optionalUpgradeConfig(),
            onDismiss = {}
        )
    }

    @Test
    fun d07_04_app_upgrade_force_dialog() = captureScreen(
        "07_pricing_system_and_themes/04_app_upgrade__force_update_dialog__light_md.png",
        isDialogCapture = true
    ) {
        AppUpgradeDialog(
            config = ScreenshotTestFixtures.forceUpgradeConfig(),
            onDismiss = {}
        )
    }

    @Test
    fun d07_05_today_warm_night_dark() {
        val vm = createSeededViewModel(populateReminders = true, withFamilyNote = true)
        captureScreen(
            relativePath = "07_pricing_system_and_themes/05_today__active_spotlight__dark_md.png",
            themeMode = MemoCareThemeMode.WARM_NIGHT,
            textSizePref = "Medium"
        ) {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d07_06_today_high_contrast_xl() {
        val vm = createSeededViewModel(populateReminders = true, withFamilyNote = true)
        captureScreen(
            relativePath = "07_pricing_system_and_themes/06_today__active_spotlight__hc_xl.png",
            themeMode = MemoCareThemeMode.HIGH_CONTRAST,
            textSizePref = "Extra Large"
        ) {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d07_07_caregiver_overview_warm_night() = captureScreen(
        relativePath = "07_pricing_system_and_themes/07_caregiver_overview__synced_healthy__dark_md.png",
        themeMode = MemoCareThemeMode.WARM_NIGHT,
        textSizePref = "Medium"
    ) {
        CaregiverOverviewTab(
            state = ScreenshotTestFixtures.caregiverUiStateHealthy(),
            onSelectCircle = {},
            onCallPatient = {},
            onOpenSendNote = {},
            onOpenAlerts = {},
            onAcknowledgeAlert = {},
            onTogglePause = {},
            onConnectAnother = {}
        )
    }

    @Test
    fun d07_08_alert_takeover_xl_text() = captureScreen(
        relativePath = "07_pricing_system_and_themes/08_alert_takeover__active_spoken_alarm__dark_xl.png",
        themeMode = MemoCareThemeMode.WARM_NIGHT,
        textSizePref = "Extra Large"
    ) {
        AlertTakeoverScreen(
            isPreview = false,
            isTestAlert = false,
            reminderName = "Morning Routine Tablet",
            reminderNotes = "Take with a full glass of water before breakfast.",
            reminderType = "Medical",
            nextStepPreview = "Next: After-Breakfast Supplement in 30 min",
            snoozeMinutes = 10,
            isMuted = false,
            onToggleMute = {},
            onReplayVoice = {},
            onDone = {},
            onSnooze = {},
            onRequestSkip = {},
            clockTextOverride = "8:05 AM"
        )
    }

    // ─── High-Value Extended Flows & Interactive States (10 shots) ───

    @Test
    fun d01_06_patient_onboarding_family_code_entry() {
        val vm = createSeededViewModel(populateReminders = false, populateLogs = false)
        captureScreen(
            relativePath = "01_onboarding_and_auth/06_patient_onboarding__enter_family_code__light_md.png",
            afterCompose = {
                composeRule.onNodeWithTag("onboarding_have_family_code_button").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("onboarding_family_code_input")
                    .performTextInput(ScreenshotTestFixtures.DEMO_INVITE_CODE)
            }
        ) {
            OnboardingScreen(viewModel = vm, onComplete = {})
        }
    }

    @Test
    fun d03_07_today_just_happened_expanded() {
        val vm = createSeededViewModel(populateReminders = true, withFamilyNote = false)
        captureScreen(
            relativePath = "03_patient_today/07_today__just_happened_expanded__light_md.png",
            afterCompose = {
                composeRule.onAllNodes(hasScrollAction()).onFirst()
                    .performScrollToNode(hasTestTag("just_happened_toggle"))
                composeRule.onNodeWithTag("just_happened_toggle").performClick()
            }
        ) {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_08_today_paused_today_banner() {
        val vm = createSeededViewModel(
            populateReminders = true,
            withFamilyNote = false,
            isPausedToday = true
        )
        captureScreen("03_patient_today/08_today__paused_today_banner__light_md.png") {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_09_today_paused_chain_after_skip() {
        val vm = createSeededViewModel(
            populateReminders = true,
            skippedParent = true,
            withFamilyNote = false
        )
        captureScreen(
            relativePath = "03_patient_today/09_today__paused_chain_after_skip__light_md.png",
            afterCompose = {
                composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasTestTag("today_card_2"))
            }
        ) {
            TodayScreen(
                viewModel = vm,
                onOpenRoutines = {},
                onOpenSettings = {},
                onAddReminder = {},
                onEditReminder = {}
            )
        }
    }

    @Test
    fun d03_10_today_with_bottom_nav_shell() {
        val vm = createSeededViewModel(populateReminders = true, withFamilyNote = true)
        captureScreen("03_patient_today/10_today__with_bottom_nav_shell__light_md.png") {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = {},
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { AutoFitCtaText(text = "Add", tier = CtaTextTier.PRIMARY) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp)
                    )
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        val tabs = listOf(
                            Triple("Today", Icons.Rounded.Today, true),
                            Triple("Routines", Icons.Rounded.EventRepeat, false),
                            Triple("Log", Icons.Rounded.FactCheck, false),
                            Triple("Settings", Icons.Rounded.Settings, false)
                        )
                        tabs.forEach { (label, icon, selected) ->
                            NavigationBarItem(
                                selected = selected,
                                onClick = {},
                                icon = { Icon(icon, contentDescription = label) },
                                label = { AutoFitCtaText(text = label, tier = CtaTextTier.COMPACT) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    TodayScreen(
                        viewModel = vm,
                        onOpenRoutines = {},
                        onOpenSettings = {},
                        onAddReminder = {},
                        onEditReminder = {}
                    )
                }
            }
        }
    }

    @Test
    fun d04_07_manual_setup_step2_when_and_chain() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen(
            relativePath = "04_patient_routines_and_alert/07_manual_setup__step2_when_and_chain__light_md.png",
            afterCompose = {
                composeRule.onNodeWithTag("builder_name_input").performTextInput("Afternoon Herbal Tea")
                composeRule.onNodeWithTag("builder_primary_button").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("trigger_mode_chained").performClick()
            }
        ) {
            ManualSetupScreen(
                viewModel = vm,
                onSaved = {},
                onBack = {}
            )
        }
    }

    @Test
    fun d04_08_manual_setup_step3_review() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen(
            relativePath = "04_patient_routines_and_alert/08_manual_setup__step3_notes_and_review__light_md.png",
            afterCompose = {
                composeRule.onNodeWithTag("builder_name_input").performTextInput("Afternoon Herbal Tea")
                composeRule.onNodeWithTag("builder_primary_button").performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("builder_primary_button").performClick()
            }
        ) {
            ManualSetupScreen(
                viewModel = vm,
                onSaved = {},
                onBack = {}
            )
        }
    }

    @Test
    fun d05_05_settings_visual_comfort_and_voice() {
        val vm = createSeededViewModel(populateReminders = true)
        captureScreen(
            relativePath = "05_patient_history_and_settings/05_settings__visual_comfort_and_voice__light_md.png",
            afterCompose = {
                composeRule.onAllNodes(hasScrollAction()).onFirst()
                    .performScrollToNode(hasTestTag("settings_tts_switch"))
            }
        ) {
            SettingsScreen(
                viewModel = vm,
                onOpenGuide = {},
                onOpenPaywall = {},
                onSwitchToCaregiverMode = {},
                onSignOut = {}
            )
        }
    }

    @Test
    fun d06_11_caregiver_overview_multi_parent_and_paused() = captureScreen(
        "06_caregiver_mode/11_caregiver_overview__multi_parent_and_paused__light_md.png"
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    val tabs = listOf(
                        Triple("Overview", Icons.Rounded.Dashboard, true),
                        Triple("Alerts", Icons.Rounded.NotificationsActive, false),
                        Triple("Routines", Icons.Rounded.EditCalendar, false),
                        Triple("Log & More", Icons.Rounded.Assessment, false)
                    )
                    tabs.forEach { (label, icon, selected) ->
                        NavigationBarItem(
                            selected = selected,
                            onClick = {},
                            icon = {
                                if (label == "Alerts") {
                                    BadgedBox(badge = { Badge { Text("2") } }) {
                                        Icon(icon, contentDescription = label)
                                    }
                                } else {
                                    Icon(icon, contentDescription = label)
                                }
                            },
                            label = { AutoFitCtaText(text = label, tier = CtaTextTier.COMPACT) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                CaregiverOverviewTab(
                    state = ScreenshotTestFixtures.caregiverUiStateMultiParentPaused(),
                    onSelectCircle = {},
                    onCallPatient = {},
                    onOpenSendNote = {},
                    onOpenAlerts = {},
                    onAcknowledgeAlert = {},
                    onTogglePause = {},
                    onConnectAnother = {}
                )
            }
        }
    }

    @Test
    fun d07_09_paywall_active_pro_subscriber() {
        billingManager.setEntitlementForTesting(ScreenshotTestFixtures.entitlementActivePro())
        captureScreen("07_pricing_system_and_themes/09_paywall__active_pro_subscriber__light_md.png") {
            PremiumPaywallScreen(onBack = {})
        }
    }
}
