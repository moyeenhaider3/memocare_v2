package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.firebase.CircleInvite
import com.example.firebase.DraftReminderItem
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.TimeFormatters

/**
 * Senior-friendly Patient consent & approval screen for Caregiver-first invites.
 * Clearly shows who is asking to connect, exactly what data is shared, and lets the patient
 * review/toggle every drafted reminder before approving.
 */
@Composable
fun PatientInviteApprovalScreen(
    invite: CircleInvite,
    defaultPatientName: String,
    isBusy: Boolean,
    errorMessage: String?,
    onApprove: (patientName: String, approvedDrafts: List<DraftReminderItem>) -> Unit,
    onDecline: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val initialDrafts = remember(invite.code) { invite.parsedDraftReminders() }
    val selectedFlags = remember(invite.code) {
        mutableStateListOf<Boolean>().apply { repeat(initialDrafts.size) { add(true) } }
    }
    var patientName by remember(invite.code) {
        mutableStateOf(
            defaultPatientName.ifBlank { invite.patientName }.ifBlank { "" }
        )
    }

    BackHandler(onBack = onDecline)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 580.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "approval_header") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Text(
                            text = "${invite.caregiverName.ifBlank { "A family member" }} invited you",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Please review what will be shared and check the reminders below. Nothing starts until you tap Approve.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = careColors.subtleText,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Clear consent & privacy disclosure
                item(key = "approval_sharing_disclosure") {
                    CareCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.primary
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PrivacyTip,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "What ${invite.caregiverName.ifBlank { "your caregiver" }} can see",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            DisclosureBullet("Whether today's MemoCare reminders are marked Done, Skipped, or Missed")
                            DisclosureBullet("Your reminder schedule (and they can help update times for you)")
                            DisclosureBullet("When your MemoCare app last synced (so they know if your phone is offline)")
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Private: They can NEVER see your texts, photos, calls, or other apps. You can remove them anytime in Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Optional name confirmation
                item(key = "approval_patient_name") {
                    OutlinedTextField(
                        value = patientName,
                        onValueChange = { patientName = it.take(60) },
                        label = { Text("Your name (shown in greetings)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("approval_patient_name_input")
                    )
                }

                // Drafted reminders review
                if (initialDrafts.isNotEmpty()) {
                    item(key = "approval_drafts_title") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Reminders to Review (${selectedFlags.count { it }} selected)",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Uncheck any item you do not want. Confirm details match your prescription.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = careColors.subtleText
                            )
                        }
                    }

                    itemsIndexed(initialDrafts, key = { idx, d -> d.draftId.ifBlank { "dr_$idx" } }) { idx, draft ->
                        val checked = selectedFlags.getOrElse(idx) { true }
                        CareCard(
                            onClick = { selectedFlags[idx] = !checked },
                            containerColor = if (checked) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            borderColor = if (checked) MaterialTheme.colorScheme.primary else careColors.cardBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("approval_draft_card_$idx")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { selectedFlags[idx] = it },
                                    modifier = Modifier.testTag("approval_draft_checkbox_$idx")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = draft.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val timeDesc = if (draft.anchorEvent != "None") {
                                        "${draft.direction} ${TimeFormatters.anchorLabel(draft.anchorEvent)}"
                                    } else {
                                        TimeFormatters.formatTime12Hour(draft.anchorTime)
                                    }
                                    Text(
                                        text = "${draft.category} • $timeDesc",
                                        style = MaterialTheme.typography.bodyMedium,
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
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    item(key = "approval_error") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = careColors.skippedContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = careColors.skipped,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                item(key = "approval_buttons") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val approved = initialDrafts.filterIndexed { idx, _ ->
                                    selectedFlags.getOrElse(idx) { true }
                                }
                                onApprove(patientName.trim(), approved)
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .testTag("approval_accept_button"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                AutoFitCtaText(text = "Connecting...", tier = CtaTextTier.HERO)
                            } else {
                                CtaButtonContent(
                                    text = "Approve & Start",
                                    leadingIcon = Icons.Rounded.CheckCircle,
                                    tier = CtaTextTier.HERO
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onDecline,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("approval_decline_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, careColors.cardBorder),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            AutoFitCtaText(
                                text = "Decline Invite",
                                tier = CtaTextTier.PRIMARY,
                                color = careColors.skipped
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisclosureBullet(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
