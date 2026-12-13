package com.example.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import com.example.billing.BillingManager
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.TimeFormatters
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: CareViewModel,
    onOpenGuide: () -> Unit,
    onOpenPaywall: () -> Unit,
    onSwitchToCaregiverMode: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()
    val patientCircle by viewModel.patientCircle.collectAsStateWithLifecycle()
    val careCircleBusy by viewModel.careCircleBusy.collectAsStateWithLifecycle()
    val care = LocalMemoCareColors.current

    val billingManager = remember { BillingManager.getInstance(context) }
    val isSubscribed by billingManager.isSubscribed.collectAsState()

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

    val permStatus = remember(permRefreshTick) { inspectReliabilityPermissions(context) }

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
                        text = "Share this 6-character code with a trusted family member. They enter it from their own Google account in Caregiver Mode to monitor missed or skipped alerts and help manage routines.",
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
                                text = "YOUR CARE CIRCLE CODE",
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
                                FilledTonalButton(
                                    onClick = {
                                        if (inviteCode.isNotBlank()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("MemoCare Code", inviteCode))
                                            Toast.makeText(context, "Code $inviteCode copied", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = inviteCode.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_copy_code_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Copy",
                                        leadingIcon = Icons.Rounded.ContentCopy,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (inviteCode.isNotBlank()) {
                                            val shareText = "Join my MemoCare Care Circle using code: $inviteCode\nOpen MemoCare, choose Caregiver Mode, and enter this 6-character code."
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            safeStartActivity(context, Intent.createChooser(shareIntent, "Share Care Circle Code"))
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
                                        text = "Share",
                                        leadingIcon = Icons.Rounded.Share,
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                            }
                            TextButton(
                                onClick = { viewModel.regenerateCareCircleCode() },
                                enabled = !careCircleBusy,
                                modifier = Modifier.testTag("settings_regenerate_code_button"),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                CtaButtonContent(
                                    text = "Generate New Code",
                                    leadingIcon = Icons.Rounded.Refresh,
                                    tier = CtaTextTier.COMPACT
                                )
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
                        caregivers.forEach { cgUid ->
                            val cgName = caregiverNames[cgUid].orEmpty().ifBlank { "Family Caregiver" }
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
                                    Text(cgName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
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

            // 5. 5-Point Alarm Reliability Checklist + Safe Preview Button
            item(key = "alarm_reliability") {
                SettingsSectionCard(title = "Alarm Reliability Checklist", icon = Icons.Rounded.VerifiedUser) {
                    ReliabilityRow(
                        title = "Notifications",
                        granted = permStatus.notificationsGranted,
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openAppNotificationSettings(context)
                            }
                        }
                    )
                    ReliabilityRow(
                        title = "Exact Alarm Timing",
                        granted = permStatus.exactAlarmsGranted,
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                safeStartActivity(
                                    context,
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    )
                    ReliabilityRow(
                        title = "Full-Screen Lock Alerts",
                        granted = permStatus.fullScreenGranted,
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                safeStartActivity(
                                    context,
                                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            } else {
                                openAppNotificationSettings(context)
                            }
                        }
                    )
                    ReliabilityRow(
                        title = "Display Over Other Apps",
                        granted = permStatus.overlayGranted,
                        onAction = {
                            safeStartActivity(
                                context,
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        }
                    )
                    ReliabilityRow(
                        title = "Unrestricted Battery",
                        granted = permStatus.batteryUnrestricted,
                        onAction = {
                            // Play-policy-compliant system battery optimization settings
                            safeStartActivity(
                                context,
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = {
                            val previewIntent = Intent(context, AlertActivity::class.java).apply {
                                putExtra("PREVIEW_MODE", true)
                                putExtra("REMINDER_NAME", "Morning Blood Sugar Check")
                                putExtra("REMINDER_NOTES", "Sample spoken alert preview. Tap Done to close.")
                                putExtra("REMINDER_TYPE", "Medical")
                            }
                            context.startActivity(previewIntent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("settings_preview_alert_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Preview Alert Screen & Voice",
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
                                    text = if (isSubscribed) "MemoCare Gold Active" else "MemoCare Gold",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isSubscribed) "Thank you for supporting MemoCare."
                                    else "Explore full caregiver features with a 30-day free trial.",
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

private data class ReliabilityPermissions(
    val notificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val fullScreenGranted: Boolean,
    val overlayGranted: Boolean,
    val batteryUnrestricted: Boolean
)

private fun inspectReliabilityPermissions(context: Context): ReliabilityPermissions {
    val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else true

    val exact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        am?.canScheduleExactAlarms() == true
    } else true

    val fullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.canUseFullScreenIntent() == true
    } else true

    val overlay = Settings.canDrawOverlays(context)

    val battery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    } else true

    return ReliabilityPermissions(notif, exact, fullScreen, overlay, battery)
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    safeStartActivity(context, intent)
}

private fun safeStartActivity(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}
