package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Reminder
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.ReminderCreateSource
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.TimeFormatters
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private enum class TriggerMode(val title: String, val subtitle: String) {
    FIXED("At a Specific Time", "Rings at the same clock time each day"),
    ROUTINE("Around a Daily Routine", "Automatically adjusts with meals & sleep"),
    CHAINED("After Another Task", "Waits until the previous reminder is marked Done")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSetupScreen(
    viewModel: CareViewModel,
    editingId: Int? = null,
    preselectedParentId: Int? = null,
    onSaved: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val care = LocalMemoCareColors.current
    val allReminders by viewModel.allReminders.collectAsStateWithLifecycle()
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()

    var currentStep by remember { mutableIntStateOf(0) } // 0 = What, 1 = When, 2 = Repeat & Review
    var loadedEditing by remember { mutableStateOf(false) }
    var existingReminder by remember { mutableStateOf<Reminder?>(null) }

    // Step 1 state
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Medical") }
    var notes by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    // Step 2 state
    var triggerMode by remember {
        mutableStateOf(if (preselectedParentId != null) TriggerMode.CHAINED else TriggerMode.ROUTINE)
    }
    var fixedTime by remember { mutableStateOf("08:00") }
    var anchorEvent by remember { mutableStateOf("Breakfast") }
    var direction by remember { mutableStateOf("Before") }
    var offsetMinutes by remember { mutableIntStateOf(15) }
    var parentId by remember { mutableStateOf(preselectedParentId) }

    // Step 3 state: Calendar.DAY_OF_WEEK (1=Sun..7=Sat)
    var selectedDays by remember {
        mutableStateOf(
            setOf(
                Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
                Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
            )
        )
    }

    LaunchedEffect(editingId) {
        if (editingId != null && !loadedEditing) {
            val found = viewModel.repository.getReminderById(editingId)
            if (found != null) {
                existingReminder = found
                name = found.name
                type = found.type
                notes = found.notes
                fixedTime = found.anchorTime
                anchorEvent = if (found.anchorEvent == "None") "Breakfast" else found.anchorEvent
                direction = found.direction
                offsetMinutes = found.offsetMinutes
                parentId = found.parentId
                triggerMode = when {
                    !found.isChainStart && found.parentId != null -> TriggerMode.CHAINED
                    found.anchorEvent != "None" -> TriggerMode.ROUTINE
                    else -> TriggerMode.FIXED
                }
                val parsed = found.repeatDays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
                if (parsed.isNotEmpty()) selectedDays = parsed
            }
            loadedEditing = true
        }
    }

    // Prevent circular parent selection by excluding self and descendants
    val availableParents = remember(allReminders, editingId) {
        if (editingId == null) {
            allReminders
        } else {
            val blocked = mutableSetOf(editingId)
            var changed = true
            while (changed) {
                changed = false
                allReminders.forEach { r ->
                    if (r.parentId in blocked && blocked.add(r.id)) changed = true
                }
            }
            allReminders.filter { it.id !in blocked }
        }
    }

    val handleBack: () -> Unit = {
        if (currentStep > 0) currentStep-- else onBack()
    }
    BackHandler(onBack = handleBack)

    val stepTitles = listOf("What", "When", "Review")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingId != null) "Edit Reminder" else "New Reminder",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.testTag("builder_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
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
                    .widthIn(max = 640.dp)
            ) {
                // Step Progress Indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    stepTitles.forEachIndexed { idx, label ->
                        val active = idx == currentStep
                        val completed = idx < currentStep
                        Surface(
                            onClick = {
                                if (idx == 0 || name.isNotBlank()) currentStep = idx
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                active -> MaterialTheme.colorScheme.primary
                                completed -> care.doneContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            AutoFitCtaText(
                                text = "${idx + 1}. $label",
                                tier = CtaTextTier.COMPACT,
                                color = when {
                                    active -> MaterialTheme.colorScheme.onPrimary
                                    completed -> care.onDoneContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Scrollable Step Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (currentStep) {
                        0 -> StepOneWhat(
                            name = name,
                            onNameChange = {
                                name = it
                                nameError = false
                            },
                            nameError = nameError,
                            type = type,
                            onTypeChange = { type = it },
                            notes = notes,
                            onNotesChange = { notes = it }
                        )

                        1 -> StepTwoWhen(
                            triggerMode = triggerMode,
                            onTriggerModeChange = {
                                triggerMode = it
                                if (it == TriggerMode.CHAINED && parentId == null) {
                                    parentId = availableParents.firstOrNull()?.id
                                }
                            },
                            fixedTime = fixedTime,
                            onPickFixedTime = {
                                TimeFormatters.showTimePicker(context, fixedTime) { fixedTime = it }
                            },
                            anchorEvent = anchorEvent,
                            onAnchorEventChange = { anchorEvent = it },
                            direction = direction,
                            onDirectionChange = { direction = it },
                            offsetMinutes = offsetMinutes,
                            onOffsetChange = { offsetMinutes = it },
                            availableParents = availableParents,
                            selectedParentId = parentId,
                            onSelectParent = { parentId = it },
                            prefs = prefs
                        )

                        2 -> StepThreeReview(
                            name = name,
                            type = type,
                            notes = notes,
                            triggerMode = triggerMode,
                            fixedTime = fixedTime,
                            anchorEvent = anchorEvent,
                            direction = direction,
                            offsetMinutes = offsetMinutes,
                            parentName = availableParents.firstOrNull { it.id == parentId }?.name,
                            selectedDays = selectedDays,
                            onSelectedDaysChange = { selectedDays = it }
                        )
                    }
                }

                // Bottom Navigation Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (currentStep > 0) {
                            OutlinedButton(
                                onClick = { currentStep-- },
                                modifier = Modifier
                                    .heightIn(min = 54.dp)
                                    .testTag("builder_prev_button"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = CtaButtonDefaults.CompactPadding
                            ) {
                                AutoFitCtaText(text = "Back", tier = CtaTextTier.PRIMARY)
                            }
                        }

                        Button(
                            onClick = {
                                when (currentStep) {
                                    0 -> {
                                        if (name.isBlank()) {
                                            nameError = true
                                        } else {
                                            currentStep = 1
                                        }
                                    }
                                    1 -> {
                                        if (triggerMode == TriggerMode.CHAINED && parentId == null && availableParents.isNotEmpty()) {
                                            parentId = availableParents.first().id
                                        }
                                        currentStep = 2
                                    }
                                    2 -> {
                                        scope.launch {
                                            val isChain = triggerMode == TriggerMode.CHAINED && parentId != null
                                            val repeatStr = selectedDays.sorted().joinToString(",")
                                            val base = existingReminder ?: Reminder(name = name.trim(), type = type)
                                            val toSave = base.copy(
                                                name = name.trim(),
                                                type = type,
                                                notes = notes.trim(),
                                                anchorEvent = if (triggerMode == TriggerMode.ROUTINE) anchorEvent else "None",
                                                anchorTime = fixedTime,
                                                direction = when (triggerMode) {
                                                    TriggerMode.FIXED -> "Fixed"
                                                    TriggerMode.ROUTINE -> direction
                                                    TriggerMode.CHAINED -> "After"
                                                },
                                                offsetMinutes = if (triggerMode == TriggerMode.FIXED) 0 else offsetMinutes,
                                                parentId = if (isChain) parentId else null,
                                                isChainStart = !isChain,
                                                repeatDays = repeatStr.ifBlank { "1,2,3,4,5,6,7" },
                                                isActive = true
                                            )
                                            if (editingId != null) {
                                                viewModel.repository.updateReminder(toSave)
                                            } else {
                                                viewModel.repository.insertReminder(toSave)
                                                MemoCareAnalytics.trackFirstReminderCreated(
                                                    context = context,
                                                    source = ReminderCreateSource.MANUAL
                                                )
                                            }
                                            onSaved()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("builder_primary_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.StandardPadding
                        ) {
                            AutoFitCtaText(
                                text = when (currentStep) {
                                    0 -> "Next: Choose Timing"
                                    1 -> "Next: Repeat & Review"
                                    else -> if (editingId != null) "Save Changes" else "Save Reminder"
                                },
                                tier = CtaTextTier.PRIMARY
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepOneWhat(
    name: String,
    onNameChange: (String) -> Unit,
    nameError: Boolean,
    type: String,
    onTypeChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit
) {
    val suggestions = listOf(
        "Morning Medicine",
        "Evening Tablet",
        "Daily Health Check",
        "Glass of Water",
        "Evening Walk"
    )
    val categories = listOf("Medical", "Meal", "Hydration", "Lifestyle", "Kids")

    Text(
        text = "What is this reminder for?",
        style = MaterialTheme.typography.headlineSmall
    )

    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text("Reminder name (from your prescription)") },
        placeholder = { Text("e.g., Morning Medicine") },
        isError = nameError,
        supportingText = if (nameError) {
            { Text("Please enter a short name for this reminder") }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("builder_name_input")
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(suggestions) { suggestion ->
            AssistChip(
                onClick = { onNameChange(suggestion) },
                label = { Text(suggestion) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }

    Text(
        text = "Category",
        style = MaterialTheme.typography.titleMedium
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(categories) { cat ->
            FilterChip(
                selected = type == cat,
                onClick = { onTypeChange(cat) },
                label = { Text(cat) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("builder_category_$cat")
            )
        }
    }

    OutlinedTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = { Text("Helpful note or dosage (optional)") },
        placeholder = { Text("e.g., Take 1 tablet with warm water") },
        minLines = 2,
        maxLines = 4,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("builder_notes_input")
    )
}

@Composable
private fun StepTwoWhen(
    triggerMode: TriggerMode,
    onTriggerModeChange: (TriggerMode) -> Unit,
    fixedTime: String,
    onPickFixedTime: () -> Unit,
    anchorEvent: String,
    onAnchorEventChange: (String) -> Unit,
    direction: String,
    onDirectionChange: (String) -> Unit,
    offsetMinutes: Int,
    onOffsetChange: (Int) -> Unit,
    availableParents: List<Reminder>,
    selectedParentId: Int?,
    onSelectParent: (Int) -> Unit,
    prefs: MemoCarePrefsState
) {
    val care = LocalMemoCareColors.current

    Text(
        text = "When should it ring?",
        style = MaterialTheme.typography.headlineSmall
    )

    TriggerMode.entries.forEach { mode ->
        val selected = triggerMode == mode
        val disabled = mode == TriggerMode.CHAINED && availableParents.isEmpty()
        CareCard(
            onClick = if (!disabled) ({ onTriggerModeChange(mode) }) else null,
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
            borderColor = if (selected) MaterialTheme.colorScheme.primary else care.cardBorder,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("trigger_mode_${mode.name.lowercase()}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RadioButton(
                    selected = selected,
                    onClick = if (!disabled) ({ onTriggerModeChange(mode) }) else null,
                    enabled = !disabled
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (disabled) "Add at least one reminder first to chain after it" else mode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = care.subtleText
                    )
                }
            }
        }
    }

    when (triggerMode) {
        TriggerMode.FIXED -> {
            CareCard(onClick = onPickFixedTime, modifier = Modifier.testTag("builder_pick_time_card")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Alarm Time", style = MaterialTheme.typography.bodySmall, color = care.subtleText)
                        Text(
                            text = TimeFormatters.formatTime12Hour(fixedTime),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = onPickFixedTime,
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = CtaButtonDefaults.CompactPadding
                    ) {
                        AutoFitCtaText(text = "Change", tier = CtaTextTier.COMPACT)
                    }
                }
            }
        }

        TriggerMode.ROUTINE -> {
            val anchors = listOf(
                "WakeUp" to "Wake Up",
                "Breakfast" to "Breakfast",
                "Lunch" to "Lunch",
                "Dinner" to "Dinner",
                "Sleep" to "Bedtime"
            )
            Text("Which daily routine?", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(anchors) { (key, label) ->
                    FilterChip(
                        selected = anchorEvent == key,
                        onClick = { onAnchorEventChange(key) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Text("Timing", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Before" to "Before", "Fixed" to "At Routine", "After" to "After").forEach { (key, label) ->
                    FilterChip(
                        selected = direction == key,
                        onClick = {
                            onDirectionChange(key)
                            if (key == "Fixed") onOffsetChange(0)
                            else if (offsetMinutes == 0) onOffsetChange(15)
                        },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (direction != "Fixed") {
                Text("How many minutes $direction?", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(5, 10, 15, 30, 45, 60)) { mins ->
                        FilterChip(
                            selected = offsetMinutes == mins,
                            onClick = { onOffsetChange(mins) },
                            label = { Text("${mins} min") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            val baseTime = when (anchorEvent) {
                "WakeUp" -> prefs.mealWakeup
                "Breakfast" -> prefs.mealBreakfast
                "Lunch" -> prefs.mealLunch
                "Dinner" -> prefs.mealDinner
                "Sleep" -> prefs.mealSleep
                else -> "08:00"
            }
            val previewTime = computePreviewTime(baseTime, direction, offsetMinutes)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "Based on your routine times, this will ring around ${TimeFormatters.formatTime12Hour(previewTime)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                )
            }
        }

        TriggerMode.CHAINED -> {
            Text("Start after which task is marked Done?", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                availableParents.forEach { parent ->
                    val chosen = selectedParentId == parent.id
                    CareCard(
                        onClick = { onSelectParent(parent.id) },
                        containerColor = if (chosen) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface,
                        borderColor = if (chosen) MaterialTheme.colorScheme.primary else care.cardBorder
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = chosen, onClick = { onSelectParent(parent.id) })
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(parent.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    TimeFormatters.describeSchedule(parent),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = care.subtleText
                                )
                            }
                        }
                    }
                }
            }

            Text("Wait how long after it's done?", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(5, 10, 15, 30, 45, 60)) { mins ->
                    FilterChip(
                        selected = offsetMinutes == mins,
                        onClick = { onOffsetChange(mins) },
                        label = { Text("${mins} min") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StepThreeReview(
    name: String,
    type: String,
    notes: String,
    triggerMode: TriggerMode,
    fixedTime: String,
    anchorEvent: String,
    direction: String,
    offsetMinutes: Int,
    parentName: String?,
    selectedDays: Set<Int>,
    onSelectedDaysChange: (Set<Int>) -> Unit
) {
    val care = LocalMemoCareColors.current
    val allDays = setOf(
        Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
        Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
    )
    val weekdays = setOf(
        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
    )
    val weekends = setOf(Calendar.SATURDAY, Calendar.SUNDAY)

    Text("Which days should it repeat?", style = MaterialTheme.typography.headlineSmall)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = selectedDays == allDays,
            onClick = { onSelectedDaysChange(allDays) },
            label = { Text("Every Day") },
            modifier = Modifier.heightIn(min = 48.dp)
        )
        FilterChip(
            selected = selectedDays == weekdays,
            onClick = { onSelectedDaysChange(weekdays) },
            label = { Text("Weekdays") },
            modifier = Modifier.heightIn(min = 48.dp)
        )
        FilterChip(
            selected = selectedDays == weekends,
            onClick = { onSelectedDaysChange(weekends) },
            label = { Text("Weekends") },
            modifier = Modifier.heightIn(min = 48.dp)
        )
    }

    // Individual Calendar.DAY_OF_WEEK buttons (Sun=1..Sat=7)
    val dayButtons = listOf(
        Calendar.SUNDAY to "S",
        Calendar.MONDAY to "M",
        Calendar.TUESDAY to "T",
        Calendar.WEDNESDAY to "W",
        Calendar.THURSDAY to "T",
        Calendar.FRIDAY to "F",
        Calendar.SATURDAY to "S"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        dayButtons.forEach { (dow, shortLabel) ->
            val picked = selectedDays.contains(dow)
            Surface(
                onClick = {
                    val next = selectedDays.toMutableSet()
                    if (picked && next.size > 1) next.remove(dow) else next.add(dow)
                    onSelectedDaysChange(next)
                },
                shape = CircleShape,
                color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                border = if (care.isHighContrast) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("repeat_day_$dow")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (picked) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Plain-English Summary Card
    val scheduleText = when (triggerMode) {
        TriggerMode.FIXED -> "at ${TimeFormatters.formatTime12Hour(fixedTime)}"
        TriggerMode.ROUTINE -> {
            val anchor = TimeFormatters.anchorLabel(anchorEvent)
            when (direction) {
                "Before" -> "$offsetMinutes minutes before $anchor"
                "After" -> "$offsetMinutes minutes after $anchor"
                else -> "at $anchor"
            }
        }
        TriggerMode.CHAINED -> "$offsetMinutes minutes after \"${parentName ?: "previous task"}\" is marked Done"
    }
    val repeatText = TimeFormatters.formatRepeatDays(selectedDays.sorted().joinToString(","))

    CareCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = MaterialTheme.colorScheme.primary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Summary",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = "\"${name.trim()}\" ($type) will ring $scheduleText — $repeatText.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (notes.isNotBlank()) {
                Text(
                    text = "Note: ${notes.trim()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

private fun computePreviewTime(base24: String, direction: String, offsetMinutes: Int): String {
    val parts = base24.split(":")
    if (parts.size != 2) return base24
    val h = parts[0].toIntOrNull() ?: 8
    val m = parts[1].toIntOrNull() ?: 0
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, h)
        set(Calendar.MINUTE, m)
    }
    when (direction) {
        "Before" -> cal.add(Calendar.MINUTE, -offsetMinutes)
        "After" -> cal.add(Calendar.MINUTE, offsetMinutes)
    }
    return String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}
