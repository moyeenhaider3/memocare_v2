package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Reminder
import com.example.firebase.JoinRequest
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.SkipReasonDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.categoryIcon
import com.example.ui.components.categoryTint
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.AlarmReadinessChecker
import com.example.util.TimeFormatters
import com.example.util.TtsSpeaker
import java.util.Calendar

private enum class TodayFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    DONE("Done")
}

@Composable
fun TodayScreen(
    viewModel: CareViewModel,
    onOpenRoutines: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuidedPermissions: () -> Unit = onOpenSettings,
    onAddReminder: () -> Unit,
    onEditReminder: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val allReminders by viewModel.allReminders.collectAsStateWithLifecycle()
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()
    val patientCircle by viewModel.patientCircle.collectAsStateWithLifecycle()
    val activeFamilyNotes by viewModel.activeFamilyNotes.collectAsStateWithLifecycle()
    val pendingJoinRequests by viewModel.pendingJoinRequests.collectAsStateWithLifecycle()
    val careCircleBusy by viewModel.careCircleBusy.collectAsStateWithLifecycle()
    val care = LocalMemoCareColors.current

    val ttsSpeaker = remember { TtsSpeaker(context) }
    DisposableEffect(Unit) {
        onDispose { ttsSpeaker.shutdown() }
    }

    var selectedFilter by remember { mutableStateOf(TodayFilter.ALL) }
    var mealsExpanded by remember { mutableStateOf(false) }
    var skipDialogTarget by remember { mutableStateOf<Reminder?>(null) }
    var runAnywayCandidate by remember { mutableStateOf<ChainTreeNode?>(null) }

    var permRefreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permRefreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val alarmReadiness = remember(permRefreshTick) { AlarmReadinessChecker.check(context) }

    val todayDow = remember { Calendar.getInstance().get(Calendar.DAY_OF_WEEK) }
    val activeToday = remember(allReminders, todayDow) {
        allReminders.filter { it.isActive && it.isActiveOnDay(todayDow) }
    }

    val chainTrees = remember(activeToday) { CareViewModel.buildChainTrees(activeToday) }
    val flattened = remember(chainTrees) { CareViewModel.flattenTree(chainTrees) }

    val totalCount = flattened.size
    val doneCount = flattened.count { it.reminder.lastAction == "DONE" }

    // Up Next spotlight: overdue first, then earliest pending scheduled reminder
    val spotlightNode = remember(flattened) {
        val pendingScheduled = flattened.filter { node ->
            val r = node.reminder
            (r.lastAction == null || r.lastAction == "SNOOZED") && !r.scheduledTime.isNullOrBlank()
        }
        pendingScheduled.minWithOrNull(
            compareBy<ChainTreeNode> { node ->
                val overdue = TimeFormatters.overdueMinutes(node.reminder)
                if (overdue != null && overdue > 0) 0 else 1
            }.thenBy { node ->
                TimeFormatters.minutesOfDay(node.reminder.scheduledTime) ?: Int.MAX_VALUE
            }
        )
    }

    val filteredFlat = remember(flattened, selectedFilter) {
        when (selectedFilter) {
            TodayFilter.ALL -> flattened
            TodayFilter.PENDING -> flattened.filter {
                it.reminder.lastAction == null ||
                    it.reminder.lastAction == "SNOOZED" ||
                    it.reminder.lastAction == "PAUSED_BY_PARENT"
            }
            TodayFilter.DONE -> flattened.filter {
                it.reminder.lastAction in listOf("DONE", "SKIPPED", "MISSED")
            }
        }
    }

    val bucketOrder = listOf("Morning", "Afternoon", "Evening", "Bedtime", "Waiting on Previous Step")
    val groupedByBucket = remember(filteredFlat, allReminders) {
        val rootTimeById = allReminders.associate { it.id to it.scheduledTime }
        val map = linkedMapOf<String, MutableList<ChainTreeNode>>()
        bucketOrder.forEach { map[it] = mutableListOf() }

        filteredFlat.forEach { node ->
            val effectiveTime = node.reminder.scheduledTime
                ?: node.reminder.parentId?.let { rootTimeById[it] }
            val bucket = if (!node.reminder.isChainStart && node.reminder.scheduledTime == null && node.reminder.lastAction == null) {
                TimeFormatters.timeBucketFor(effectiveTime)
            } else {
                TimeFormatters.timeBucketFor(node.reminder.scheduledTime)
            }
            map.getOrPut(bucket) { mutableListOf() }.add(node)
        }
        map.filterValues { it.isNotEmpty() }
    }

    val careCircleConnected = patientCircle?.caregiverUids?.isNotEmpty() == true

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Compact Adaptive Header
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val greeting = TimeFormatters.greetingForHour()
                        val displayName = prefs.userName.trim()
                        Text(
                            text = if (displayName.isNotEmpty()) "$greeting, $displayName" else greeting,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    if (totalCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (doneCount == totalCount) care.doneContainer else MaterialTheme.colorScheme.primaryContainer,
                            border = if (care.isHighContrast) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null
                        ) {
                            Text(
                                text = "$doneCount/$totalCount Done",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (doneCount == totalCount) care.onDoneContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 1.25 Dual-Sided Trial Transparency Notice (Informs Patient before/after Caregiver alerts pause)
            val caregiverAlertNotices = patientCircle?.caregiverAlertNotices().orEmpty()
            if (caregiverAlertNotices.isNotEmpty()) {
                item(key = "patient_caregiver_alert_notice") {
                    val endingSoon = caregiverAlertNotices.filter {
                        it.kind == com.example.firebase.CaregiverAlertNoticeKind.ENDING_SOON
                    }
                    val paused = caregiverAlertNotices.filter {
                        it.kind == com.example.firebase.CaregiverAlertNoticeKind.PAUSED
                    }
                    val title = if (paused.isNotEmpty()) {
                        val names = paused.joinToString(", ") { it.caregiverName }
                        "Caregiver Alerts Paused for $names"
                    } else {
                        val minDays = endingSoon.minOf { it.daysRemaining }
                        val names = endingSoon.joinToString(", ") { it.caregiverName }
                        "$names's Alert Trial Ends in $minDays Day${if (minDays == 1) "" else "s"}"
                    }
                    val body = if (paused.isNotEmpty()) {
                        "Automatic missed-dose alerts to them are currently paused. They can still check your progress manually in the app, and your own reminders, alarms, and Doctor PDFs stay free forever."
                    } else {
                        "After their 30-day caregiver trial ends, they won't receive automatic missed-dose alerts unless they upgrade. You never need to pay — your own reminders and alarms keep working normally."
                    }

                    CareCard(
                        containerColor = care.warningContainer,
                        borderColor = care.warning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("patient_caregiver_trial_notice_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Caregiver alert notice",
                                tint = care.onWarningContainer
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = care.onWarningContainer
                                )
                                Text(
                                    text = body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.onWarningContainer
                                )
                            }
                        }
                    }
                }
            }

            // 1.5 Gentle Family Note Banner from Caregiver
            if (activeFamilyNotes.isNotEmpty()) {
                val note = activeFamilyNotes.first()
                item(key = "family_note_${note.id}") {
                    CareCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        borderColor = MaterialTheme.colorScheme.primary
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VolunteerActivism,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Note from ${note.senderName.ifBlank { "Family" }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        ttsSpeaker.speak(
                                            "Note from ${note.senderName}: ${note.message}",
                                            slowAndClear = prefs.ttsSlowSpeed
                                        )
                                    },
                                    modifier = Modifier.testTag("family_note_speak_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VolumeUp,
                                        contentDescription = "Read note aloud",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Text(
                                text = note.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = { viewModel.dismissFamilyNote(note.id) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("family_note_dismiss_button"),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    AutoFitCtaText(text = "Got it", tier = CtaTextTier.COMPACT)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Paused Today Banner (only when paused)
            if (prefs.isPausedToday) {
                item(key = "paused_banner") {
                    CareCard(
                        containerColor = care.warningContainer,
                        borderColor = care.warning
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PauseCircle,
                                contentDescription = "Alerts paused",
                                tint = care.onWarningContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Alerts paused for today",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = care.onWarningContainer
                                )
                                Text(
                                    text = "They will automatically resume tomorrow morning.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.onWarningContainer
                                )
                            }
                            FilledTonalButton(
                                onClick = { viewModel.setPausedToday(false) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("resume_today_button"),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                AutoFitCtaText(text = "Resume", tier = CtaTextTier.COMPACT)
                            }
                        }
                    }
                }
            }

            // 2.5 Pending Caregiver Approval Requests (Explicit Patient Consent)
            if (pendingJoinRequests.isNotEmpty()) {
                items(pendingJoinRequests, key = { "join_req_${it.caregiverUid}" }) { req ->
                    PendingCaregiverConsentCard(
                        request = req,
                        busy = careCircleBusy,
                        onApprove = { viewModel.approveJoinRequest(req) },
                        onDecline = { viewModel.declineJoinRequest(req) }
                    )
                }
            }

            // 3. Persistent Non-Dismissible Alarm Reliability Warning when alarms may fail
            if (alarmReadiness.hasCriticalRisk) {
                item(key = "reliability_critical_warning") {
                    CareCard(
                        containerColor = care.skippedContainer,
                        borderColor = care.skipped,
                        modifier = Modifier.testTag("today_alarm_risk_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Alarms may not ring",
                                    tint = care.skipped
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Alarms may not ring reliably",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = care.skipped
                                    )
                                    Text(
                                        text = alarmReadiness.missingCriticalSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Button(
                                onClick = onOpenGuidedPermissions,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("fix_reliability_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                CtaButtonContent(
                                    text = "Fix Alarm Permissions & Test",
                                    leadingIcon = Icons.Rounded.NotificationsActive,
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                        }
                    }
                }
            } else if (!alarmReadiness.testAlertPassed && activeToday.isNotEmpty()) {
                item(key = "test_alert_prompt") {
                    CareCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Verify your alarm sound",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Run a quick 5-second test alert to be sure.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.subtleText
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenGuidedPermissions,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("today_run_test_alert_button"),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                AutoFitCtaText(text = "Test", tier = CtaTextTier.COMPACT)
                            }
                        }
                    }
                }
            }

            // 4. Spotlight Hero Card OR Empty State OR All Done Card
            item(key = "spotlight") {
                when {
                    activeToday.isEmpty() -> {
                        EmptyTodayCard(
                            onAddReminder = onAddReminder,
                            onExplorePacks = onOpenRoutines
                        )
                    }
                    spotlightNode != null -> {
                        SpotlightHeroCard(
                            node = spotlightNode,
                            snoozeMinutes = prefs.snoozeDuration,
                            onSpeak = {
                                val r = spotlightNode.reminder
                                val timeSpeak = TimeFormatters.formatTime12Hour(r.scheduledTime)
                                val noteSpeak = if (r.notes.isNotBlank()) ". ${r.notes}" else ""
                                ttsSpeaker.speak(
                                    "Up next at $timeSpeak: ${r.name}$noteSpeak",
                                    slowAndClear = prefs.ttsSlowSpeed
                                )
                            },
                            onMarkDone = { viewModel.markReminderAction(spotlightNode.reminder.id, "DONE") },
                            onSnooze = { viewModel.markReminderAction(spotlightNode.reminder.id, "SNOOZED") },
                            onSkip = { skipDialogTarget = spotlightNode.reminder }
                        )
                    }
                    else -> {
                        AllDoneTodayCard(doneCount = doneCount, totalCount = totalCount)
                    }
                }
            }

            // 5. Compact Expandable "Just Happened?" Live Routine Trigger
            if (activeToday.isNotEmpty()) {
                item(key = "just_happened") {
                    JustHappenedBar(
                        expanded = mealsExpanded,
                        todayShifts = prefs.todayShifts,
                        onToggleExpand = { mealsExpanded = !mealsExpanded },
                        onTriggerAnchor = { anchor -> viewModel.triggerMealShiftNow(anchor) },
                        onResetAnchor = { anchor -> viewModel.resetMealShift(anchor) }
                    )
                }
            }

            // 6. Inline Filter Pills
            if (activeToday.isNotEmpty()) {
                item(key = "filters") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TodayFilter.entries.forEach { filter ->
                            val selected = selectedFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { selectedFilter = filter },
                                label = {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("today_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 7. Time-of-Day Grouped Reminder Timeline
            groupedByBucket.forEach { (bucketTitle, nodes) ->
                item(key = "bucket_header_$bucketTitle") {
                    Text(
                        text = bucketTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = care.subtleText,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                    )
                }

                items(nodes, key = { "today_item_${it.reminder.id}" }) { node ->
                    TodayReminderRow(
                        node = node,
                        snoozeMinutes = prefs.snoozeDuration,
                        onDone = { viewModel.markReminderAction(node.reminder.id, "DONE") },
                        onSnooze = { viewModel.markReminderAction(node.reminder.id, "SNOOZED") },
                        onSkip = { skipDialogTarget = node.reminder },
                        onRunAnyway = { runAnywayCandidate = node },
                        onEdit = { onEditReminder(node.reminder.id) }
                    )
                }
            }
        }
    }

    skipDialogTarget?.let { target ->
        SkipReasonDialog(
            reminderName = target.name,
            careCircleConnected = careCircleConnected,
            onConfirmSkip = { reason ->
                viewModel.markReminderAction(target.id, "SKIPPED", reason)
                skipDialogTarget = null
            },
            onDismiss = { skipDialogTarget = null }
        )
    }

    runAnywayCandidate?.let { candidate ->
        RunAnywaySafetyDialog(
            reminderName = candidate.reminder.name,
            skippedParentName = candidate.parentName ?: "the previous step",
            onConfirmRunAnyway = {
                viewModel.overridePausedChild(candidate.reminder.id, candidate.reminder.name)
                runAnywayCandidate = null
            },
            onDismiss = { runAnywayCandidate = null }
        )
    }
}

@Composable
private fun PendingCaregiverConsentCard(
    request: JoinRequest,
    busy: Boolean,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    val care = LocalMemoCareColors.current
    CareCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        borderColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("pending_caregiver_card_${request.caregiverUid}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${request.caregiverName.ifBlank { "A family member" }} wants to join",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (request.caregiverEmail.isNotBlank()) {
                        Text(
                            text = request.caregiverEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Text(
                text = "If you approve, they can see whether today's reminders are Done, Skipped, or Missed, when your app last synced, and help adjust schedules. You can remove them anytime in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("decline_caregiver_${request.caregiverUid}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(
                        text = "Decline",
                        tier = CtaTextTier.COMPACT,
                        color = care.skipped
                    )
                }
                Button(
                    onClick = onApprove,
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("approve_caregiver_${request.caregiverUid}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    CtaButtonContent(
                        text = "Approve",
                        leadingIcon = Icons.Rounded.Check,
                        tier = CtaTextTier.COMPACT
                    )
                }
            }
        }
    }
}

@Composable
internal fun RunAnywaySafetyDialog(
    reminderName: String,
    skippedParentName: String,
    onConfirmRunAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    val care = LocalMemoCareColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Safety warning",
                tint = care.skipped,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Safety Check Before Running",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "\"$reminderName\" was automatically paused because \"$skippedParentName\" was skipped or missed today.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = care.warningContainer
                ) {
                    Text(
                        text = "Taking a linked medication out of order or without the previous step (such as a meal or prior dose) can be unsafe. Please check your prescription label or consult your doctor or pharmacist before running anyway.",
                        style = MaterialTheme.typography.bodySmall,
                        color = care.onWarningContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmRunAnyway,
                colors = ButtonDefaults.buttonColors(
                    containerColor = care.skipped,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("run_anyway_confirm_button"),
                contentPadding = CtaButtonDefaults.CompactPadding
            ) {
                AutoFitCtaText(text = "I Understand — Run Anyway", tier = CtaTextTier.COMPACT)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("run_anyway_cancel_button"),
                contentPadding = CtaButtonDefaults.CompactPadding
            ) {
                AutoFitCtaText(text = "Keep Paused", tier = CtaTextTier.COMPACT)
            }
        }
    )
}

@Composable
private fun SpotlightHeroCard(
    node: ChainTreeNode,
    snoozeMinutes: Int,
    onSpeak: () -> Unit,
    onMarkDone: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit
) {
    val r = node.reminder
    val care = LocalMemoCareColors.current
    val overdue = TimeFormatters.overdueMinutes(r)
    val isOverdue = overdue != null && overdue > 0
    val accentBg = if (isOverdue) care.warningContainer else MaterialTheme.colorScheme.primaryContainer
    val accentFg = if (isOverdue) care.onWarningContainer else MaterialTheme.colorScheme.onPrimaryContainer

    CareCard(
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = if (isOverdue) care.warning else MaterialTheme.colorScheme.primary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = accentBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isOverdue) Icons.Rounded.Schedule else Icons.Rounded.Upcoming,
                            contentDescription = null,
                            tint = accentFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isOverdue) {
                                "DUE ${TimeFormatters.formatDurationHuman(overdue!!)} AGO"
                            } else {
                                "UP NEXT • ${TimeFormatters.formatTime12Hour(r.scheduledTime)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentFg
                        )
                    }
                }

                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.testTag("spotlight_speak_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Read reminder aloud",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val (iconBg, iconFg) = categoryTint(r.type)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(r.type),
                        contentDescription = r.type,
                        tint = iconFg,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = r.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = TimeFormatters.describeSchedule(r, node.parentName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = care.subtleText
                    )
                }
            }

            if (r.notes.isNotBlank()) {
                Text(
                    text = r.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = onMarkDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("spotlight_done_button"),
                shape = RoundedCornerShape(16.dp),
                contentPadding = CtaButtonDefaults.StandardPadding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                CtaButtonContent(
                    text = "Mark Done",
                    leadingIcon = Icons.Rounded.CheckCircle,
                    tier = CtaTextTier.PRIMARY,
                    iconSize = 22.dp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("spotlight_snooze_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    CtaButtonContent(
                        text = "Snooze ${snoozeMinutes}m",
                        leadingIcon = Icons.Rounded.Snooze,
                        tier = CtaTextTier.COMPACT,
                        iconSize = 18.dp
                    )
                }

                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("spotlight_skip_button"),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(
                        text = "Skip",
                        tier = CtaTextTier.COMPACT,
                        color = care.skipped
                    )
                }
            }
        }
    }
}

