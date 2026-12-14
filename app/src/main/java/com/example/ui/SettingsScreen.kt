package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.analytics.InviteChannel
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.PairingDirection
import com.example.billing.BillingManager
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.AlarmReadinessChecker
import com.example.util.InviteLinkHelper
import com.example.util.TimeFormatters
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: CareViewModel,
    onOpenGuide: () -> Unit,
    onOpenPaywall: () -> Unit,
    onOpenGuidedPermissions: () -> Unit = {},
    onSwitchToCaregiverMode: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()
    val patientCircle by viewModel.patientCircle.collectAsStateWithLifecycle()
    val pendingJoinRequests by viewModel.pendingJoinRequests.collectAsStateWithLifecycle()
    val careCircleBusy by viewModel.careCircleBusy.collectAsStateWithLifecycle()
    val care = LocalMemoCareColors.current

    val billingManager = remember { BillingManager.getInstance(context) }
    val entitlement by billingManager.entitlement.collectAsState()
    val isSubscribed = entitlement.isSubscribed

    // Local editable fields synced with prefs
    var userName by remember(prefs.userName) { mutableStateOf(prefs.userName) }
    var userPhone by remember(prefs.userPhone) { mutableStateOf(prefs.userPhone) }

    var snoozeSlider by remember(prefs.snoozeDuration) { mutableFloatStateOf(prefs.snoozeDuration.toFloat()) }
    var escalationSlider by remember(prefs.escalationDelay) { mutableFloatStateOf(prefs.escalationDelay.toFloat()) }

    // Refresh permission checklist on resume
    var permRefreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permRefreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        permRefreshTick++
    }

    val permStatus = remember(permRefreshTick) { AlarmReadinessChecker.check(context) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "settings_header") {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // 1. Care Circle & 6-Character Invite Code
            item(key = "care_circle") {
                val inviteCode = patientCircle?.inviteCode.orEmpty()
                val caregivers = patientCircle?.caregiverUids.orEmpty()
                val caregiverNames = patientCircle?.caregiverNames.orEmpty()

                SettingsSectionCard(title = "Care Circle & Family Sync", icon = Icons.Rounded.Diversity1) {
                    Text(
                        text = "Share this 6-character code with a trusted family member. Codes expire in 72 hours, and you must explicitly approve every caregiver before anything is shared.",
                        style = MaterialTheme.typography.bodySmall,
                        color = care.subtleText
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "YOUR CARE CIRCLE CODE (72H EXPIRY)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = inviteCode.ifBlank { "Loading..." },
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    letterSpacing = 6.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("settings_invite_code_text")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (inviteCode.isNotBlank()) {
                                            val msg = InviteLinkHelper.buildPatientInviteMessage(
                                                patientName = prefs.userName,
                                                code = inviteCode
                                            )
                                            InviteLinkHelper.shareViaWhatsApp(context, msg)
                                            MemoCareAnalytics.trackInviteSent(
                                                context,
                                                InviteChannel.WHATSAPP,
                                                PairingDirection.PATIENT_FIRST
                                            )
                                        }
                                    },
                                    enabled = inviteCode.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_share_whatsapp_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "WhatsApp",
                                        leadingIcon = Icons.Rounded.Chat,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (inviteCode.isNotBlank()) {
                                            val msg = InviteLinkHelper.buildPatientInviteMessage(
                                                patientName = prefs.userName,
                                                code = inviteCode
                                            )
                                            InviteLinkHelper.shareViaSms(context, msg)
                                            MemoCareAnalytics.trackInviteSent(
                                                context,
                                                InviteChannel.SMS,
                                                PairingDirection.PATIENT_FIRST
                                            )
                                        }
                                    },
                                    enabled = inviteCode.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_share_code_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "SMS",
                                        leadingIcon = Icons.Rounded.Sms,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        if (inviteCode.isNotBlank()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("MemoCare Code", inviteCode))
                                            Toast.makeText(context, "Code $inviteCode copied", Toast.LENGTH_SHORT).show()
                                            MemoCareAnalytics.trackInviteSent(
                                                context,
                                                InviteChannel.CODE_COPY,
                                                PairingDirection.PATIENT_FIRST
                                            )
                                        }
                                    },
                                    enabled = inviteCode.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_copy_code_button"),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Copy Code",
                                        leadingIcon = Icons.Rounded.ContentCopy,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.regenerateCareCircleCode() },
                                    enabled = !careCircleBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_regenerate_code_button"),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Refresh Code",
                                        leadingIcon = Icons.Rounded.Refresh,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                            }
                        }
                    }

                    if (pendingJoinRequests.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        Text(
                            text = "Pending Caregiver Requests (${pendingJoinRequests.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        pendingJoinRequests.forEach { req ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = req.caregiverName.ifBlank { "Family Caregiver" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Will see today's Done/Skipped/Missed status, last-synced time, and can help edit schedules.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = care.subtleText
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { viewModel.declineJoinRequest(req) },
                                            enabled = !careCircleBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                            contentPadding = CtaButtonDefaults.CompactPadding
                                        ) {
                                            AutoFitCtaText(text = "Decline", tier = CtaTextTier.COMPACT, color = care.skipped)
                                        }
                                        Button(
                                            onClick = { viewModel.approveJoinRequest(req) },
                                            enabled = !careCircleBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                            contentPadding = CtaButtonDefaults.CompactPadding
                                        ) {
                                            AutoFitCtaText(text = "Approve", tier = CtaTextTier.COMPACT)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Text(
                        text = "Connected Caregivers (${caregivers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (caregivers.isEmpty()) {
                        Text(
                            text = "No family caregivers connected yet. Share your code above to invite someone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                    } else {
                        val noticesByUid = remember(patientCircle) {
                            patientCircle?.caregiverAlertNotices().orEmpty().associateBy { it.caregiverUid }
                        }
                        caregivers.forEach { cgUid ->
                            val cgName = caregiverNames[cgUid].orEmpty().ifBlank { "Family Caregiver" }
                            val notice = noticesByUid[cgUid]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(cgName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        if (notice != null) {
                                            Text(
                                                text = if (notice.kind == com.example.firebase.CaregiverAlertNoticeKind.PAUSED) {
                                                    "View-only mode — automatic missed-dose alerts paused"
                                                } else {
                                                    "Automatic alerts end in ${notice.daysRemaining}d unless caregiver upgrades"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = care.onWarningContainer
                                            )
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = { viewModel.removeCaregiver(cgUid, cgName) },
                                    enabled = !careCircleBusy,
                                    contentPadding = CtaButtonDefaults.TightPadding
                                ) {
                                    AutoFitCtaText(
                                        text = "Remove",
                                        tier = CtaTextTier.COMPACT,
                                        color = care.skipped
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    OutlinedTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        label = { Text("Your Name") },
                        placeholder = { Text("e.g., Grandma Meera") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_user_name")
                    )

                    OutlinedTextField(
                        value = userPhone,
                        onValueChange = { userPhone = it.take(32) },
                        label = { Text("Your Phone Number (optional, for 1-tap family call)") },
                        placeholder = { Text("+1 555 123 4567") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_user_phone")
                    )

                    Button(
                        onClick = { viewModel.updatePatientCareProfile(userName, userPhone) },
                        enabled = !careCircleBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("settings_save_profile_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        AutoFitCtaText(text = "Save Care Circle Profile", tier = CtaTextTier.PRIMARY)
                    }
                }
            }

            // 2. Appearance, Text Size & Voice Comfort
            item(key = "comfort_settings") {
                SettingsSectionCard(title = "Display & Spoken Voice", icon = Icons.Rounded.Visibility) {
                    Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        MemoCareThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.updateThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, MemoCareThemeMode.entries.size),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_theme_${mode.prefValue}")
                            ) {
                                AutoFitCtaText(
                                    text = when (mode) {
                                        MemoCareThemeMode.WARM_LIGHT -> "Light"
                                        MemoCareThemeMode.WARM_NIGHT -> "Night"
                                        MemoCareThemeMode.HIGH_CONTRAST -> "Contrast"
                                    },
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                        }
                    }

                    Text("Text Size", style = MaterialTheme.typography.titleSmall)
                    val sizes = listOf("Medium" to "Medium", "Large" to "Large", "Extra Large" to "XL")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        sizes.forEachIndexed { idx, (prefVal, shortLabel) ->
                            SegmentedButton(
                                selected = prefs.textSize == prefVal,
                                onClick = { viewModel.updateTextSize(prefVal) },
                                shape = SegmentedButtonDefaults.itemShape(idx, sizes.size),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_text_size_${shortLabel.lowercase()}")
                            ) {
                                AutoFitCtaText(text = shortLabel, tier = CtaTextTier.COMPACT)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Read Alerts Aloud", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Speaks the medicine name when an alarm rings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = care.subtleText
                            )
                        }
                        Switch(
                            checked = prefs.ttsEnabled,
                            onCheckedChange = { viewModel.updateTtsSettings(enabled = it) },
                            modifier = Modifier.testTag("settings_tts_switch")
                        )
                    }

                    if (prefs.ttsEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Slow & Clear Voice", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Easier to follow at a calm, unhurried pace.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.subtleText
                                )
                            }
                            Switch(
                                checked = prefs.ttsSlowSpeed,
                                onCheckedChange = { viewModel.updateTtsSettings(slowSpeed = it) },
                                modifier = Modifier.testTag("settings_tts_slow_switch")
                            )
                        }
                    }
                }
            }

            // 3. Pause Today & Timing Sliders
            item(key = "timing_pause") {
                SettingsSectionCard(title = "Pause & Alert Timing", icon = Icons.Rounded.Timer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pause All Alerts Today", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Useful for travel or hospital visits. Resumes tomorrow automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = care.subtleText
                            )
                        }
                        Switch(
                            checked = prefs.isPausedToday,
                            onCheckedChange = { viewModel.setPausedToday(it) },
                            modifier = Modifier.testTag("settings_pause_today_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Text(
                        text = "Snooze Duration: ${snoozeSlider.roundToInt()} minutes",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = snoozeSlider,
                        onValueChange = { snoozeSlider = it },
                        onValueChangeFinished = {
                            viewModel.updateTimingPrefs(snoozeSlider.roundToInt(), escalationSlider.roundToInt())
                        },
                        valueRange = 5f..30f,
                        steps = 4,
                        modifier = Modifier.testTag("settings_snooze_slider")
                    )

                    Text(
                        text = "Unanswered Follow-Up Delay: ${escalationSlider.roundToInt()} minutes",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = escalationSlider,
                        onValueChange = { escalationSlider = it },
                        onValueChangeFinished = {
                            viewModel.updateTimingPrefs(snoozeSlider.roundToInt(), escalationSlider.roundToInt())
                        },
                        valueRange = 2f..15f,
                        steps = 12,
                        modifier = Modifier.testTag("settings_escalation_slider")
                    )
                }
            }

            // 4. Daily Routine Times (2-Column Grid)
            item(key = "routine_times") {
                SettingsSectionCard(title = "Daily Routine Times", icon = Icons.Rounded.WbSunny) {
                    Text(
                        text = "Tap any time to adjust. All meal-linked reminders recalculate automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = care.subtleText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RoutineTimeTile(
                            label = "Wake Up",
                            time24 = prefs.mealWakeup,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimeFormatters.showTimePicker(context, prefs.mealWakeup) {
                                    viewModel.updateMealTime("meal_wakeup", it)
                                }
                            }
                        )
                        RoutineTimeTile(
                            label = "Breakfast",
                            time24 = prefs.mealBreakfast,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimeFormatters.showTimePicker(context, prefs.mealBreakfast) {
                                    viewModel.updateMealTime("meal_breakfast", it)
                                }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RoutineTimeTile(
                            label = "Lunch",
                            time24 = prefs.mealLunch,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimeFormatters.showTimePicker(context, prefs.mealLunch) {
                                    viewModel.updateMealTime("meal_lunch", it)
                                }
                            }
                        )
                        RoutineTimeTile(
                            label = "Dinner",
                            time24 = prefs.mealDinner,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimeFormatters.showTimePicker(context, prefs.mealDinner) {
                                    viewModel.updateMealTime("meal_dinner", it)
                                }
                            }
                        )
                    }
                    RoutineTimeTile(
                        label = "Bedtime",
                        time24 = prefs.mealSleep,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            TimeFormatters.showTimePicker(context, prefs.mealSleep) {
                                viewModel.updateMealTime("meal_sleep", it)
                            }
                        }
                    )
                }
            }

            // 5. Play-Compliant Alarm Reliability Checklist + Guided Setup & Test Alert
            item(key = "alarm_reliability") {
                SettingsSectionCard(title = "Alarm Reliability & Test Alert", icon = Icons.Rounded.VerifiedUser) {
                    if (permStatus.hasCriticalRisk) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = care.skippedContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = permStatus.missingCriticalSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = care.skipped,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    ReliabilityRow(
                        title = "Notifications",
                        granted = permStatus.notificationsGranted,
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AlarmReadinessChecker.openNotificationSettings(context)
                            }
                        }
                    )
                    ReliabilityRow(
                        title = "Exact Alarm Timing",
                        granted = permStatus.exactAlarmsGranted,
                        onAction = { AlarmReadinessChecker.openExactAlarmSettings(context) }
                    )
                    ReliabilityRow(
                        title = "Full-Screen Lock Alerts",
                        granted = permStatus.fullScreenIntentGranted,
                        onAction = { AlarmReadinessChecker.openFullScreenIntentSettings(context) }
                    )
                    ReliabilityRow(
                        title = "Unrestricted Battery",
                        granted = permStatus.batteryUnrestricted,
                        onAction = { AlarmReadinessChecker.openBatterySettings(context) }
                    )
                    ReliabilityRow(
                        title = "Test Alert Confirmed",
                        granted = permStatus.testAlertPassed,
                        onAction = {
                            val testIntent = Intent(context, AlertActivity::class.java).apply {
                                putExtra(AlertActivity.EXTRA_IS_TEST_ALERT, true)
                                putExtra("REMINDER_NAME", "Test Reminder Alert")
                                putExtra("REMINDER_NOTES", "If you can see and hear this, your alarms work.")
                                putExtra("REMINDER_TYPE", "Medical")
                            }
                            context.startActivity(testIntent)
                        }
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onOpenGuidedPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("settings_open_guided_permissions_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Open Step-by-Step Alarm Setup",
                            leadingIcon = Icons.Rounded.Checklist,
                            tier = CtaTextTier.PRIMARY
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val testIntent = Intent(context, AlertActivity::class.java).apply {
                                putExtra(AlertActivity.EXTRA_IS_TEST_ALERT, true)
                                putExtra("REMINDER_NAME", "Test Reminder Alert")
                                putExtra("REMINDER_NOTES", "If you can see and hear this clearly, your alarms are ready.")
                                putExtra("REMINDER_TYPE", "Medical")
                            }
                            context.startActivity(testIntent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("settings_preview_alert_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Run 5-Second Test Alert",
                            leadingIcon = Icons.Rounded.PlayCircle,
                            tier = CtaTextTier.PRIMARY
                        )
                    }
                }
            }

            // 6. Help & MemoCare Gold
            item(key = "help_and_gold") {
                CareCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        isSubscribed -> "MemoCare Gold Active"
                                        entitlement.daysRemainingInTrial > 0 -> "Free Trial (${entitlement.daysRemainingInTrial} days left)"
                                        else -> "Free Core Plan"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isSubscribed) "Cloud caregiver alerts & reports are active."
                                    else "On-device alarms are always free. View pricing & cloud plans.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.subtleText
                                )
                            }
                            TextButton(
                                onClick = onOpenPaywall,
                                modifier = Modifier.testTag("settings_open_paywall_button"),
                                contentPadding = CtaButtonDefaults.TightPadding
                            ) {
                                AutoFitCtaText(
                                    text = if (isSubscribed) "Manage" else "Explore",
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        TextButton(
                            onClick = onOpenGuide,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_open_guide_button"),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            CtaButtonContent(
                                text = "Open Caregiver Guide",
                                leadingIcon = Icons.Rounded.MenuBook,
                                tier = CtaTextTier.PRIMARY
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        FilledTonalButton(
                            onClick = onSwitchToCaregiverMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("settings_switch_to_caregiver_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            CtaButtonContent(
                                text = "Switch to Caregiver Mode",
                                leadingIcon = Icons.Rounded.SwapHoriz,
                                tier = CtaTextTier.PRIMARY
                            )
                        }
                        TextButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_sign_out_button"),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            CtaButtonContent(
                                text = "Sign Out",
                                leadingIcon = Icons.Rounded.Logout,
                                tier = CtaTextTier.COMPACT,
                                iconSize = 18.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    CareCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun RoutineTimeTile(
    label: String,
    time24: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val care = LocalMemoCareColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 64.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = care.subtleText)
            Text(
                text = TimeFormatters.formatTime12Hour(time24),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ReliabilityRow(
    title: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    val care = LocalMemoCareColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = if (granted) "Ready" else "Needs attention",
                tint = if (granted) care.done else care.warning
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (granted) {
            Text(
                text = "Ready",
                style = MaterialTheme.typography.labelLarge,
                color = care.done,
                fontWeight = FontWeight.Bold
            )
        } else {
            TextButton(
                onClick = onAction,
                contentPadding = CtaButtonDefaults.TightPadding
            ) {
                AutoFitCtaText(text = "Enable", tier = CtaTextTier.COMPACT)
            }
        }
    }
}
