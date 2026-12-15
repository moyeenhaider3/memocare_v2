package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Prescription-free Routine Template definition.
 * Contains ZERO preset drug names, dosages, or medical timings — the user enters and confirms
 * every detail directly from their own prescription or daily plan.
 */
data class RoutineTemplateDefinition(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val requiresPrescriptionConfirmation: Boolean,
    val slots: List<RoutineTemplateSlot>
)

data class RoutineTemplateSlot(
    val slotLabel: String,
    val defaultName: String = "",
    val placeholder: String,
    val defaultAnchorEvent: String = "None",
    val defaultTime24: String = "08:00",
    val defaultDirection: String = "Fixed",
    val defaultOffsetMinutes: Int = 0,
    val isLinkedToPrevious: Boolean = false,
    val defaultNotes: String = ""
)

data class ConfirmedTemplateStep(
    val name: String,
    val category: String,
    val anchorEvent: String,
    val anchorTime: String,
    val direction: String,
    val offsetMinutes: Int,
    val isLinkedToPrevious: Boolean,
    val notes: String
)

object SafeRoutineTemplates {
    val all: List<RoutineTemplateDefinition> = listOf(
        RoutineTemplateDefinition(
            id = "morning_followup_chain",
            title = "Morning & Follow-Up Chain",
            subtitle = "Two linked steps — enter your medicine/task and wait time from your prescription",
            category = "Medical",
            requiresPrescriptionConfirmation = true,
            slots = listOf(
                RoutineTemplateSlot(
                    slotLabel = "Step 1 (Anchor Reminder)",
                    placeholder = "Enter medicine or task from prescription",
                    defaultAnchorEvent = "WakeUp",
                    defaultTime24 = "07:00",
                    defaultDirection = "Fixed",
                    defaultOffsetMinutes = 0,
                    isLinkedToPrevious = false
                ),
                RoutineTemplateSlot(
                    slotLabel = "Step 2 (Linked Follow-Up)",
                    placeholder = "Enter follow-up step (e.g., Meal or 2nd item)",
                    defaultAnchorEvent = "None",
                    defaultTime24 = "08:00",
                    defaultDirection = "After",
                    defaultOffsetMinutes = 30,
                    isLinkedToPrevious = true
                )
            )
        ),
        RoutineTemplateDefinition(
            id = "twice_daily_routine",
            title = "Twice-Daily Schedule",
            subtitle = "Morning and evening slots — enter exact names, doses & times from your label",
            category = "Medical",
            requiresPrescriptionConfirmation = true,
            slots = listOf(
                RoutineTemplateSlot(
                    slotLabel = "Morning Slot",
                    placeholder = "Enter morning item from prescription",
                    defaultAnchorEvent = "Breakfast",
                    defaultTime24 = "08:00",
                    defaultDirection = "Fixed",
                    defaultOffsetMinutes = 0,
                    isLinkedToPrevious = false
                ),
                RoutineTemplateSlot(
                    slotLabel = "Evening Slot",
                    placeholder = "Enter evening item from prescription",
                    defaultAnchorEvent = "Dinner",
                    defaultTime24 = "20:00",
                    defaultDirection = "Fixed",
                    defaultOffsetMinutes = 0,
                    isLinkedToPrevious = false
                )
            )
        ),
        RoutineTemplateDefinition(
            id = "meal_anchored_slot",
            title = "Meal-Anchored Check-In",
            subtitle = "Tie a custom reminder to Breakfast, Lunch, or Dinner with your chosen timing",
            category = "Medical",
            requiresPrescriptionConfirmation = true,
            slots = listOf(
                RoutineTemplateSlot(
                    slotLabel = "Meal Reminder",
                    placeholder = "Enter reminder name from prescription",
                    defaultAnchorEvent = "Breakfast",
                    defaultTime24 = "08:00",
                    defaultDirection = "After",
                    defaultOffsetMinutes = 0,
                    isLinkedToPrevious = false
                )
            )
        ),
        RoutineTemplateDefinition(
            id = "daily_hydration",
            title = "Daily Hydration Check-Ins",
            subtitle = "Gentle water check-ins throughout the day (non-medical)",
            category = "Hydration",
            requiresPrescriptionConfirmation = false,
            slots = listOf(
                RoutineTemplateSlot(
                    slotLabel = "Morning Water",
                    defaultName = "Morning Glass of Water",
                    placeholder = "Water reminder name",
                    defaultAnchorEvent = "None",
                    defaultTime24 = "09:00",
                    defaultDirection = "Fixed",
                    defaultNotes = "Drink a comfortable glass of water."
                ),
                RoutineTemplateSlot(
                    slotLabel = "Afternoon Water",
                    defaultName = "Afternoon Glass of Water",
                    placeholder = "Water reminder name",
                    defaultAnchorEvent = "None",
                    defaultTime24 = "14:30",
                    defaultDirection = "Fixed",
                    defaultNotes = "Drink a comfortable glass of water."
                ),
                RoutineTemplateSlot(
                    slotLabel = "Evening Water",
                    defaultName = "Evening Glass of Water",
                    placeholder = "Water reminder name",
                    defaultAnchorEvent = "None",
                    defaultTime24 = "18:00",
                    defaultDirection = "Fixed",
                    defaultNotes = "Drink a comfortable glass of water."
                )
            )
        )
    )
}

