package com.example.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ConfirmationLog
import com.example.firebase.CareCircleConstants
import com.example.firebase.SyncedReminder
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.ConfirmedTemplateStep
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.PrescriptionTemplateDialog
import com.example.ui.components.RoutineTemplateDefinition
import com.example.ui.components.SafeRoutineTemplates
import com.example.ui.components.StatusPill
import com.example.ui.components.categoryIcon
import com.example.ui.components.categoryTint
import com.example.ui.theme.LocalMemoCareColors
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.PdfGenerator
import com.example.util.TimeFormatters
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CaregiverRoutinesTab(
    state: CaregiverUiState,
    onSaveReminder: (
        existingSyncId: String?,
        title: String,
        category: String,
        anchor: Boolean,
        anchorEvent: String,
        direction: String,
        anchorTime: String,
        parentSyncId: String,
        delayMinutes: Int,
        repeatDays: String,
        notes: String
    ) -> Unit,
    onToggleActive: (SyncedReminder, Boolean) -> Unit,
    onDeleteReminder: (SyncedReminder) -> Unit,
    onInstallConfirmedTemplate: (List<ConfirmedTemplateStep>, String) -> Unit,
    onUpdateMealTimes: (Int, Int, Int, Int, Int, Int) -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val context = LocalContext.current
    val circle = state.selectedCircle

    var editingReminder by remember { mutableStateOf<SyncedReminder?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingReminder by remember { mutableStateOf<SyncedReminder?>(null) }
    var activeTemplate by remember { mutableStateOf<RoutineTemplateDefinition?>(null) }

    val anchors = remember(state.reminders) { state.reminders.filter { it.anchor } }
    val childrenByParent = remember(state.reminders) {
        state.reminders.filter { !it.anchor && it.parentSyncId.isNotBlank() }.groupBy { it.parentSyncId }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Remote Routines",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Changes sync directly to ${circle?.patientName?.ifBlank { "your loved one" }}'s alarms.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = careColors.subtleText
                    )
                }
                Button(
                    onClick = {
                        editingReminder = null
                        showCreateDialog = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("caregiver_add_routine_button"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    CtaButtonContent(
                        text = "Add",
                        leadingIcon = Icons.Rounded.Add,
                        tier = CtaTextTier.COMPACT,
                        iconSize = 18.dp
                    )
                }
            }
        }

        // Shared Meal Times Card
        if (circle != null) {
            item {
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Shared Meal Anchor Times",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MealTimeChip(
                                label = "Breakfast",
                                hour = circle.breakfastHour,
                                minute = circle.breakfastMinute,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    TimePickerDialog(context, { _, h, m ->
                                        onUpdateMealTimes(h, m, circle.lunchHour, circle.lunchMinute, circle.dinnerHour, circle.dinnerMinute)
                                    }, circle.breakfastHour, circle.breakfastMinute, false).show()
                                }
                            )
                            MealTimeChip(
                                label = "Lunch",
                                hour = circle.lunchHour,
                                minute = circle.lunchMinute,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    TimePickerDialog(context, { _, h, m ->
                                        onUpdateMealTimes(circle.breakfastHour, circle.breakfastMinute, h, m, circle.dinnerHour, circle.dinnerMinute)
                                    }, circle.lunchHour, circle.lunchMinute, false).show()
                                }
                            )
                            MealTimeChip(
                                label = "Dinner",
                                hour = circle.dinnerHour,
                                minute = circle.dinnerMinute,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    TimePickerDialog(context, { _, h, m ->
                                        onUpdateMealTimes(circle.breakfastHour, circle.breakfastMinute, circle.lunchHour, circle.lunchMinute, h, m)
                                    }, circle.dinnerHour, circle.dinnerMinute, false).show()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Prescription-Free Routine Templates
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Routine Templates (Enter From Prescription)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SafeRoutineTemplates.all.forEach { template ->
                        AssistChip(
                            onClick = { activeTemplate = template },
                            label = { Text("+ ${template.title}") },
                            modifier = Modifier.testTag("caregiver_template_${template.id}")
                        )
                    }
                }
            }
        }

        if (state.reminders.isEmpty()) {
            item {
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PostAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No remote routines yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap Add or choose a Routine Template to enter prescription details and sync directly to your loved one's phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = careColors.subtleText
                        )
                    }
                }
            }
        } else {
            items(anchors, key = { it.syncId }) { anchor ->
                val children = childrenByParent[anchor.syncId].orEmpty()
                RemoteRoutineChainCard(
                    anchor = anchor,
                    children = children,
                    onEdit = {
                        editingReminder = it
                        showCreateDialog = true
                    },
                    onToggleActive = onToggleActive,
                    onRequestDelete = { deletingReminder = it }
                )
            }
        }
    }

    if (showCreateDialog) {
        RemoteReminderEditorDialog(
            initial = editingReminder,
            availableParents = anchors.filter { it.syncId != editingReminder?.syncId },
            onSave = { title, category, isAnchor, anchorEvent, direction, anchorTime, parentSyncId, delayMin, notes ->
                onSaveReminder(
                    editingReminder?.syncId,
                    title,
                    category,
                    isAnchor,
                    anchorEvent,
                    direction,
                    anchorTime,
                    parentSyncId,
                    delayMin,
                    "1,2,3,4,5,6,7",
                    notes
                )
                showCreateDialog = false
                editingReminder = null
            },
            onDismiss = {
                showCreateDialog = false
                editingReminder = null
            }
        )
    }

    activeTemplate?.let { template ->
        PrescriptionTemplateDialog(
            template = template,
            onDismiss = { activeTemplate = null },
            onConfirmSave = { steps ->
                onInstallConfirmedTemplate(steps, template.title)
                activeTemplate = null
            }
        )
    }

    deletingReminder?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingReminder = null },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Remove \"${target.title}\"?") },
            text = { Text("This will remove the reminder and cancel its alarm on your loved one's phone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteReminder(target)
                        deletingReminder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = careColors.skipped),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(text = "Remove", tier = CtaTextTier.COMPACT)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingReminder = null },
                    contentPadding = CtaButtonDefaults.TightPadding
                ) {
                    AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
                }
            }
        )
    }
}