@Composable
private fun AllDoneTodayCard(doneCount: Int, totalCount: Int) {
    val care = LocalMemoCareColors.current
    CareCard(
        containerColor = care.doneContainer,
        borderColor = care.done
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "All reminders complete",
                tint = care.done,
                modifier = Modifier.size(40.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "All caught up for today",
                    style = MaterialTheme.typography.titleLarge,
                    color = care.onDoneContainer
                )
                Text(
                    text = "You completed $doneCount of $totalCount scheduled tasks. Everything resets fresh tomorrow morning.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = care.onDoneContainer
                )
            }
        }
    }
}

@Composable
private fun EmptyTodayCard(
    onAddReminder: () -> Unit,
    onExplorePacks: () -> Unit
) {
    val care = LocalMemoCareColors.current
    CareCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Your daily care plan is ready",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Add your first reminder from your prescription, or fill a blank Routine Template with your own medicine names and timings.",
                style = MaterialTheme.typography.bodyMedium,
                color = care.subtleText
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAddReminder,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("empty_add_reminder_button"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = CtaButtonDefaults.StandardPadding
            ) {
                CtaButtonContent(
                    text = "Add First Reminder",
                    leadingIcon = Icons.Rounded.Add,
                    tier = CtaTextTier.PRIMARY
                )
            }
            OutlinedButton(
                onClick = onExplorePacks,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("empty_explore_packs_button"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = CtaButtonDefaults.StandardPadding
            ) {
                CtaButtonContent(
                    text = "Browse Routine Templates",
                    leadingIcon = Icons.Rounded.EditNote,
                    tier = CtaTextTier.PRIMARY
                )
            }
        }
    }
}

