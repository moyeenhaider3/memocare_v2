package com.example.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.AlarmReadinessChecker

private enum class GuidedPermStep(
    val title: String,
    val plainReason: String,
    val icon: ImageVector,
    val actionLabel: String,
    val isCritical: Boolean
) {
    NOTIFICATIONS(
        title = "Allow Reminder Alerts",
        plainReason = "MemoCare needs Notifications turned on so reminders can ring and appear on your screen.",
        icon = Icons.Rounded.NotificationsActive,
        actionLabel = "Allow Notifications",
        isCritical = true
    ),
    EXACT_ALARMS(
        title = "Allow On-Time Alarms",
        plainReason = "Exact Alarms let MemoCare ring at the exact minute on your prescription instead of being delayed by Android.",
        icon = Icons.Rounded.Alarm,
        actionLabel = "Allow Exact Alarms",
        isCritical = true
    ),
    FULL_SCREEN(
        title = "Wake Up Lock Screen",
        plainReason = "Full-Screen Alerts show big Done and Snooze buttons even when your phone screen is locked.",
        icon = Icons.Rounded.Smartphone,
        actionLabel = "Allow Lock-Screen Alerts",
        isCritical = false
    ),
    BATTERY(
        title = "Keep Working Overnight",
        plainReason = "Setting Battery to Unrestricted stops your phone from putting morning medication alarms to sleep.",
        icon = Icons.Rounded.BatteryChargingFull,
        actionLabel = "Open Battery Settings",
        isCritical = false
    ),
    TEST_ALERT(
        title = "Run a 5-Second Test Alert",
        plainReason = "Let's ring a practice reminder right now so you can be 100% sure you can see and hear it clearly.",
        icon = Icons.Rounded.VolumeUp,
        actionLabel = "Run Test Alert Now",
        isCritical = false
    )
}