@Composable
private fun MealTimeChip(
    label: String,
    hour: Int,
    minute: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val time24 = String.format(Locale.US, "%02d:%02d", hour, minute)
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AutoFitCtaText(
                text = label,
                tier = CtaTextTier.COMPACT,
                color = LocalMemoCareColors.current.subtleText
            )
            AutoFitCtaText(
                text = TimeFormatters.formatTime12Hour(time24),
                tier = CtaTextTier.COMPACT
            )
        }
    }
}

@Composable
private fun RemoteRoutineChainCard(
    anchor: SyncedReminder,
    children: List<SyncedReminder>,
    onEdit: (SyncedReminder) -> Unit,
    onToggleActive: (SyncedReminder, Boolean) -> Unit,
    onRequestDelete: (SyncedReminder) -> Unit
) {
    CareCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RemoteReminderRow(
                reminder = anchor,
                isChild = false,
                onEdit = { onEdit(anchor) },
                onToggleActive = { onToggleActive(anchor, it) },
                onDelete = { onRequestDelete(anchor) }
            )
            children.forEach { child ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                RemoteReminderRow(
                    reminder = child,
                    isChild = true,
                    onEdit = { onEdit(child) },
                    onToggleActive = { onToggleActive(child, it) },
                    onDelete = { onRequestDelete(child) }
                )
            }
        }
    }
}

