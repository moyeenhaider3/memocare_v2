package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.analytics.InviteChannel
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.PairingDirection
import com.example.firebase.CareCircleConstants
import com.example.firebase.CircleInvite
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.InviteLinkHelper

@Composable
fun RoleSelectionScreen(
    displayName: String,
    isBusy: Boolean,
    errorMessage: String?,
    pendingInviteCode: String? = null,
    onSelectPatient: () -> Unit,
    onSelectCaregiver: () -> Unit,
    onSignOut: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val firstName = displayName.trim().substringBefore(" ").ifBlank { "there" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Welcome, $firstName",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "How will you use MemoCare on this phone? You can switch modes anytime in Settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = careColors.subtleText
            )

            if (!pendingInviteCode.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = careColors.doneContainer,
                    border = BorderStroke(1.5.dp, careColors.onDoneContainer.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("role_pending_invite_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailRead,
                            contentDescription = null,
                            tint = careColors.onDoneContainer,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Family invite ready ($pendingInviteCode)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = careColors.onDoneContainer
                            )
                            Text(
                                text = "Tap Patient Mode below to review & approve your family invite.",
                                style = MaterialTheme.typography.bodySmall,
                                color = careColors.onDoneContainer
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = careColors.skippedContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = careColors.skipped,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            RoleChoiceCard(
                icon = Icons.Rounded.Person,
                badge = "Patient Mode",
                title = "I'm tracking my own daily care",
                subtitle = "Get loud, clear spoken reminders, check off steps with one tap, and approve family caregivers anytime.",
                buttonLabel = if (!pendingInviteCode.isNullOrBlank()) "Continue & Review Invite" else "Continue as Patient",
                testTag = "role_select_patient",
                enabled = !isBusy,
                onClick = onSelectPatient
            )

            RoleChoiceCard(
                icon = Icons.Rounded.Diversity1,
                badge = "Caregiver Mode",
                title = "I'm setting up for a parent or loved one",
                subtitle = "Create a family Care Circle, draft starter reminders, and send a WhatsApp or SMS invite link. Your loved one reviews and approves.",
                buttonLabel = "Continue as Caregiver",
                testTag = "role_select_caregiver",
                enabled = !isBusy,
                onClick = onSelectCaregiver
            )

            if (isBusy) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Setting up your Care Circle...", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            TextButton(
                onClick = onSignOut,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = 48.dp)
                    .testTag("role_sign_out_button"),
                contentPadding = CtaButtonDefaults.CompactPadding
            ) {
                CtaButtonContent(
                    text = "Sign out",
                    leadingIcon = Icons.Rounded.Logout,
                    tier = CtaTextTier.COMPACT,
                    iconSize = 18.dp
                )
            }
        }
    }
}

@Composable
private fun RoleChoiceCard(
    icon: ImageVector,
    badge: String,
    title: String,
    subtitle: String,
    buttonLabel: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    CareCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (enabled) onClick else null
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = careColors.subtleText
            )

            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag(testTag),
                shape = RoundedCornerShape(14.dp),
                contentPadding = CtaButtonDefaults.StandardPadding
            ) {
                CtaButtonContent(
                    text = buttonLabel,
                    trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                    tier = CtaTextTier.PRIMARY
                )
            }
        }
    }
}