/**
 * Play-policy-compliant guided permissions & test alert wizard.
 * Requests only needed permissions one at a time with a plain reason, followed by a live Test Alert,
 * and shows a clear warning if alarms may not work reliably.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidedPermissionsScreen(
    isStandalone: Boolean,
    finishButtonLabel: String = "Continue to Today",
    onFinish: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val careColors = LocalMemoCareColors.current

    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val readiness = remember(refreshTick) { AlarmReadinessChecker.check(context) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    // Build only the steps applicable to this Android version
    val steps = remember {
        buildList {
            add(GuidedPermStep.NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(GuidedPermStep.EXACT_ALARMS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(GuidedPermStep.FULL_SCREEN)
            }
            add(GuidedPermStep.BATTERY)
            add(GuidedPermStep.TEST_ALERT)
        }
    }

    // Focus the first incomplete step automatically, while letting users advance/revisit freely
    var currentStepIndex by remember {
        mutableIntStateOf(
            steps.indexOfFirst { step ->
                when (step) {
                    GuidedPermStep.NOTIFICATIONS -> !readiness.notificationsGranted
                    GuidedPermStep.EXACT_ALARMS -> !readiness.exactAlarmsGranted
                    GuidedPermStep.FULL_SCREEN -> !readiness.fullScreenIntentGranted
                    GuidedPermStep.BATTERY -> !readiness.batteryUnrestricted
                    GuidedPermStep.TEST_ALERT -> !readiness.testAlertPassed
                }
            }.let { if (it == -1) steps.lastIndex else it }
        )
    }

    // Automatically advance when the current permission becomes granted
    LaunchedEffect(readiness, currentStepIndex) {
        val current = steps.getOrNull(currentStepIndex) ?: return@LaunchedEffect
        val grantedNow = when (current) {
            GuidedPermStep.NOTIFICATIONS -> readiness.notificationsGranted
            GuidedPermStep.EXACT_ALARMS -> readiness.exactAlarmsGranted
            GuidedPermStep.FULL_SCREEN -> readiness.fullScreenIntentGranted
            GuidedPermStep.BATTERY -> readiness.batteryUnrestricted
            GuidedPermStep.TEST_ALERT -> false
        }
        if (grantedNow && currentStepIndex < steps.lastIndex) {
            currentStepIndex++
        }
    }

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val activeStep = steps[currentStepIndex.coerceIn(0, steps.lastIndex)]
    val activeStepGranted = when (activeStep) {
        GuidedPermStep.NOTIFICATIONS -> readiness.notificationsGranted
        GuidedPermStep.EXACT_ALARMS -> readiness.exactAlarmsGranted
        GuidedPermStep.FULL_SCREEN -> readiness.fullScreenIntentGranted
        GuidedPermStep.BATTERY -> readiness.batteryUnrestricted
        GuidedPermStep.TEST_ALERT -> readiness.testAlertPassed
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isStandalone && onBack != null) {
                TopAppBar(
                    title = {
                        Text(
                            text = "Alarm Reliability Setup",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("guided_perms_back")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 580.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Step counter pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step ${currentStepIndex + 1} of ${steps.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    if (readiness.allRecommendedReady && readiness.testAlertPassed) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = careColors.doneContainer
                        ) {
                            Text(
                                text = "All Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = careColors.onDoneContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Prominent Warning Banner if Critical Permissions are Off
                if (readiness.hasCriticalRisk) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = careColors.skippedContainer,
                        border = BorderStroke(1.5.dp, careColors.skipped),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guided_perms_critical_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Alarms may not work",
                                tint = careColors.skipped
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Alarms May Not Ring Yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = careColors.skipped
                                )
                                Text(
                                    text = readiness.missingCriticalSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Focused One-at-a-Time Action Card
                CareCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (activeStepGranted) careColors.done else MaterialTheme.colorScheme.primary
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(
                                    if (activeStepGranted) careColors.doneContainer
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (activeStepGranted) Icons.Rounded.CheckCircle else activeStep.icon,
                                contentDescription = null,
                                tint = if (activeStepGranted) careColors.done else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        Text(
                            text = activeStep.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = activeStep.plainReason,
                            style = MaterialTheme.typography.bodyLarge,
                            color = careColors.subtleText,
                            textAlign = TextAlign.Center
                        )

                        if (activeStepGranted) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = careColors.doneContainer
                            ) {
                                Text(
                                    text = if (activeStep == GuidedPermStep.TEST_ALERT) {
                                        "Test alert confirmed! Your phone is ready."
                                    } else {
                                        "Enabled and ready!"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = careColors.onDoneContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                when (activeStep) {
                                    GuidedPermStep.NOTIFICATIONS -> {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            AlarmReadinessChecker.openNotificationSettings(context)
                                        }
                                    }
                                    GuidedPermStep.EXACT_ALARMS -> {
                                        AlarmReadinessChecker.openExactAlarmSettings(context)
                                    }
                                    GuidedPermStep.FULL_SCREEN -> {
                                        AlarmReadinessChecker.openFullScreenIntentSettings(context)
                                    }
                                    GuidedPermStep.BATTERY -> {
                                        AlarmReadinessChecker.openBatterySettings(context)
                                    }
                                    GuidedPermStep.TEST_ALERT -> {
                                        val testIntent = Intent(context, AlertActivity::class.java).apply {
                                            putExtra(AlertActivity.EXTRA_IS_TEST_ALERT, true)
                                            putExtra("REMINDER_NAME", "Test Reminder Alert")
                                            putExtra(
                                                "REMINDER_NOTES",
                                                "Great news! If you can see and hear this, your alarms work."
                                            )
                                            putExtra("REMINDER_TYPE", "Medical")
                                        }
                                        context.startActivity(testIntent)
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .testTag("guided_perm_action_${activeStep.name.lowercase()}"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            CtaButtonContent(
                                text = if (activeStep == GuidedPermStep.TEST_ALERT && activeStepGranted) {
                                    "Run Test Alert Again"
                                } else {
                                    activeStep.actionLabel
                                },
                                leadingIcon = activeStep.icon,
                                tier = CtaTextTier.PRIMARY
                            )
                        }

                        if (currentStepIndex < steps.lastIndex) {
                            TextButton(
                                onClick = { currentStepIndex++ },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("guided_perm_skip_step"),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                AutoFitCtaText(
                                    text = if (activeStepGranted) "Next Step" else "Skip for now",
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                        }
                    }
                }

                // Compact Status Summary List (Tap any item to jump to it)
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Alarm Checklist",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        steps.forEachIndexed { idx, step ->
                            val isDone = when (step) {
                                GuidedPermStep.NOTIFICATIONS -> readiness.notificationsGranted
                                GuidedPermStep.EXACT_ALARMS -> readiness.exactAlarmsGranted
                                GuidedPermStep.FULL_SCREEN -> readiness.fullScreenIntentGranted
                                GuidedPermStep.BATTERY -> readiness.batteryUnrestricted
                                GuidedPermStep.TEST_ALERT -> readiness.testAlertPassed
                            }
                            Surface(
                                onClick = { currentStepIndex = idx },
                                shape = RoundedCornerShape(12.dp),
                                color = if (idx == currentStepIndex) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (isDone) "Completed" else "Pending",
                                        tint = if (isDone) careColors.done else careColors.warning
                                    )
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (idx == currentStepIndex) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isDone) "Ready" else if (step.isCritical) "Required" else "Optional",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDone) careColors.done else if (step.isCritical) careColors.skipped else careColors.subtleText,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Finish Button
                Button(
                    onClick = onFinish,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("guided_perms_finish_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = CtaButtonDefaults.StandardPadding,
                    colors = if (readiness.hasCriticalRisk) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    AutoFitCtaText(
                        text = if (readiness.hasCriticalRisk) "Continue Anyway (Alarms May Fail)" else finishButtonLabel,
                        tier = CtaTextTier.PRIMARY
                    )
                }
            }
        }
    }
}