@Composable
private fun JustHappenedBar(
    expanded: Boolean,
    todayShifts: Map<String, String>,
    onToggleExpand: () -> Unit,
    onTriggerAnchor: (String) -> Unit,
    onResetAnchor: (String) -> Unit
) {
    val care = LocalMemoCareColors.current
    val anchors = listOf(
        "WakeUp" to "Wake Up",
        "Breakfast" to "Breakfast",
        "Lunch" to "Lunch",
        "Dinner" to "Dinner",
        "Sleep" to "Bedtime"
    )

    CareCard(
        onClick = onToggleExpand,
        modifier = Modifier.testTag("just_happened_toggle")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Just Happened?",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (todayShifts.isEmpty()) {
                                "Tap a meal if today's schedule shifted"
                            } else {
                                "Shifted today: ${todayShifts.keys.joinToString { TimeFormatters.anchorLabel(it) }}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse routine shift" else "Expand routine shift",
                    tint = care.subtleText
                )
            }

            AnimatedVisibility(visible = expanded) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(anchors) { (key, label) ->
                        val shiftedTime = todayShifts[key]
                        if (shiftedTime != null) {
                            InputChip(
                                selected = true,
                                onClick = { onResetAnchor(key) },
                                label = {
                                    Text("$label ${TimeFormatters.formatTime12Hour(shiftedTime)}")
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Reset $label shift",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("meal_shift_reset_$key")
                            )
                        } else {
                            AssistChip(
                                onClick = { onTriggerAnchor(key) },
                                label = { Text("$label Now") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("meal_shift_$key")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayReminderRow(
    node: ChainTreeNode,
    snoozeMinutes: Int,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit,
    onRunAnyway: () -> Unit,
    onEdit: () -> Unit
) {
    val r = node.reminder
    val care = LocalMemoCareColors.current
    val indentDp = (node.depth * 18).coerceAtMost(54).dp
    val isDone = r.lastAction == "DONE"
    val isPausedByParent = r.lastAction == "PAUSED_BY_PARENT"
    val isWaitingForParent = !r.isChainStart && r.scheduledTime == null && r.lastAction == null
    val overdue = TimeFormatters.overdueMinutes(r)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp),
        verticalAlignment = Alignment.Top
    ) {
        if (node.depth > 0) {
            Icon(
                imageVector = Icons.Rounded.SubdirectoryArrowRight,
                contentDescription = "Follow-up step",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 16.dp, end = 6.dp)
                    .size(20.dp)
            )
        }

        CareCard(
            modifier = Modifier
                .weight(1f)
                .testTag("today_card_${r.id}"),
            containerColor = if (isDone) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.surface,
            onClick = onEdit
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val (iconBg, iconFg) = categoryTint(r.type)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isDone) care.doneContainer else iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDone) Icons.Rounded.Check else categoryIcon(r.type),
                            contentDescription = r.type,
                            tint = if (isDone) care.done else iconFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = r.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                        )
                        val timeOrWait = when {
                            isWaitingForParent -> "Waits for ${node.parentName ?: "previous step"}"
                            isPausedByParent -> "Paused because ${node.parentName ?: "previous step"} was skipped"
                            else -> "${TimeFormatters.formatTime12Hour(r.scheduledTime)} • ${TimeFormatters.describeSchedule(r, node.parentName)}"
                        }
                        Text(
                            text = timeOrWait,
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                        if (r.updatedByRole == "caregiver" && r.updatedByName.isNotBlank()) {
                            Text(
                                text = "Updated by ${r.updatedByName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    StatusPill(action = r.lastAction, overdueMinutes = overdue)
                }

                if (r.notes.isNotBlank() && !isDone) {
                    Text(
                        text = r.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Inline quick actions
                when {
                    isPausedByParent -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            FilledTonalButton(
                                onClick = onRunAnyway,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("run_anyway_${r.id}"),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                CtaButtonContent(
                                    text = "Run Anyway",
                                    leadingIcon = Icons.Rounded.PlayArrow,
                                    tier = CtaTextTier.COMPACT,
                                    iconSize = 18.dp
                                )
                            }
                        }
                    }
                    r.lastAction == null || r.lastAction == "SNOOZED" -> {
                        if (!isWaitingForParent) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onDone,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_done_${r.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    CtaButtonContent(
                                        text = "Done",
                                        leadingIcon = Icons.Rounded.Check,
                                        tier = CtaTextTier.COMPACT,
                                        iconSize = 18.dp
                                    )
                                }
                                OutlinedButton(
                                    onClick = onSnooze,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_snooze_${r.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = CtaButtonDefaults.CompactPadding
                                ) {
                                    AutoFitCtaText(
                                        text = "${snoozeMinutes}m",
                                        tier = CtaTextTier.COMPACT
                                    )
                                }
                                TextButton(
                                    onClick = onSkip,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_skip_${r.id}"),
                                    contentPadding = CtaButtonDefaults.TightPadding
                                ) {
                                    AutoFitCtaText(
                                        text = "Skip",
                                        tier = CtaTextTier.COMPACT,
                                        color = care.skipped
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
