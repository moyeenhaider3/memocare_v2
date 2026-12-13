package com.example.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ConfirmationLog
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.PdfGenerator
import com.example.util.TimeFormatters
import java.util.Calendar
import java.util.Locale

private enum class LogDateRange(val label: String, val days: Int?) {
    SEVEN_DAYS("7 Days", 7),
    THIRTY_DAYS("30 Days", 30),
    ALL_TIME("All Time", null)
}

private enum class LogStatusFilter(val label: String, val actionCode: String?) {
    ALL("All", null),
    DONE("Done", "DONE"),
    SNOOZED("Snoozed", "SNOOZED"),
    SKIPPED("Skipped", "SKIPPED"),
    MISSED("Missed", "MISSED")
}

@Composable
fun HistoryScreen(
    viewModel: CareViewModel
) {
    val context = LocalContext.current
    val allLogs by viewModel.allLogs.collectAsStateWithLifecycle()
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()
    val care = LocalMemoCareColors.current

    var selectedRange by remember { mutableStateOf(LogDateRange.SEVEN_DAYS) }
    var selectedStatus by remember { mutableStateOf(LogStatusFilter.ALL) }
    var breakdownExpanded by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val rangeLogs = remember(allLogs, selectedRange) {
        val days = selectedRange.days ?: return@remember allLogs
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        allLogs.filter { it.actionedAt >= cutoff }
    }

    val filteredLogs = remember(rangeLogs, selectedStatus) {
        val code = selectedStatus.actionCode ?: return@remember rangeLogs
        rangeLogs.filter { it.action.equals(code, ignoreCase = true) }
    }

    val doneCount = rangeLogs.count { it.action.equals("DONE", true) }
    val skippedCount = rangeLogs.count { it.action.equals("SKIPPED", true) }
    val missedCount = rangeLogs.count { it.action.equals("MISSED", true) }
    val snoozedCount = rangeLogs.count { it.action.equals("SNOOZED", true) }
    val actionable = doneCount + skippedCount + missedCount
    val adherencePercent = if (actionable > 0) (doneCount * 100 / actionable) else 0
    val streakDays = remember(allLogs) { computeDoneStreakDays(allLogs) }

    val perMedStats = remember(rangeLogs) {
        rangeLogs.groupBy { it.reminderName }.map { (name, items) ->
            val d = items.count { it.action.equals("DONE", true) }
            val sm = items.count { it.action.equals("SKIPPED", true) || it.action.equals("MISSED", true) }
            val total = d + sm
            val pct = if (total > 0) (d * 100 / total) else 100
            Triple(name, "$d/$total", pct)
        }.sortedBy { it.third }
    }

    val groupedByDate = remember(filteredLogs) {
        filteredLogs.groupBy { TimeFormatters.formatDateHeader(it.actionedAt) }
    }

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
            // Header
            item(key = "log_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Care Log",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (allLogs.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("log_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear log history",
                                tint = care.subtleText
                            )
                        }
                    }
                }
            }

            // Date Range Selector
            item(key = "log_range") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LogDateRange.entries.forEachIndexed { idx, range ->
                        SegmentedButton(
                            selected = selectedRange == range,
                            onClick = { selectedRange = range },
                            shape = SegmentedButtonDefaults.itemShape(idx, LogDateRange.entries.size),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("log_range_${range.name.lowercase()}")
                        ) {
                            AutoFitCtaText(text = range.label, tier = CtaTextTier.COMPACT)
                        }
                    }
                }
            }

            // Adherence Overview Card with Vector Ring + Streak
            item(key = "log_overview") {
                CareCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            AdherenceRing(
                                percent = if (actionable > 0) adherencePercent else 100,
                                hasData = actionable > 0
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (actionable > 0) "$adherencePercent% Adherence" else "Ready to Track",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$doneCount done • $skippedCount skipped • $missedCount missed • $snoozedCount snoozed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.subtleText
                                )
                                if (streakDays > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = care.doneContainer
                                    ) {
                                        Text(
                                            text = "$streakDays-day check-in streak",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = care.onDoneContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Export & Voluntary Caregiver Check-In Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    PdfGenerator.generateAndSharePdf(
                                        context = context,
                                        logs = rangeLogs,
                                        patientName = prefs.userName,
                                        caregiverName = prefs.caregiverName,
                                        dateRangeLabel = selectedRange.label
                                    )
                                },
                                enabled = rangeLogs.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("share_doctor_pdf_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                CtaButtonContent(
                                    text = "Doctor PDF",
                                    leadingIcon = Icons.Rounded.PictureAsPdf,
                                    tier = CtaTextTier.COMPACT,
                                    iconSize = 18.dp
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val summary = buildShareSummaryText(
                                        patientName = prefs.userName,
                                        rangeLabel = selectedRange.label,
                                        adherence = adherencePercent,
                                        done = doneCount,
                                        skipped = skippedCount,
                                        missed = missedCount
                                    )
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "MemoCare Daily Summary")
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Summary with Family"))
                                },
                                enabled = rangeLogs.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("share_family_summary_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                CtaButtonContent(
                                    text = "Share Summary",
                                    leadingIcon = Icons.Rounded.Share,
                                    tier = CtaTextTier.COMPACT,
                                    iconSize = 18.dp
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Per-Medication Breakdown
            if (perMedStats.isNotEmpty()) {
                item(key = "per_med_breakdown") {
                    CareCard(onClick = { breakdownExpanded = !breakdownExpanded }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Breakdown by Reminder (${perMedStats.size})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Icon(
                                    imageVector = if (breakdownExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Toggle reminder breakdown",
                                    tint = care.subtleText
                                )
                            }

                            AnimatedVisibility(visible = breakdownExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    perMedStats.forEach { (medName, ratio, pct) ->
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = medName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "$ratio ($pct%)",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = care.subtleText
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { pct / 100f },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp),
                                                color = if (pct >= 80) care.done else care.warning,
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Status Filter Chips
            item(key = "log_status_filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LogStatusFilter.entries) { filter ->
                        FilterChip(
                            selected = selectedStatus == filter,
                            onClick = { selectedStatus = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("log_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredLogs.isEmpty()) {
                item(key = "log_empty") {
                    CareCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = care.subtleText,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No entries for this view",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Completed, snoozed, skipped, and missed reminders will appear here automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = care.subtleText
                            )
                        }
                    }
                }
            } else {
                groupedByDate.forEach { (dateHeader, dayLogs) ->
                    item(key = "log_date_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.titleSmall,
                            color = care.subtleText,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    items(dayLogs, key = { "log_row_${it.id}" }) { log ->
                        LogEntryCard(log = log)
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Clear all care log entries?") },
            text = { Text("This removes your saved history and PDF export data. Your scheduled routines will not be affected.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllLogs()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_clear_logs"),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(text = "Clear Log", tier = CtaTextTier.COMPACT)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    contentPadding = CtaButtonDefaults.TightPadding
                ) {
                    AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
                }
            }
        )
    }
}

@Composable
private fun AdherenceRing(percent: Int, hasData: Boolean) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressColor = LocalMemoCareColors.current.done

    Box(
        modifier = Modifier.size(72.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            if (hasData) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * (percent / 100f),
                    useCenter = false,
                    style = stroke
                )
            }
        }
        Text(
            text = if (hasData) "$percent%" else "—",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LogEntryCard(log: ConfirmationLog) {
    val care = LocalMemoCareColors.current
    CareCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = log.reminderName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = TimeFormatters.formatTimestamp12Hour(log.actionedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = care.subtleText
                )
                if (log.notes.isNotBlank()) {
                    Text(
                        text = log.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(action = log.action.uppercase(Locale.US))
        }
    }
}

private fun computeDoneStreakDays(logs: List<ConfirmationLog>): Int {
    val doneDays = logs.filter { it.action.equals("DONE", true) }.map { log ->
        val cal = Calendar.getInstance().apply { timeInMillis = log.actionedAt }
        cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }.toSet()

    if (doneDays.isEmpty()) return 0
    var streak = 0
    val cursor = Calendar.getInstance()
    while (true) {
        val key = cursor.get(Calendar.YEAR) * 1000 + cursor.get(Calendar.DAY_OF_YEAR)
        if (doneDays.contains(key)) {
            streak++
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        } else {
            break
        }
    }
    return streak
}

private fun buildShareSummaryText(
    patientName: String,
    rangeLabel: String,
    adherence: Int,
    done: Int,
    skipped: Int,
    missed: Int
): String {
    val who = patientName.ifBlank { "MemoCare" }
    return "$who Care Update ($rangeLabel): $adherence% adherence — $done completed, $skipped skipped, $missed missed."
}