@Composable
private fun RemoteReminderRow(
    reminder: SyncedReminder,
    isChild: Boolean,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val (bg, fg) = categoryTint(reminder.category)
    val (anchorEvent, direction, _) = CareCircleConstants.decodeAnchorType(reminder.anchorType)
    val scheduleText = when {
        isChild -> "+${reminder.delayMinutes} min after previous step"
        anchorEvent != "None" -> {
            if (reminder.delayMinutes > 0) "${reminder.delayMinutes}m ${direction.lowercase()} $anchorEvent"
            else "At $anchorEvent"
        }
        else -> TimeFormatters.formatTime12Hour(reminder.anchorTime)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isChild) 18.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isChild) Icons.Rounded.SubdirectoryArrowRight else categoryIcon(reminder.category),
                contentDescription = reminder.category,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = reminder.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = scheduleText,
                style = MaterialTheme.typography.bodySmall,
                color = careColors.subtleText
            )
            if (reminder.dosageOrNote.isNotBlank()) {
                Text(
                    text = reminder.dosageOrNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = careColors.subtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.Edit, contentDescription = "Edit routine")
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove routine", tint = careColors.skipped)
        }
        Switch(
            checked = reminder.active,
            onCheckedChange = onToggleActive
        )
    }
}

@Composable
internal fun RemoteReminderEditorDialog(
    initial: SyncedReminder?,
    availableParents: List<SyncedReminder>,
    onSave: (
        title: String,
        category: String,
        isAnchor: Boolean,
        anchorEvent: String,
        direction: String,
        anchorTime: String,
        parentSyncId: String,
        delayMinutes: Int,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val decoded = initial?.let { CareCircleConstants.decodeAnchorType(it.anchorType) }

    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "Medical") }
    var isAnchor by remember { mutableStateOf(initial?.anchor ?: true) }
    var anchorEvent by remember { mutableStateOf(decoded?.first ?: "Breakfast") }
    var direction by remember { mutableStateOf(decoded?.second ?: "After") }
    var anchorTime by remember { mutableStateOf(initial?.anchorTime ?: "08:00") }
    var parentSyncId by remember {
        mutableStateOf(initial?.parentSyncId?.takeIf { it.isNotBlank() } ?: availableParents.firstOrNull()?.syncId.orEmpty())
    }
    var delayMinutes by remember { mutableStateOf(initial?.delayMinutes ?: 15) }
    var notes by remember { mutableStateOf(initial?.dosageOrNote.orEmpty()) }

    val categories = listOf("Medical", "Meal", "Hydration", "Lifestyle")
    val mealAnchors = listOf("None", "WakeUp", "Breakfast", "Lunch", "Dinner", "Sleep")

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 520.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (initial == null) "Add Remote Routine" else "Edit Routine",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Routine Name (from prescription)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remote_reminder_title_input")
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                if (availableParents.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isAnchor,
                            onClick = { isAnchor = true },
                            label = { Text("Standalone / Meal") }
                        )
                        FilterChip(
                            selected = !isAnchor,
                            onClick = { isAnchor = false },
                            label = { Text("After another step") }
                        )
                    }
                }

                if (isAnchor) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        mealAnchors.forEach { ev ->
                            FilterChip(
                                selected = anchorEvent == ev,
                                onClick = { anchorEvent = ev },
                                label = { Text(if (ev == "None") "Fixed Time" else ev) }
                            )
                        }
                    }

                    if (anchorEvent == "None") {
                        OutlinedButton(
                            onClick = {
                                val parts = anchorTime.split(":")
                                val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
                                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                                TimePickerDialog(context, { _, pickedH, pickedM ->
                                    anchorTime = String.format(Locale.US, "%02d:%02d", pickedH, pickedM)
                                }, h, m, false).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            CtaButtonContent(
                                text = "Time: ${TimeFormatters.formatTime12Hour(anchorTime)}",
                                leadingIcon = Icons.Rounded.Schedule,
                                tier = CtaTextTier.COMPACT,
                                iconSize = 18.dp
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Before", "Fixed", "After").forEach { dir ->
                                FilterChip(
                                    selected = direction == dir,
                                    onClick = { direction = dir },
                                    label = { Text(if (dir == "Fixed") "At meal" else dir) }
                                )
                            }
                        }
                        if (direction != "Fixed") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Offset: $delayMinutes min", modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { delayMinutes = (delayMinutes - 5).coerceAtLeast(5) },
                                    contentPadding = CtaButtonDefaults.TightPadding
                                ) {
                                    AutoFitCtaText(text = "-5", tier = CtaTextTier.COMPACT)
                                }
                                OutlinedButton(
                                    onClick = { delayMinutes = (delayMinutes + 5).coerceAtMost(180) },
                                    contentPadding = CtaButtonDefaults.TightPadding
                                ) {
                                    AutoFitCtaText(text = "+5", tier = CtaTextTier.COMPACT)
                                }
                            }
                        }
                    }
                } else {
                    Text("Trigger after:", style = MaterialTheme.typography.labelLarge)
                    availableParents.forEach { parent ->
                        FilterChip(
                            selected = parentSyncId == parent.syncId,
                            onClick = { parentSyncId = parent.syncId },
                            label = { Text(parent.title) }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Wait: $delayMinutes min", modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { delayMinutes = (delayMinutes - 5).coerceAtLeast(5) },
                            contentPadding = CtaButtonDefaults.TightPadding
                        ) {
                            AutoFitCtaText(text = "-5", tier = CtaTextTier.COMPACT)
                        }
                        OutlinedButton(
                            onClick = { delayMinutes = (delayMinutes + 5).coerceAtMost(240) },
                            contentPadding = CtaButtonDefaults.TightPadding
                        ) {
                            AutoFitCtaText(text = "+5", tier = CtaTextTier.COMPACT)
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(240) },
                    label = { Text("Dosage / Helpful note (optional)") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectiveDelay = if (isAnchor && (anchorEvent == "None" || direction == "Fixed")) 0 else delayMinutes
                    onSave(title, category, isAnchor, anchorEvent, direction, anchorTime, parentSyncId, effectiveDelay, notes)
                },
                enabled = title.trim().isNotBlank(),
                modifier = Modifier.testTag("remote_reminder_save_button"),
                contentPadding = CtaButtonDefaults.CompactPadding
            ) {
                AutoFitCtaText(text = "Save & Sync", tier = CtaTextTier.COMPACT)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = CtaButtonDefaults.TightPadding
            ) {
                AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
            }
        }
    )
}

