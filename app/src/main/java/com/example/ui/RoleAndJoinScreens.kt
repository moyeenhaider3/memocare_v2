package com.example.ui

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.firebase.CareCircleConstants
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors

@Composable
fun RoleSelectionScreen(
    displayName: String,
    isBusy: Boolean,
    errorMessage: String?,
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
                subtitle = "Get gentle spoken reminders, check off steps, and share a private 6-character Care Circle code with family.",
                buttonLabel = "Continue as Patient",
                testTag = "role_select_patient",
                enabled = !isBusy,
                onClick = onSelectPatient
            )

            RoleChoiceCard(
                icon = Icons.Rounded.Diversity1,
                badge = "Caregiver Mode",
                title = "I'm caring for a loved one",
                subtitle = "Sign in with your own Google account and enter a loved one's 6-character code to monitor daily adherence, receive skipped/missed alerts, and update routines remotely.",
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
                    trailingIcon = Icons.Rounded.ArrowForward,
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
    canCancel: Boolean,
    onJoinWithCode: (String) -> Unit,
    onSwitchToPatientMode: () -> Unit,
    onBack: (() -> Unit)? = null
) {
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
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Connect Another Loved One",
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
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }

            Text(
                text = "Join a Care Circle",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Enter the 6-character Care Circle code shown in your loved one's MemoCare Settings screen.",
                style = MaterialTheme.typography.bodyLarge,
                color = careColors.subtleText,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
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
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = "Caregiver Mode links to a loved one's separate Google account using their 6-character code. To try both modes on one phone, sign out and sign in with a second Google account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            CareCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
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
                            .heightIn(min = 56.dp)
                            .testTag("join_circle_submit_button"),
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
                            AutoFitCtaText(
                                text = "Connecting...",
                                tier = CtaTextTier.PRIMARY,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        } else {
                            CtaButtonContent(
                                text = "Connect to Care Circle",
                                leadingIcon = Icons.Rounded.CheckCircle,
                                tier = CtaTextTier.PRIMARY,
                                iconSize = 20.dp
                            )
                        }
                    }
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