@Composable
fun JoinCareCircleScreen(
    isBusy: Boolean,
    errorMessage: String?,
    pendingApprovalMessage: String? = null,
    pendingDraftInvites: List<CircleInvite> = emptyList(),
    canCancel: Boolean,
    onStartSetupWizard: () -> Unit,
    onJoinWithCode: (String) -> Unit,
    onSwitchToPatientMode: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val careColors = LocalMemoCareColors.current
    var rawCode by remember { mutableStateOf("") }
    val normalized = CareCircleConstants.normalizeInviteCode(rawCode)
    val isValid = CareCircleConstants.isValidInviteCode(normalized)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (canCancel && onBack != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("join_circle_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Connect a Loved One",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Primary Path: Caregiver-First Setup Wizard
            CareCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                borderColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recommended: Set Up First",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Draft Reminders & Send Invite Link",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "Create the Care Circle now, draft your parent's reminders, and send a WhatsApp or SMS link. Your parent simply installs, signs in, reviews, and taps Approve.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    Button(
                        onClick = onStartSetupWizard,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("start_caregiver_setup_wizard_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Set Up for a Loved One",
                            leadingIcon = Icons.Rounded.PersonAdd,
                            tier = CtaTextTier.PRIMARY
                        )
                    }
                }
            }

            // Pending Caregiver-First Invites waiting for patient approval
            if (pendingDraftInvites.isNotEmpty()) {
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Pending Family Invites (${pendingDraftInvites.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Once your loved one approves on their phone, their dashboard appears here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = careColors.subtleText
                        )
                        pendingDraftInvites.forEach { inv ->
                            val msg = InviteLinkHelper.buildCaregiverInviteMessage(
                                caregiverName = inv.caregiverName,
                                patientName = inv.patientName,
                                code = inv.code,
                                draftCount = inv.draftReminders.size
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "For ${inv.patientName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Code: ${inv.code} • ${inv.draftReminders.size} draft reminder${if (inv.draftReminders.size == 1) "" else "s"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = careColors.subtleText
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(99.dp),
                                            color = careColors.warningContainer
                                        ) {
                                            Text(
                                                text = "Awaiting Approval",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = careColors.onWarningContainer,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                InviteLinkHelper.shareViaWhatsApp(context, msg)
                                                MemoCareAnalytics.trackInviteSent(
                                                    context,
                                                    InviteChannel.WHATSAPP,
                                                    PairingDirection.CAREGIVER_FIRST
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                            contentPadding = CtaButtonDefaults.CompactPadding
                                        ) {
                                            CtaButtonContent(
                                                text = "WhatsApp",
                                                leadingIcon = Icons.Rounded.Chat,
                                                tier = CtaTextTier.COMPACT
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                InviteLinkHelper.shareViaSms(context, msg)
                                                MemoCareAnalytics.trackInviteSent(
                                                    context,
                                                    InviteChannel.SMS,
                                                    PairingDirection.CAREGIVER_FIRST
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                            contentPadding = CtaButtonDefaults.CompactPadding
                                        ) {
                                            CtaButtonContent(
                                                text = "SMS",
                                                leadingIcon = Icons.Rounded.Sms,
                                                tier = CtaTextTier.COMPACT
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!pendingApprovalMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = careColors.doneContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_pending_approval_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = careColors.onDoneContainer
                        )
                        Text(
                            text = pendingApprovalMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = careColors.onDoneContainer
                        )
                    }
                }
            }

            // Fallback Path: Enter Patient's 6-Character Code (Consent-Gated)
            CareCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Already have a 6-character code?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Enter the 6-character code from your loved one's Settings screen. For privacy, they will tap Approve on their phone before access starts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = careColors.subtleText
                    )

                    OutlinedTextField(
                        value = normalized,
                        onValueChange = { input ->
                            rawCode = CareCircleConstants.normalizeInviteCode(input)
                        },
                        label = { Text("6-Character Code (e.g. MC4K9P)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(
                            letterSpacing = 6.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("join_circle_code_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (!errorMessage.isNullOrBlank()) {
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

                    Button(
                        onClick = { onJoinWithCode(normalized) },
                        enabled = isValid && !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("join_circle_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            AutoFitCtaText(
                                text = "Sending Request...",
                                tier = CtaTextTier.PRIMARY,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        } else {
                            CtaButtonContent(
                                text = "Request Access with Code",
                                leadingIcon = Icons.Rounded.VerifiedUser,
                                tier = CtaTextTier.PRIMARY,
                                iconSize = 20.dp
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = "Caregiver Mode links to a loved one's separate Google account. Invite codes expire after 72 hours and failed attempts are rate-limited.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!canCancel) {
                TextButton(
                    onClick = onSwitchToPatientMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("switch_to_patient_from_join"),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(
                        text = "Switch to Patient Mode instead",
                        tier = CtaTextTier.COMPACT
                    )
                }
            }
        }
    }
}
