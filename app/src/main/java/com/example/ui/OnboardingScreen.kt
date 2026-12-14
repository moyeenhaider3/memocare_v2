package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.firebase.CareCircleConstants
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.TimeFormatters

/**
 * Short, senior-friendly patient onboarding:
 * - Large text, one clear action per screen.
 * - Asks ONLY for what is needed to set the first reminder (or enter a family invite code).
 * - Theme, text size, phone number, and meal times are available later in Settings.
 * - Step 1: First Reminder (or enter caregiver invite code)
 * - Step 2: Guided Permissions & Test Alert
 */
@Composable
fun OnboardingScreen(
    viewModel: CareViewModel,
    onOpenInviteCode: (String) -> Unit = {},
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val care = LocalMemoCareColors.current
    val careCircleBusy by viewModel.careCircleBusy.collectAsStateWithLifecycle()
    val inviteError by viewModel.inviteLookupError.collectAsStateWithLifecycle()

    // 0 = First Reminder (or Family Code), 1 = Guided Permissions & Test Alert
    var step by remember { mutableIntStateOf(0) }
    var showFamilyCodeMode by remember { mutableStateOf(false) }

    var reminderName by remember { mutableStateOf("") }
    var reminderTime by remember { mutableStateOf("08:00") }
    var nameError by remember { mutableStateOf(false) }

    var rawInviteCode by remember { mutableStateOf("") }
    val normalizedCode = CareCircleConstants.normalizeInviteCode(rawInviteCode)

    if (step == 1) {
        BackHandler { step = 0 }
        GuidedPermissionsScreen(
            isStandalone = false,
            finishButtonLabel = "Start Using MemoCare",
            onFinish = {
                viewModel.completeOnboarding()
                onComplete()
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top progress & Skip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step 1 of 2",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { step = 1 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_skip_all"),
                        contentPadding = CtaButtonDefaults.CompactPadding
                    ) {
                        AutoFitCtaText(text = "Skip for now", tier = CtaTextTier.COMPACT)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (showFamilyCodeMode) Icons.Rounded.MarkEmailRead else Icons.Rounded.AlarmAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    if (!showFamilyCodeMode) {
                        Text(
                            text = "Set Your First Reminder",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Enter one medicine or daily step from your prescription and pick its time. You can add more anytime.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = care.subtleText
                        )

                        OutlinedTextField(
                            value = reminderName,
                            onValueChange = {
                                reminderName = it.take(100)
                                nameError = false
                            },
                            label = { Text("Medicine or reminder name") },
                            placeholder = { Text("e.g., Morning Medicine") },
                            isError = nameError,
                            supportingText = if (nameError) {
                                { Text("Please enter a short name, or tap Skip above.") }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_first_reminder_name")
                        )

                        CareCard(
                            onClick = {
                                TimeFormatters.showTimePicker(context, reminderTime) { reminderTime = it }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_pick_time_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Daily Alarm Time",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = care.subtleText
                                    )
                                    Text(
                                        text = TimeFormatters.formatTime12Hour(reminderTime),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        TimeFormatters.showTimePicker(context, reminderTime) { reminderTime = it }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    AutoFitCtaText(text = "Change Time", tier = CtaTextTier.COMPACT)
                                }
                            }
                        }

                        TextButton(
                            onClick = { showFamilyCodeMode = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_have_family_code_button"),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            CtaButtonContent(
                                text = "My family sent me a 6-character code",
                                leadingIcon = Icons.Rounded.Key,
                                tier = CtaTextTier.COMPACT
                            )
                        }
                    } else {
                        Text(
                            text = "Enter Your Family Invite Code",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "If a caregiver set up MemoCare for you, enter their 6-character code below to review and approve their reminders.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = care.subtleText
                        )

                        OutlinedTextField(
                            value = normalizedCode,
                            onValueChange = { rawInviteCode = CareCircleConstants.normalizeInviteCode(it) },
                            label = { Text("6-Character Code") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                letterSpacing = 6.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_family_code_input")
                        )

                        if (!inviteError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = care.skippedContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = inviteError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = care.skipped,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        TextButton(
                            onClick = { showFamilyCodeMode = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            AutoFitCtaText(text = "Set up my own reminder instead", tier = CtaTextTier.COMPACT)
                        }
                    }
                }

                // Single clear primary action per screen
                Button(
                    onClick = {
                        if (showFamilyCodeMode) {
                            if (CareCircleConstants.isValidInviteCode(normalizedCode)) {
                                onOpenInviteCode(normalizedCode)
                            }
                        } else {
                            if (reminderName.trim().isBlank()) {
                                nameError = true
                            } else {
                                viewModel.createOnboardingFirstReminder(
                                    name = reminderName.trim(),
                                    time24 = reminderTime
                                ) {
                                    step = 1
                                }
                            }
                        }
                    },
                    enabled = if (showFamilyCodeMode) {
                        CareCircleConstants.isValidInviteCode(normalizedCode) && !careCircleBusy
                    } else true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .heightIn(min = 58.dp)
                        .testTag("onboarding_next_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CtaButtonDefaults.StandardPadding
                ) {
                    if (showFamilyCodeMode && careCircleBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        AutoFitCtaText(text = "Looking Up Invite...", tier = CtaTextTier.PRIMARY)
                    } else {
                        AutoFitCtaText(
                            text = if (showFamilyCodeMode) "Review Family Invite" else "Save & Check Alarms",
                            tier = CtaTextTier.HERO
                        )
                    }
                }
            }
        }
    }
}
