package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.billing.BillingManager
import com.example.firebase.CareCircleConstants
import com.example.firebase.CaregiverAlert
import com.example.firebase.LiveSummaryItem
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.StatusPill
import com.example.ui.components.categoryIcon
import com.example.ui.components.categoryTint
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.TimeFormatters
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CaregiverOverviewTab(
    state: CaregiverUiState,
    onSelectCircle: (String) -> Unit,
    onCallPatient: () -> Unit,
    onOpenSendNote: () -> Unit,
    onOpenAlerts: () -> Unit,
    onAcknowledgeAlert: (String) -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onConnectAnother: () -> Unit,
    onOpenPaywall: () -> Unit = {}
) {
    val context = LocalContext.current
    val careColors = LocalMemoCareColors.current
    val billingManager = remember { BillingManager.getInstance(context) }
    val entitlement by billingManager.entitlement.collectAsState()
    val circle = state.selectedCircle
    val live = state.liveSync
    val unreadAlerts = state.alerts.filter { !it.acknowledged }

    // Prefer live synced reminders if backfilled; fall back immediately to /sync/live snapshot
    val todayYmd = TimeFormatters.todayYmd()
    val useFullReminders = state.reminders.isNotEmpty()
    val activeReminders = state.reminders.filter { it.active }
    val doneCount = if (useFullReminders) {
        activeReminders.count { it.lastAction == "DONE" && it.lastActionDateYmd == todayYmd }
    } else live?.doneTodayCount ?: 0
    val skippedCount = if (useFullReminders) {
        activeReminders.count { it.lastAction == "SKIPPED" && it.lastActionDateYmd == todayYmd }
    } else live?.skippedTodayCount ?: 0
    val missedCount = if (useFullReminders) {
        activeReminders.count { it.lastAction == "MISSED" && it.lastActionDateYmd == todayYmd }
    } else live?.missedTodayCount ?: 0
    val totalActive = if (useFullReminders) activeReminders.size else live?.totalActiveCount ?: 0
    val hasSyncedData = live != null || useFullReminders
    val adherencePercent: Int? = if (!hasSyncedData || totalActive <= 0) null else ((doneCount * 100) / totalActive).coerceIn(0, 100)
    val isPaused = circle?.remindersPaused ?: live?.remindersPaused ?: false

    val lastSyncMillis = live?.updatedAt?.toDate()?.time ?: circle?.lastActiveAt?.toDate()?.time
    val isPatientOfflineOrStale = isSyncStale(lastSyncMillis)
    val lastSyncedLabel = remember(lastSyncMillis) { formatLastSyncedLabel(lastSyncMillis) }

    val summaryRows: List<LiveSummaryItem> = remember(state.reminders, live, todayYmd) {
        if (state.reminders.isNotEmpty()) {
            state.reminders.filter { it.active }.sortedBy { it.anchorTime }.map { rem ->
                val isToday = rem.lastActionDateYmd == todayYmd
                val status = if (isToday && rem.lastAction.isNotBlank()) rem.lastAction else "UPCOMING"
                val (anchorEvent, direction, _) = CareCircleConstants.decodeAnchorType(rem.anchorType)
                val timeLabel = when {
                    !rem.anchor -> "+${rem.delayMinutes}m after step"
                    anchorEvent != "None" -> {
                        if (rem.delayMinutes > 0) "${rem.delayMinutes}m ${direction.lowercase()} $anchorEvent"
                        else anchorEvent
                    }
                    else -> TimeFormatters.formatTime12Hour(rem.anchorTime)
                }
                LiveSummaryItem(
                    syncId = rem.syncId,
                    title = rem.title,
                    category = rem.category,
                    timeLabel = timeLabel,
                    status = status,
                    updatedByName = if (rem.updatedByRole == "caregiver") rem.updatedByName else ""
                )
            }
        } else {
            live?.parsedSummaryItems().orEmpty()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Circle Switcher
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Care Circle",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = circle?.patientName?.ifBlank { "Loved One" } ?: "Caregiver Dashboard",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onConnectAnother,
                        modifier = Modifier.testTag("caregiver_add_circle_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = "Connect another loved one")
                    }
                }

                // Multi-circle selector chips if caring for >1 loved one
                if (state.circles.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.circles.forEach { itemCircle ->
                            FilterChip(
                                selected = itemCircle.id == state.selectedCircleId,
                                onClick = { onSelectCircle(itemCircle.id) },
                                label = { Text(itemCircle.patientName.ifBlank { "Loved One" }) }
                            )
                        }
                    }
                }

                // Last Synced Heartbeat + Pause Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val syncHealthy = state.isOnline && hasSyncedData && !isPatientOfflineOrStale
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = if (syncHealthy) careColors.doneContainer else careColors.warningContainer,
                        modifier = Modifier.testTag("overview_last_synced_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (syncHealthy) Icons.Rounded.Sync else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (syncHealthy) careColors.onDoneContainer else careColors.onWarningContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = lastSyncedLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (syncHealthy) careColors.onDoneContainer else careColors.onWarningContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (isPaused) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = careColors.warningContainer
                        ) {
                            Text(
                                text = "Paused Today",
                                style = MaterialTheme.typography.labelMedium,
                                color = careColors.onWarningContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Honest Connectivity & Patient Offline Warning Banner
        if (!state.isOnline || !hasSyncedData || isPatientOfflineOrStale) {
            item(key = "sync_warning_banner") {
                CareCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caregiver_sync_warning_banner"),
                    containerColor = careColors.warningContainer,
                    borderColor = careColors.warning
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = "Sync warning",
                            tint = careColors.onWarningContainer
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = when {
                                    !state.isOnline -> "Your phone is offline"
                                    !hasSyncedData -> "Waiting for first sync"
                                    else -> "${circle?.patientName?.ifBlank { "Patient" } ?: "Patient"}'s phone may be offline"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = careColors.onWarningContainer
                            )
                            Text(
                                text = when {
                                    !state.isOnline -> "Showing cached data only. Alerts and completion status will update once your connection returns."
                                    !hasSyncedData -> "No daily status has synced from their phone yet. Missing data does not mean reminders were taken."
                                    else -> "$lastSyncedLabel. Their phone may have no internet or be turned off — check in directly if a dose is due."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = careColors.onWarningContainer
                            )
                        }
                    }
                }
            }
        }

        // Advance Notice for 30-Day Trial Ending / Free View-Only Mode (Patient Alarms & Doctor PDF Stay Free)
        if (entitlement.isTrialEndingSoon || entitlement.isTrialExpired) {
            item(key = "trial_cloud_notice") {
                CareCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caregiver_trial_notice_card"),
                    containerColor = if (entitlement.isTrialExpired) careColors.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                    borderColor = if (entitlement.isTrialExpired) careColors.warning else MaterialTheme.colorScheme.outlineVariant
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (entitlement.isTrialExpired) Icons.Rounded.NotificationsOff else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = if (entitlement.isTrialExpired) careColors.onWarningContainer else MaterialTheme.colorScheme.primary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (entitlement.isTrialEndingSoon) {
                                        "Caregiver trial ends in ${entitlement.daysRemainingInTrial} day${if (entitlement.daysRemainingInTrial == 1) "" else "s"}"
                                    } else {
                                        "Free View-Only Mode — Automatic Alerts Paused"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entitlement.isTrialExpired) careColors.onWarningContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (entitlement.isTrialEndingSoon) {
                                        "After day 30, automatic missed-dose & 6-hour offline alerts pause unless you upgrade (${entitlement.localizedRecurringPrice}). You keep free view-only status, calling & Doctor PDFs, and your loved one's alarms NEVER stop. Your loved one is also notified."
                                    } else {
                                        "Automatic missed-dose & 6-hour offline alerts are paused. You still keep free view-only status here, one-tap calling, and Doctor PDFs — and your loved one's alarms continue free forever."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (entitlement.isTrialExpired) careColors.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onOpenPaywall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("caregiver_trial_view_plans_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            AutoFitCtaText(
                                text = if (entitlement.isTrialExpired) "Resume Alerts with MemoCare Gold" else "View Pricing & Plans",
                                tier = CtaTextTier.COMPACT
                            )
                        }
                    }
                }
            }
        }

        // Urgent Unread Alert Banner (if any SKIPPED / MISSED alerts need attention)
        if (unreadAlerts.isNotEmpty()) {
            item {
                val latest = unreadAlerts.first()
                CareCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = careColors.skippedContainer,
                    borderColor = careColors.skipped
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = careColors.skipped
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (unreadAlerts.size == 1) {
                                        "1 Unread Care Alert"
                                    } else {
                                        "${unreadAlerts.size} Unread Care Alerts"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = careColors.skipped,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${latest.reminderTitle} was ${latest.alertType.lowercase()}" +
                                        if (latest.skipReason.isNotBlank()) " — \"${latest.skipReason}\"" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onCallPatient,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("overview_urgent_call"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CtaButtonDefaults.TightPadding
                            ) {
                                CtaButtonContent(
                                    text = "Call",
                                    leadingIcon = Icons.Rounded.Call,
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenSendNote,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("overview_urgent_note"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CtaButtonDefaults.TightPadding
                            ) {
                                CtaButtonContent(
                                    text = "Note",
                                    leadingIcon = Icons.Rounded.ChatBubbleOutline,
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                            TextButton(
                                onClick = {
                                    if (unreadAlerts.size == 1) onAcknowledgeAlert(latest.id)
                                    else onOpenAlerts()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("overview_urgent_review"),
                                contentPadding = CtaButtonDefaults.TightPadding
                            ) {
                                AutoFitCtaText(
                                    text = if (unreadAlerts.size == 1) "Reviewed" else "View All",
                                    tier = CtaTextTier.COMPACT
                                )
                            }
                        }
                    }
                }
            }
        }

        // Adherence Ring & Quick Care Actions Card
        item {
            CareCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(76.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { (adherencePercent ?: 0) / 100f },
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = 8.dp,
                                color = if (adherencePercent != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text(
                                text = adherencePercent?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Today's Care Progress",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    !hasSyncedData -> "No live status synced yet"
                                    totalActive == 0 -> "No active reminders scheduled today"
                                    else -> "$doneCount of $totalActive routines done" +
                                        if (skippedCount + missedCount > 0) " · ${skippedCount + missedCount} skipped/missed" else ""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = careColors.subtleText
                            )
                            if (!live?.nextReminderTitle.isNullOrBlank()) {
                                Text(
                                    text = "Next up: ${live?.nextReminderTitle} (${live?.nextReminderTimeLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onCallPatient,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("overview_call_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            CtaButtonContent(
                                text = "Call",
                                leadingIcon = Icons.Rounded.Call,
                                tier = CtaTextTier.COMPACT,
                                iconSize = 18.dp
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenSendNote,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("overview_send_note_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            CtaButtonContent(
                                text = "Send Note",
                                leadingIcon = Icons.Rounded.VolunteerActivism,
                                tier = CtaTextTier.COMPACT,
                                iconSize = 18.dp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pause Today's Reminders",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Silences alarms on their phone until tomorrow.",
                                style = MaterialTheme.typography.bodySmall,
                                color = careColors.subtleText
                            )
                        }
                        Switch(
                            checked = isPaused,
                            onCheckedChange = onTogglePause,
                            modifier = Modifier.testTag("caregiver_pause_switch")
                        )
                    }
                }
            }
        }

        // Today's Live Routine Timeline
        item {
            Text(
                text = "Today's Schedule",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (summaryRows.isEmpty()) {
            item {
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No active routines synced yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Open the Routines tab to add a reminder or fill a prescription-safe Routine Template remotely.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = careColors.subtleText
                        )
                    }
                }
            }
        } else {
            items(summaryRows, key = { it.syncId.ifBlank { it.title } }) { item ->
                val (chipBg, chipFg) = categoryTint(item.category)
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(chipBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIcon(item.category),
                                contentDescription = item.category,
                                tint = chipFg,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.timeLabel.ifBlank { item.category },
                                style = MaterialTheme.typography.bodySmall,
                                color = careColors.subtleText
                            )
                            if (item.updatedByName.isNotBlank()) {
                                Text(
                                    text = "Updated by ${item.updatedByName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (item.status != "UPCOMING" && item.status.isNotBlank()) {
                            StatusPill(action = item.status)
                        } else {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "Upcoming",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CaregiverAlertsTab(
    state: CaregiverUiState,
    onCallPatient: () -> Unit,
    onOpenSendNote: () -> Unit,
    onAcknowledgeAlert: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    onOpenPaywall: () -> Unit = {}
) {
    val context = LocalContext.current
    val careColors = LocalMemoCareColors.current
    val billingManager = remember { BillingManager.getInstance(context) }
    val entitlement by billingManager.entitlement.collectAsState()
    var showOnlyUnread by remember { mutableStateOf(true) }
    val filtered = remember(state.alerts, showOnlyUnread) {
        if (showOnlyUnread) state.alerts.filter { !it.acknowledged } else state.alerts
    }
    val unreadCount = state.alerts.count { !it.acknowledged }

    val lastSyncMillis = state.liveSync?.updatedAt?.toDate()?.time ?: state.selectedCircle?.lastActiveAt?.toDate()?.time
    val isSyncUnverified = !state.isOnline || state.liveSync == null || isSyncStale(lastSyncMillis)
    val lastSyncedLabel = remember(lastSyncMillis) { formatLastSyncedLabel(lastSyncMillis) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Care Alerts",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Skipped & missed doses • $lastSyncedLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = careColors.subtleText
                    )
                }
                if (unreadCount > 0) {
                    TextButton(
                        onClick = onAcknowledgeAll,
                        modifier = Modifier.testTag("alerts_mark_all_read"),
                        contentPadding = CtaButtonDefaults.TightPadding
                    ) {
                        AutoFitCtaText(text = "Mark all read", tier = CtaTextTier.COMPACT)
                    }
                }
            }
        }

        if (entitlement.isTrialEndingSoon || entitlement.isTrialExpired) {
            item(key = "alerts_trial_status_card") {
                CareCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = careColors.warningContainer,
                    borderColor = careColors.warning
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (entitlement.isTrialExpired) {
                                "Automatic Push & Offline Alerts Paused"
                            } else {
                                "Push & Offline Alerts Pause in ${entitlement.daysRemainingInTrial} Day${if (entitlement.daysRemainingInTrial == 1) "" else "s"}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = careColors.onWarningContainer
                        )
                        Text(
                            text = if (entitlement.isTrialExpired) {
                                "You are on Free View-Only mode. Open Overview anytime to check in manually, or upgrade to MemoCare Gold to resume missed-dose & 6-hour offline alerts."
                            } else {
                                "Only the Caregiver pays (${entitlement.localizedRecurringPrice}). Your loved one's on-device alarms and Doctor PDFs stay free forever."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = careColors.onWarningContainer
                        )
                        TextButton(
                            onClick = onOpenPaywall,
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            AutoFitCtaText(text = "View MemoCare Gold Plans", tier = CtaTextTier.COMPACT)
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showOnlyUnread,
                    onClick = { showOnlyUnread = true },
                    label = { Text("Unread ($unreadCount)") },
                    modifier = Modifier.testTag("alerts_filter_unread")
                )
                FilterChip(
                    selected = !showOnlyUnread,
                    onClick = { showOnlyUnread = false },
                    label = { Text("All (${state.alerts.size})") },
                    modifier = Modifier.testTag("alerts_filter_all")
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                if (isSyncUnverified) {
                    // Never show missing/stale/offline data as "All caught up!"
                    CareCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alerts_unverified_sync_card"),
                        containerColor = careColors.warningContainer,
                        borderColor = careColors.warning
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = "Sync unverified",
                                tint = careColors.onWarningContainer,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = when {
                                    !state.isOnline -> "You Are Offline"
                                    state.liveSync == null -> "No Sync Received Yet"
                                    else -> "Patient Phone Not Synced Recently"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = careColors.onWarningContainer
                            )
                            Text(
                                text = "$lastSyncedLabel. No alerts are shown, but missing sync data does not guarantee everything is fine.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = careColors.onWarningContainer
                            )
                        }
                    }
                } else {
                    CareCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(careColors.doneContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = careColors.onDoneContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = if (showOnlyUnread) "No unread alerts" else "No alerts yet",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$lastSyncedLabel. You'll receive a push alert if a reminder is skipped or missed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = careColors.subtleText
                            )
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { alert ->
                AlertDetailCard(
                    alert = alert,
                    onCall = onCallPatient,
                    onSendNote = onOpenSendNote,
                    onMarkReviewed = { onAcknowledgeAlert(alert.id) }
                )
            }
        }
    }
}

@Composable
private fun AlertDetailCard(
    alert: CaregiverAlert,
    onCall: () -> Unit,
    onSendNote: () -> Unit,
    onMarkReviewed: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val timeText = remember(alert.occurredAtMillis) {
        SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(alert.occurredAtMillis))
    }

    CareCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (!alert.acknowledged) careColors.skipped else careColors.cardBorder
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatusPill(action = alert.alertType)
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = careColors.subtleText
                )
            }

            Text(
                text = alert.reminderTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (alert.skipReason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = careColors.warningContainer,
                    border = BorderStroke(1.dp, careColors.warning.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = careColors.onWarningContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Reason: ${alert.skipReason}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = careColors.onWarningContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (alert.acknowledged) {
                Text(
                    text = "Reviewed by ${alert.acknowledgedByName.ifBlank { "Caregiver" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = careColors.done,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onCall,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = CtaButtonDefaults.TightPadding
                    ) {
                        CtaButtonContent(
                            text = "Call",
                            leadingIcon = Icons.Rounded.Call,
                            tier = CtaTextTier.COMPACT
                        )
                    }
                    OutlinedButton(
                        onClick = onSendNote,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = CtaButtonDefaults.TightPadding
                    ) {
                        CtaButtonContent(
                            text = "Note",
                            leadingIcon = Icons.Rounded.ChatBubbleOutline,
                            tier = CtaTextTier.COMPACT
                        )
                    }
                    Button(
                        onClick = onMarkReviewed,
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("alert_mark_reviewed_${alert.id}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = CtaButtonDefaults.TightPadding
                    ) {
                        AutoFitCtaText(text = "Reviewed", tier = CtaTextTier.COMPACT)
                    }
                }
            }
        }
    }
}

private const val STALE_SYNC_THRESHOLD_MS = CareCircleConstants.OFFLINE_ALERT_THRESHOLD_MILLIS // 6 hours

private fun isSyncStale(millis: Long?): Boolean {
    if (millis == null || millis <= 0L) return true
    return (System.currentTimeMillis() - millis) >= STALE_SYNC_THRESHOLD_MS
}

private fun formatLastSyncedLabel(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Never synced yet"
    val diffMin = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 2 -> "Last synced just now"
        diffMin < 60 -> "Last synced ${diffMin}m ago"
        diffMin < 1440 -> "Last synced ${diffMin / 60}h ago"
        else -> "Last synced ${diffMin / 1440}d ago"
    }
}
