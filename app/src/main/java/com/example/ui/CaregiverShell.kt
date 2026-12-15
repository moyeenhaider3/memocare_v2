package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.billing.BillingManager
import com.example.firebase.CaregiverNotificationHelper
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.ui.theme.MemoCareThemeMode

private data class CaregiverNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val CAREGIVER_TABS = listOf(
    CaregiverNavItem("overview", "Overview", Icons.Rounded.Dashboard),
    CaregiverNavItem("alerts", "Alerts", Icons.Rounded.NotificationsActive),
    CaregiverNavItem("routines", "Routines", Icons.Rounded.EditCalendar),
    CaregiverNavItem("settings", "Log & More", Icons.Rounded.Assessment)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverShell(
    viewModel: CaregiverViewModel,
    initialOpenAlerts: Boolean,
    themeMode: MemoCareThemeMode,
    textSizePref: String,
    backgroundAlertsEnabled: Boolean,
    onThemeModeChange: (MemoCareThemeMode) -> Unit,
    onTextSizeChange: (String) -> Unit,
    onToggleBackgroundAlerts: (Boolean) -> Unit,
    onSwitchToPatientMode: () -> Unit,
    onSignOut: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val billingManager = remember { BillingManager.getInstance(context) }
    val entitlement by billingManager.entitlement.collectAsState()

    var selectedTab by remember { mutableStateOf(if (initialOpenAlerts) "alerts" else "overview") }
    var showJoinAnotherScreen by remember { mutableStateOf(false) }
    var showSetupWizard by remember { mutableStateOf(false) }
    var showNoteSheet by remember { mutableStateOf(false) }
    var showPaywall by remember { mutableStateOf(false) }

    LaunchedEffect(initialOpenAlerts) {
        if (initialOpenAlerts) selectedTab = "alerts"
    }

    LaunchedEffect(entitlement.tier, entitlement.daysRemainingInTrial) {
        CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, entitlement)
    }

    LaunchedEffect(state.statusBanner, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    if (showPaywall) {
        PremiumPaywallScreen(onBack = { showPaywall = false })
        return
    }

    if (showSetupWizard) {
        CaregiverSetupWizardScreen(
            isBusy = state.isActionBusy,
            errorMessage = state.errorMessage,
            onCreateDraftInvite = { patientName, drafts, onCreated ->
                viewModel.createCaregiverDraftInvite(patientName, drafts, onCreated)
            },
            onDone = {
                showSetupWizard = false
                showJoinAnotherScreen = false
            },
            onBack = { showSetupWizard = false }
        )
        return
    }

    // If caregiver has no joined circles yet, show Caregiver Setup / Join screen directly
    if (!state.isLoading && state.circles.isEmpty()) {
        JoinCareCircleScreen(
            isBusy = state.isActionBusy,
            errorMessage = state.errorMessage,
            pendingApprovalMessage = state.pendingApprovalMessage,
            pendingDraftInvites = state.pendingDraftInvites,
            canCancel = false,
            onStartSetupWizard = { showSetupWizard = true },
            onJoinWithCode = { code -> viewModel.joinCircleByCode(code) },
            onSwitchToPatientMode = onSwitchToPatientMode
        )
        return
    }

    if (showJoinAnotherScreen) {
        BackHandler { showJoinAnotherScreen = false }
        JoinCareCircleScreen(
            isBusy = state.isActionBusy,
            errorMessage = state.errorMessage,
            pendingApprovalMessage = state.pendingApprovalMessage,
            pendingDraftInvites = state.pendingDraftInvites,
            canCancel = true,
            onStartSetupWizard = { showSetupWizard = true },
            onJoinWithCode = { code ->
                viewModel.joinCircleByCode(code) { showJoinAnotherScreen = false }
            },
            onSwitchToPatientMode = onSwitchToPatientMode,
            onBack = { showJoinAnotherScreen = false }
        )
        return
    }

    if (selectedTab != "overview") {
        BackHandler { selectedTab = "overview" }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                CAREGIVER_TABS.forEach { tab ->
                    val selected = selectedTab == tab.id
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedTab = tab.id },
                        modifier = Modifier.testTag("caregiver_tab_${tab.id}"),
                        icon = {
                            if (tab.id == "alerts" && state.unreadAlertCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge {
                                            Text(
                                                text = state.unreadAlertCount.coerceAtMost(99).toString(),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                ) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = {
                            AutoFitCtaText(text = tab.label, tier = CtaTextTier.COMPACT)
                        }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (selectedTab) {
                    "overview" -> CaregiverOverviewTab(
                        state = state,
                        onSelectCircle = viewModel::selectCircle,
                        onCallPatient = { dialPatient(context, state.selectedCircle?.patientPhone.orEmpty()) },
                        onOpenSendNote = { showNoteSheet = true },
                        onOpenAlerts = { selectedTab = "alerts" },
                        onAcknowledgeAlert = viewModel::acknowledgeAlert,
                        onTogglePause = { paused ->
                            if (!entitlement.hasCloudGoldAccess) {
                                Toast.makeText(
                                    context,
                                    "Remote pause requires MemoCare Gold. Free Caregiver mode stays view-only.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                                return@CaregiverOverviewTab
                            }
                            val c = state.selectedCircle ?: return@CaregiverOverviewTab
                            viewModel.updateMealTimesAndPause(
                                paused = paused,
                                breakfastHour = c.breakfastHour,
                                breakfastMinute = c.breakfastMinute,
                                lunchHour = c.lunchHour,
                                lunchMinute = c.lunchMinute,
                                dinnerHour = c.dinnerHour,
                                dinnerMinute = c.dinnerMinute
                            )
                        },
                        onConnectAnother = {
                            if (!entitlement.hasCloudGoldAccess && state.circles.isNotEmpty()) {
                                Toast.makeText(
                                    context,
                                    "Connecting multiple loved ones requires MemoCare Gold.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                            } else {
                                showJoinAnotherScreen = true
                            }
                        },
                        onOpenPaywall = { showPaywall = true }
                    )
                    "alerts" -> CaregiverAlertsTab(
                        state = state,
                        onCallPatient = { dialPatient(context, state.selectedCircle?.patientPhone.orEmpty()) },
                        onOpenSendNote = { showNoteSheet = true },
                        onAcknowledgeAlert = viewModel::acknowledgeAlert,
                        onAcknowledgeAll = viewModel::acknowledgeAllUnreadAlerts,
                        onOpenPaywall = { showPaywall = true }
                    )
                    "routines" -> CaregiverRoutinesTab(
                        state = state,
                        onSaveReminder = { existing, title, category, isAnchor, anchorEvent, direction, anchorTime, parentSyncId, delayMin, dosageNote, repeatDays ->
                            if (!entitlement.hasCloudGoldAccess) {
                                Toast.makeText(
                                    context,
                                    "Remote routine editing requires MemoCare Gold. Free Caregiver mode stays view-only.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                            } else {
                                viewModel.saveRemoteReminder(
                                    existing, title, category, isAnchor, anchorEvent,
                                    direction, anchorTime, parentSyncId, delayMin, dosageNote, repeatDays
                                )
                            }
                        },
                        onToggleActive = { rem, active ->
                            if (!entitlement.hasCloudGoldAccess) {
                                Toast.makeText(
                                    context,
                                    "Remote routine changes require MemoCare Gold.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                            } else {
                                viewModel.toggleRemoteReminderActive(rem, active)
                            }
                        },
                        onDeleteReminder = { syncId ->
                            if (!entitlement.hasCloudGoldAccess) {
                                Toast.makeText(
                                    context,
                                    "Remote routine changes require MemoCare Gold.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                            } else {
                                viewModel.deleteRemoteReminder(syncId)
                            }
                        },
                        onInstallConfirmedTemplate = { steps, templateTitle ->
                            if (!entitlement.hasCloudGoldAccess) {
                                Toast.makeText(
                                    context,
                                    "Adding remote routines requires MemoCare Gold.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                            } else {
                                viewModel.installRemoteConfirmedTemplate(steps, templateTitle)
                            }
                        },
                        onUpdateMealTimes = { bh, bm, lh, lm, dh, dm ->
                            if (!entitlement.hasCloudGoldAccess) {
                                Toast.makeText(
                                    context,
                                    "Editing shared meal times remotely requires MemoCare Gold.",
                                    Toast.LENGTH_LONG
                                ).show()
                                showPaywall = true
                                return@CaregiverRoutinesTab
                            }
                            val c = state.selectedCircle ?: return@CaregiverRoutinesTab
                            viewModel.updateMealTimesAndPause(c.remindersPaused, bh, bm, lh, lm, dh, dm)
                        }
                    )
                    "settings" -> CaregiverLogAndSettingsTab(
                        state = state,
                        themeMode = themeMode,
                        textSizePref = textSizePref,
                        backgroundAlertsEnabled = backgroundAlertsEnabled,
                        onThemeModeChange = onThemeModeChange,
                        onTextSizeChange = onTextSizeChange,
                        onToggleBackgroundAlerts = onToggleBackgroundAlerts,
                        onConnectAnother = {
                            if (!entitlement.hasCloudGoldAccess && state.circles.isNotEmpty()) {
                                showPaywall = true
                            } else {
                                showJoinAnotherScreen = true
                            }
                        },
                        onLeaveCircle = viewModel::leaveSelectedCircle,
                        onSwitchToPatientMode = onSwitchToPatientMode,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }

    if (showNoteSheet) {
        SendFamilyNoteDialog(
            patientName = state.selectedCircle?.patientName.orEmpty().ifBlank { "your loved one" },
            onSend = { msg ->
                viewModel.sendFamilyNote(msg)
                showNoteSheet = false
            },
            onDismiss = { showNoteSheet = false }
        )
    }
}

@Composable
internal fun SendFamilyNoteDialog(
    patientName: String,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    var noteText by remember { mutableStateOf("") }
    val quickTemplates = listOf(
        "Thinking of you! Take your time today.",
        "Hope you're feeling better — call me when free.",
        "Please remember to drink a glass of water!"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 520.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Send Gentle Note to $patientName",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Shows as a warm, speakable banner on their Today screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = careColors.subtleText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(280) },
                    label = { Text("Your message") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("family_note_input")
                )
                Text(
                    text = "Quick suggestions:",
                    style = MaterialTheme.typography.labelMedium,
                    color = careColors.subtleText
                )
                quickTemplates.forEachIndexed { idx, tpl ->
                    AssistChip(
                        onClick = { noteText = tpl },
                        label = { Text(tpl, style = MaterialTheme.typography.bodySmall) },
                        modifier = Modifier.testTag("family_note_template_$idx")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(noteText) },
                enabled = noteText.trim().isNotBlank(),
                modifier = Modifier.testTag("family_note_send_button"),
                contentPadding = CtaButtonDefaults.CompactPadding
            ) {
                CtaButtonContent(
                    text = "Send Note",
                    leadingIcon = Icons.Rounded.Send,
                    tier = CtaTextTier.COMPACT,
                    iconSize = 18.dp
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = CtaButtonDefaults.TightPadding
            ) {
                AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
            }
        }
    )
}

fun dialPatient(context: Context, phone: String) {
    val cleaned = phone.trim()
    if (cleaned.isBlank()) {
        Toast.makeText(
            context,
            "No phone number saved yet. Add it in Patient Settings > Care Circle.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, "Unable to open phone dialer.", Toast.LENGTH_SHORT).show()
        }
}