@Composable
fun CaregiverLogAndSettingsTab(
    state: CaregiverUiState,
    themeMode: MemoCareThemeMode,
    textSizePref: String,
    backgroundAlertsEnabled: Boolean,
    onThemeModeChange: (MemoCareThemeMode) -> Unit,
    onTextSizeChange: (String) -> Unit,
    onToggleBackgroundAlerts: (Boolean) -> Unit,
    onConnectAnother: () -> Unit,
    onLeaveCircle: () -> Unit,
    onSwitchToPatientMode: () -> Unit,
    onSignOut: () -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val context = LocalContext.current
    val circle = state.selectedCircle
    var rangeDays by remember { mutableStateOf(7) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val filteredLogs = remember(state.logs, rangeDays) {
        if (rangeDays == 0) state.logs
        else {
            val cutoff = System.currentTimeMillis() - rangeDays * 24L * 60L * 60L * 1000L
            state.logs.filter { it.actionedAtMillis >= cutoff }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Adherence Log & Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Doctor PDF Export Card
        item {
            CareCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Doctor & Family Adherence Report",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7 to "7 Days", 30 to "30 Days", 0 to "All").forEach { (days, label) ->
                            FilterChip(
                                selected = rangeDays == days,
                                onClick = { rangeDays = days },
                                label = { Text(label) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val mapped = filteredLogs.mapIndexed { idx, log ->
                                ConfirmationLog(
                                    id = idx + 1,
                                    reminderId = idx + 1,
                                    reminderName = log.reminderTitle,
                                    reminderType = log.category,
                                    scheduledAt = log.scheduledAtMillis,
                                    action = log.action,
                                    actionedAt = log.actionedAtMillis,
                                    notes = log.skipReason
                                )
                            }
                            val rangeLabel = when (rangeDays) {
                                7 -> "Last 7 Days"
                                30 -> "Last 30 Days"
                                else -> "All Recorded Dates"
                            }
                            PdfGenerator.generateAndSharePdf(
                                context = context,
                                logs = mapped,
                                patientName = circle?.patientName.orEmpty(),
                                caregiverName = "Care Circle Report",
                                dateRangeLabel = rangeLabel
                            )
                        },
                        enabled = filteredLogs.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("caregiver_share_pdf_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Share Doctor PDF (${filteredLogs.size} logs)",
                            leadingIcon = Icons.Rounded.PictureAsPdf,
                            tier = CtaTextTier.PRIMARY
                        )
                    }
                }
            }
        }

        // Recent Log Entries
        if (filteredLogs.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Activity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(filteredLogs.take(15), key = { it.id }) { log ->
                val dateLabel = remember(log.actionedAtMillis) {
                    SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(log.actionedAtMillis))
                }
                CareCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.reminderTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(dateLabel, style = MaterialTheme.typography.bodySmall, color = careColors.subtleText)
                            if (log.skipReason.isNotBlank()) {
                                Text(log.skipReason, style = MaterialTheme.typography.bodySmall, color = careColors.warning)
                            }
                        }
                        StatusPill(action = log.action)
                    }
                }
            }
        }

        // Caregiver Settings Card
        item {
            CareCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Caregiver Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background Alert Checks (15 min)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text("Check for skipped or missed doses even when app is closed.", style = MaterialTheme.typography.bodySmall, color = careColors.subtleText)
                        }
                        Switch(
                            checked = backgroundAlertsEnabled,
                            onCheckedChange = onToggleBackgroundAlerts,
                            modifier = Modifier.testTag("caregiver_bg_alerts_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Text("Appearance", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        MemoCareThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, MemoCareThemeMode.entries.size),
                                modifier = Modifier.heightIn(min = 48.dp)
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

                    Text("Text Size", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    val textSizes = listOf("Medium" to "Medium", "Large" to "Large", "Extra Large" to "XL")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        textSizes.forEachIndexed { idx, (prefVal, shortLabel) ->
                            SegmentedButton(
                                selected = textSizePref == prefVal,
                                onClick = { onTextSizeChange(prefVal) },
                                shape = SegmentedButtonDefaults.itemShape(idx, textSizes.size),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                AutoFitCtaText(text = shortLabel, tier = CtaTextTier.COMPACT)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    OutlinedButton(
                        onClick = onConnectAnother,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Connect Another Loved One",
                            leadingIcon = Icons.Rounded.PersonAdd,
                            tier = CtaTextTier.PRIMARY
                        )
                    }

                    FilledTonalButton(
                        onClick = onSwitchToPatientMode,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("caregiver_switch_to_patient_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        CtaButtonContent(
                            text = "Switch to Patient Mode",
                            leadingIcon = Icons.Rounded.SwapHoriz,
                            tier = CtaTextTier.PRIMARY
                        )
                    }

                    if (circle != null) {
                        TextButton(
                            onClick = { showLeaveConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            AutoFitCtaText(
                                text = "Leave ${circle.patientName}'s Care Circle",
                                tier = CtaTextTier.COMPACT,
                                color = careColors.skipped
                            )
                        }
                    }

                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("caregiver_sign_out_button"),
                        contentPadding = CtaButtonDefaults.CompactPadding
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

    if (showLeaveConfirm && circle != null) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Leave Care Circle?") },
            text = { Text("You will stop receiving alerts for ${circle.patientName}. You can always rejoin with their 6-character code.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveCircle()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = careColors.skipped),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(text = "Leave", tier = CtaTextTier.COMPACT)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLeaveConfirm = false },
                    contentPadding = CtaButtonDefaults.TightPadding
                ) {
                    AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
                }
            }
        )
    }
}