@Composable
fun PrescriptionTemplateDialog(
    template: RoutineTemplateDefinition,
    onDismiss: () -> Unit,
    onConfirmSave: (List<ConfirmedTemplateStep>) -> Unit
) {
    val names = remember(template.id) {
        mutableStateListOf<String>().apply { addAll(template.slots.map { it.defaultName }) }
    }
    val notes = remember(template.id) {
        mutableStateListOf<String>().apply { addAll(template.slots.map { it.defaultNotes }) }
    }
    val times = remember(template.id) {
        mutableStateListOf<String>().apply { addAll(template.slots.map { it.defaultTime24 }) }
    }
    val anchors = remember(template.id) {
        mutableStateListOf<String>().apply { addAll(template.slots.map { it.defaultAnchorEvent }) }
    }
    val offsets = remember(template.id) {
        mutableStateListOf<String>().apply {
            addAll(template.slots.map { if (it.isLinkedToPrevious) "" else it.defaultOffsetMinutes.toString() })
        }
    }
    var prescriptionConfirmed by remember(template.id) {
        mutableStateOf(!template.requiresPrescriptionConfirmation)
    }
    var validationError by remember(template.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .widthIn(max = 520.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = template.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (template.requiresPrescriptionConfirmation) {
                    Text(
                        text = "Enter names, doses & exact timings from your own prescription.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                template.slots.forEachIndexed { idx, slot ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = slot.slotLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = names[idx],
                                onValueChange = {
                                    names[idx] = it
                                    validationError = null
                                },
                                label = { Text("Reminder Name *") },
                                placeholder = { Text(slot.placeholder) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("template_slot_name_$idx")
                            )
                            OutlinedTextField(
                                value = notes[idx],
                                onValueChange = { notes[idx] = it },
                                label = { Text("Dose / Instructions (from prescription)") },
                                placeholder = { Text("e.g., Dose & special instructions") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("template_slot_notes_$idx")
                            )
                            if (slot.isLinkedToPrevious) {
                                OutlinedTextField(
                                    value = offsets[idx],
                                    onValueChange = {
                                        offsets[idx] = it.filter { ch -> ch.isDigit() }.take(3)
                                        validationError = null
                                    },
                                    label = { Text("Minutes after Step 1 *") },
                                    placeholder = { Text("Enter wait time (minutes)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("template_slot_offset_$idx")
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = times[idx],
                                        onValueChange = { times[idx] = it.take(5) },
                                        label = { Text("Time (HH:MM)") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("template_slot_time_$idx")
                                    )
                                    if (anchors[idx] != "None") {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        ) {
                                            Text(
                                                text = "Anchor: ${anchors[idx]}",
                                                style = MaterialTheme.typography.labelMedium,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (template.requiresPrescriptionConfirmation) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = prescriptionConfirmed,
                                onCheckedChange = {
                                    prescriptionConfirmed = it
                                    validationError = null
                                },
                                modifier = Modifier.testTag("template_confirm_checkbox")
                            )
                            Text(
                                text = "I entered and confirmed these names, doses, and timings from my own prescription.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val missingName = names.any { it.trim().isBlank() }
                    if (missingName) {
                        validationError = "Please enter a name for every reminder slot."
                        return@Button
                    }
                    val missingLinkedOffset = template.slots.indices.any { i ->
                        template.slots[i].isLinkedToPrevious && (offsets[i].toIntOrNull() ?: 0) <= 0
                    }
                    if (missingLinkedOffset) {
                        validationError = "Please enter the wait time in minutes from your prescription."
                        return@Button
                    }
                    if (template.requiresPrescriptionConfirmation && !prescriptionConfirmed) {
                        validationError = "Please check the confirmation box before saving."
                        return@Button
                    }
                    val steps = template.slots.mapIndexed { idx, slot ->
                        val parsedTime = times[idx].trim().takeIf {
                            Regex("^([01]?\\d|2[0-3]):[0-5]\\d$").matches(it)
                        } ?: slot.defaultTime24
                        val normalizedTime = if (parsedTime.length == 4) "0$parsedTime" else parsedTime
                        val offsetVal = if (slot.isLinkedToPrevious) {
                            (offsets[idx].toIntOrNull() ?: 15).coerceIn(1, 720)
                        } else {
                            slot.defaultOffsetMinutes
                        }
                        ConfirmedTemplateStep(
                            name = names[idx].trim(),
                            category = template.category,
                            anchorEvent = if (slot.isLinkedToPrevious) "None" else anchors[idx],
                            anchorTime = normalizedTime,
                            direction = if (slot.isLinkedToPrevious) "After" else slot.defaultDirection,
                            offsetMinutes = offsetVal,
                            isLinkedToPrevious = slot.isLinkedToPrevious,
                            notes = notes[idx].trim()
                        )
                    }
                    onConfirmSave(steps)
                },
                modifier = Modifier.testTag("template_confirm_save_button")
            ) {
                AutoFitCtaText(text = "Save Routine", tier = CtaTextTier.PRIMARY)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
            }
        }
    )
}
