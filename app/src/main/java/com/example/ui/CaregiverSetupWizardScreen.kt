package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.analytics.InviteChannel
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.PairingDirection
import com.example.firebase.CircleInvite
import com.example.firebase.DraftReminderItem
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.PrescriptionTemplateDialog
import com.example.ui.components.RoutineTemplateDefinition
import com.example.ui.components.SafeRoutineTemplates
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.InviteLinkHelper
import com.example.util.TimeFormatters
import java.util.UUID

/**
 * Caregiver-first family setup wizard:
 * Step 1: Enter loved one's name & optionally draft starter reminders from their prescription.
 * Step 2: Share an expiring (72h) Play Store + Deep Link + 6-character code over WhatsApp or SMS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverSetupWizardScreen(
    isBusy: Boolean,
    errorMessage: String?,
    onCreateDraftInvite: (
        patientName: String,
        drafts: List<DraftReminderItem>,
        onCreated: (CircleInvite) -> Unit
    ) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
    initialCreatedInvite: CircleInvite? = null,
    initialPatientName: String = "",
    initialDrafts: List<DraftReminderItem> = emptyList(),
    initialConfirmedFromPrescription: Boolean = false
) {
    val context = LocalContext.current
    val careColors = LocalMemoCareColors.current

    var createdInvite by remember { mutableStateOf(initialCreatedInvite) }
    var patientName by remember { mutableStateOf(initialPatientName) }
    var drafts by remember { mutableStateOf(initialDrafts) }
    var showAddDraftDialog by remember { mutableStateOf(false) }
    var activeTemplate by remember { mutableStateOf<RoutineTemplateDefinition?>(null) }
    var confirmedFromPrescription by remember { mutableStateOf(initialConfirmedFromPrescription) }
    var localError by remember { mutableStateOf<String?>(null) }

    val hasMedicalDraft = remember(drafts) { drafts.any { it.category == "Medical" } }

    BackHandler {
        if (createdInvite != null) onDone() else onBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (createdInvite == null) "Set Up for a Loved One" else "Share Family Invite",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (createdInvite != null) onDone() else onBack() },
                        modifier = Modifier.testTag("caregiver_wizard_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            val invite = createdInvite
            if (invite == null) {
                // Step 1: Patient name + Draft starter reminders
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "wizard_intro") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Text(
                                    text = "Draft your parent's reminders now so they only have to tap Approve when they install MemoCare. Nothing activates until they review and consent.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    item(key = "wizard_patient_name") {
                        CareCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "1. Who are you caring for?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedTextField(
                                    value = patientName,
                                    onValueChange = {
                                        patientName = it.take(60)
                                        localError = null
                                    },
                                    label = { Text("Loved one's name (e.g., Mom, Dad)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("wizard_patient_name_input")
                                )
                            }
                        }
                    }

                    item(key = "wizard_drafts_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "2. Draft Reminders (${drafts.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalButton(
                                    onClick = { showAddDraftDialog = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("wizard_add_draft_button"),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Add Reminder",
                                        leadingIcon = Icons.Rounded.Add,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                            }
                            Text(
                                text = "Optional: add one or more reminders from their prescription, or pick a blank template structure below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = careColors.subtleText
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(SafeRoutineTemplates.all, key = { it.id }) { tpl ->
                                    AssistChip(
                                        onClick = { activeTemplate = tpl },
                                        label = { Text(tpl.title) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.EditNote,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("wizard_template_${tpl.id}")
                                    )
                                }
                            }
                        }
                    }

                    if (drafts.isEmpty()) {
                        item(key = "wizard_drafts_empty") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No draft reminders added yet. Tap \"Add Reminder\" above, or continue to send an empty Care Circle invite.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = careColors.subtleText,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(drafts, key = { _, d -> d.draftId }) { idx, draft ->
                            CareCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = draft.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val timeLabel = if (draft.anchorEvent != "None") {
                                            "${draft.direction} ${TimeFormatters.anchorLabel(draft.anchorEvent)}"
                                        } else {
                                            TimeFormatters.formatTime12Hour(draft.anchorTime)
                                        }
                                        Text(
                                            text = "${draft.category} • $timeLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = careColors.subtleText
                                        )
                                        if (draft.notes.isNotBlank()) {
                                            Text(
                                                text = draft.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = careColors.subtleText
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { drafts = drafts.filterIndexed { i, _ -> i != idx } },
                                        modifier = Modifier.testTag("wizard_remove_draft_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${draft.title}",
                                            tint = careColors.skipped
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (hasMedicalDraft) {
                        item(key = "wizard_prescription_confirm") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = confirmedFromPrescription,
                                        onCheckedChange = {
                                            confirmedFromPrescription = it
                                            localError = null
                                        },
                                        modifier = Modifier.testTag("wizard_prescription_checkbox")
                                    )
                                    Text(
                                        text = "I entered these medicine names, doses, and timings from my loved one's actual prescription. They will also review and approve before alarms start.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    val displayError = localError ?: errorMessage
                    if (!displayError.isNullOrBlank()) {
                        item(key = "wizard_error") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = careColors.skippedContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = displayError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = careColors.skipped,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item(key = "wizard_create_cta") {
                        Button(
                            onClick = {
                                if (patientName.trim().isBlank()) {
                                    localError = "Please enter your loved one's name."
                                    return@Button
                                }
                                if (hasMedicalDraft && !confirmedFromPrescription) {
                                    localError = "Please confirm that the medical details match their prescription."
                                    return@Button
                                }
                                onCreateDraftInvite(patientName.trim(), drafts) { inv ->
                                    createdInvite = inv
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("wizard_create_invite_button"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                AutoFitCtaText(text = "Creating Invite...", tier = CtaTextTier.PRIMARY)
                            } else {
                                CtaButtonContent(
                                    text = "Create Invite Link & Code",
                                    leadingIcon = Icons.Rounded.Send,
                                    tier = CtaTextTier.PRIMARY
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            } else {
                // Step 2: Share Invite Link over WhatsApp / SMS / Share Sheet + 6-char fallback
                val shareMessage = remember(invite) {
                    InviteLinkHelper.buildCaregiverInviteMessage(
                        caregiverName = invite.caregiverName,
                        patientName = invite.patientName,
                        code = invite.code,
                        draftCount = invite.draftReminders.size
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 560.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item(key = "share_hero") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(careColors.doneContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MarkEmailRead,
                                    contentDescription = null,
                                    tint = careColors.onDoneContainer,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Text(
                                text = "Invite Ready for ${invite.patientName}!",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Send this link over WhatsApp or SMS. When ${invite.patientName} installs MemoCare and signs in, they will see your invite, review the reminders, and tap Approve.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = careColors.subtleText,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    item(key = "share_actions") {
                        CareCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Button(
                                    onClick = {
                                        InviteLinkHelper.shareViaWhatsApp(context, shareMessage)
                                        MemoCareAnalytics.trackInviteSent(
                                            context,
                                            InviteChannel.WHATSAPP,
                                            PairingDirection.CAREGIVER_FIRST
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .testTag("wizard_share_whatsapp_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = CtaButtonDefaults.StandardPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Send via WhatsApp",
                                        leadingIcon = Icons.Rounded.Chat,
                                        tier = CtaTextTier.PRIMARY
                                    )
                                }

                                FilledTonalButton(
                                    onClick = {
                                        InviteLinkHelper.shareViaSms(context, shareMessage)
                                        MemoCareAnalytics.trackInviteSent(
                                            context,
                                            InviteChannel.SMS,
                                            PairingDirection.CAREGIVER_FIRST
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 54.dp)
                                        .testTag("wizard_share_sms_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = CtaButtonDefaults.StandardPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Send via SMS / Text",
                                        leadingIcon = Icons.Rounded.Sms,
                                        tier = CtaTextTier.PRIMARY
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        InviteLinkHelper.shareGeneric(context, shareMessage, "Share MemoCare Invite")
                                        MemoCareAnalytics.trackInviteSent(
                                            context,
                                            InviteChannel.SHARE_SHEET,
                                            PairingDirection.CAREGIVER_FIRST
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("wizard_share_more_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = CtaButtonDefaults.StandardPadding
                                ) {
                                    CtaButtonContent(
                                        text = "More Share Options",
                                        leadingIcon = Icons.Rounded.Share,
                                        tier = CtaTextTier.PRIMARY
                                    )
                                }
                            }
                        }
                    }

                    item(key = "share_code_fallback") {
                        CareCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "6-CHARACTER BACKUP CODE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = careColors.subtleText,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = invite.code,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        letterSpacing = 8.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("wizard_generated_code_text")
                                )
                                Text(
                                    text = "Expires in 72 hours for privacy. Single-use only.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = careColors.subtleText,
                                    textAlign = TextAlign.Center
                                )
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("MemoCare Invite Code", invite.code))
                                        Toast.makeText(context, "Invite code ${invite.code} copied", Toast.LENGTH_SHORT).show()
                                        MemoCareAnalytics.trackInviteSent(
                                            context,
                                            InviteChannel.CODE_COPY,
                                            PairingDirection.CAREGIVER_FIRST
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("wizard_copy_code_button"),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Copy 6-Character Code",
                                        leadingIcon = Icons.Rounded.ContentCopy,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                            }
                        }
                    }

                    item(key = "share_done") {
                        OutlinedButton(
                            onClick = onDone,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("wizard_done_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            AutoFitCtaText(text = "Done — Wait for Approval", tier = CtaTextTier.PRIMARY)
                        }
                    }
                }
            }
        }
    }

    if (showAddDraftDialog) {
        AddDraftReminderDialog(
            onDismiss = { showAddDraftDialog = false },
            onAdd = { item ->
                drafts = drafts + item
                showAddDraftDialog = false
            }
        )
    }

    activeTemplate?.let { tpl ->
        PrescriptionTemplateDialog(
            template = tpl,
            onDismiss = { activeTemplate = null },
            onConfirmSave = { steps ->
                val mapped = steps.map { s ->
                    DraftReminderItem(
                        draftId = "dr_${UUID.randomUUID().toString().take(8)}",
                        title = s.name,
                        category = s.category,
                        anchorEvent = s.anchorEvent,
                        anchorTime = s.anchorTime,
                        direction = s.direction,
                        offsetMinutes = s.offsetMinutes,
                        notes = s.notes
                    )
                }
                drafts = drafts + mapped
                if (tpl.requiresPrescriptionConfirmation) {
                    confirmedFromPrescription = true
                }
                activeTemplate = null
            }
        )
    }
}

@Composable
internal fun AddDraftReminderDialog(
    onDismiss: () -> Unit,
    onAdd: (DraftReminderItem) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Medical") }
    var time24 by remember { mutableStateOf("08:00") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val categories = listOf("Medical", "Meal", "Hydration", "Lifestyle")

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 520.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Draft a Reminder",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(100)
                        error = null
                    },
                    label = { Text("Name (from prescription) *") },
                    placeholder = { Text("e.g., Morning Medicine") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_dialog_title")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Alarm Time", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = TimeFormatters.formatTime12Hour(time24),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            TimeFormatters.showTimePicker(context, time24) { time24 = it }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = CtaButtonDefaults.CompactPadding
                    ) {
                        AutoFitCtaText(text = "Change Time", tier = CtaTextTier.COMPACT)
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(200) },
                    label = { Text("Dose or helpful note (optional)") },
                    placeholder = { Text("e.g., Take with warm water") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_dialog_notes")
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.trim().isBlank()) {
                        error = "Please enter a reminder name."
                        return@Button
                    }
                    onAdd(
                        DraftReminderItem(
                            draftId = "dr_${UUID.randomUUID().toString().take(8)}",
                            title = title.trim(),
                            category = category,
                            anchorEvent = "None",
                            anchorTime = time24,
                            direction = "Fixed",
                            offsetMinutes = 0,
                            notes = notes.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("draft_dialog_save"),
                contentPadding = CtaButtonDefaults.CompactPadding
            ) {
                AutoFitCtaText(text = "Add Draft", tier = CtaTextTier.COMPACT)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
            }
        }
    )
}
