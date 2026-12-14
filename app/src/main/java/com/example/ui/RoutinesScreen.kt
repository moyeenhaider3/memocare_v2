package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Reminder
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.PrescriptionTemplateDialog
import com.example.ui.components.RoutineTemplateDefinition
import com.example.ui.components.SafeRoutineTemplates
import com.example.ui.components.categoryIcon
import com.example.ui.components.categoryTint
import com.example.ui.theme.LocalMemoCareColors
import com.example.util.TimeFormatters

private enum class RoutinesSubTab(val label: String) {
    MY_ROUTINES("My Routines"),
    TEMPLATES("Templates")
}

private fun templateIcon(id: String): ImageVector = when (id) {
    "morning_followup_chain" -> Icons.Rounded.Link
    "twice_daily_routine" -> Icons.Rounded.WbTwilight
    "meal_anchored_slot" -> Icons.Rounded.Restaurant
    else -> Icons.Rounded.WaterDrop
}

@Composable
fun RoutinesScreen(
    viewModel: CareViewModel,
    onAddReminder: () -> Unit,
    onAddFollowUpStep: (parentId: Int) -> Unit,
    onEditReminder: (reminderId: Int) -> Unit,
    onOpenGuide: () -> Unit
) {
    val allReminders by viewModel.allReminders.collectAsStateWithLifecycle()
    val care = LocalMemoCareColors.current

    var subTab by remember { mutableStateOf(RoutinesSubTab.MY_ROUTINES) }
    var deleteCandidate by remember { mutableStateOf<ChainTreeNode?>(null) }
    var activeTemplate by remember { mutableStateOf<RoutineTemplateDefinition?>(null) }

    val trees = remember(allReminders) { CareViewModel.buildChainTrees(allReminders) }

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
            item(key = "routines_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Routines",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onOpenGuide,
                            modifier = Modifier.testTag("routines_open_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = "Open Caregiver Guide",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        FilledTonalButton(
                            onClick = onAddReminder,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("routines_add_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            CtaButtonContent(
                                text = "New",
                                leadingIcon = Icons.Rounded.Add,
                                tier = CtaTextTier.COMPACT,
                                iconSize = 18.dp
                            )
                        }
                    }
                }
            }

            // Segmented Switcher
            item(key = "routines_switcher") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RoutinesSubTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = subTab == tab,
                            onClick = { subTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = RoutinesSubTab.entries.size
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("routines_tab_${tab.name.lowercase()}")
                        ) {
                            AutoFitCtaText(text = tab.label, tier = CtaTextTier.COMPACT)
                        }
                    }
                }
            }

            if (subTab == RoutinesSubTab.MY_ROUTINES) {
                if (trees.isEmpty()) {
                    item(key = "empty_routines") {
                        CareCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "No routines yet",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Create a custom reminder or pick a blank Routine Template and enter your own prescription details.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = care.subtleText
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { subTab = RoutinesSubTab.TEMPLATES },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                        contentPadding = CtaButtonDefaults.CompactPadding
                                    ) {
                                        AutoFitCtaText(text = "View Templates", tier = CtaTextTier.COMPACT)
                                    }
                                    OutlinedButton(
                                        onClick = onAddReminder,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                        contentPadding = CtaButtonDefaults.CompactPadding
                                    ) {
                                        AutoFitCtaText(text = "Create New", tier = CtaTextTier.COMPACT)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(trees, key = { "chain_root_${it.reminder.id}" }) { rootNode ->
                        ChainGroupCard(
                            rootNode = rootNode,
                            onToggleActive = { id, active -> viewModel.toggleReminderActive(id, active) },
                            onEdit = onEditReminder,
                            onRequestDelete = { deleteCandidate = it },
                            onAddNextStep = onAddFollowUpStep
                        )
                    }
                }
            } else {
                item(key = "packs_intro") {
                    Text(
                        text = "Pick a routine layout below. MemoCare never guesses drug names or doses — you enter and confirm every detail from your own prescription.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = care.subtleText
                    )
                }

                items(SafeRoutineTemplates.all, key = { it.id }) { template ->
                    RoutineTemplateCard(
                        template = template,
                        onSelect = { activeTemplate = template }
                    )
                }
            }
        }
    }

    activeTemplate?.let { template ->
        PrescriptionTemplateDialog(
            template = template,
            onDismiss = { activeTemplate = null },
            onConfirmSave = { steps ->
                viewModel.installConfirmedTemplate(steps, template.title)
                activeTemplate = null
                subTab = RoutinesSubTab.MY_ROUTINES
            }
        )
    }

    deleteCandidate?.let { node ->
        val hasChildren = node.children.isNotEmpty()
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Delete ${node.reminder.name}?") },
            text = {
                Text(
                    if (hasChildren) {
                        "This reminder has follow-up steps linked after it. Would you like to delete the whole chain, or only this step?"
                    } else {
                        "This will cancel its alarm and remove it from your routines."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteReminder(node.reminder.id, deleteChildren = hasChildren)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_reminder"),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    AutoFitCtaText(
                        text = if (hasChildren) "Delete Chain" else "Delete",
                        tier = CtaTextTier.COMPACT
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasChildren) {
                        TextButton(
                            onClick = {
                                viewModel.deleteReminder(node.reminder.id, deleteChildren = false)
                                deleteCandidate = null
                            },
                            contentPadding = CtaButtonDefaults.TightPadding
                        ) {
                            AutoFitCtaText(text = "Only This Step", tier = CtaTextTier.COMPACT)
                        }
                    }
                    TextButton(
                        onClick = { deleteCandidate = null },
                        contentPadding = CtaButtonDefaults.TightPadding
                    ) {
                        AutoFitCtaText(text = "Cancel", tier = CtaTextTier.COMPACT)
                    }
                }
            }
        )
    }
}

@Composable
private fun ChainGroupCard(
    rootNode: ChainTreeNode,
    onToggleActive: (Int, Boolean) -> Unit,
    onEdit: (Int) -> Unit,
    onRequestDelete: (ChainTreeNode) -> Unit,
    onAddNextStep: (parentId: Int) -> Unit
) {
    val flatChain = remember(rootNode) { CareViewModel.flattenTree(listOf(rootNode)) }
    val lastNode = flatChain.last()

    CareCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            flatChain.forEachIndexed { index, node ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
                ChainStepItem(
                    node = node,
                    onToggleActive = { onToggleActive(node.reminder.id, it) },
                    onEdit = { onEdit(node.reminder.id) },
                    onDelete = { onRequestDelete(node) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { onAddNextStep(lastNode.reminder.id) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_next_step_${lastNode.reminder.id}"),
                    contentPadding = CtaButtonDefaults.CompactPadding
                ) {
                    CtaButtonContent(
                        text = "Add Next Step",
                        leadingIcon = Icons.Rounded.AddLink,
                        tier = CtaTextTier.COMPACT,
                        iconSize = 18.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun ChainStepItem(
    node: ChainTreeNode,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val r: Reminder = node.reminder
    val care = LocalMemoCareColors.current
    val indent = (node.depth * 16).coerceAtMost(48).dp
    val (iconBg, iconFg) = categoryTint(r.type)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (node.depth > 0) {
            Icon(
                imageVector = Icons.Rounded.SubdirectoryArrowRight,
                contentDescription = "Chained step",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(r.type),
                    contentDescription = r.type,
                    tint = iconFg,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = r.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (r.isActive) MaterialTheme.colorScheme.onSurface else care.subtleText
            )
            Text(
                text = "${TimeFormatters.describeSchedule(r, node.parentName)} • ${TimeFormatters.formatRepeatDays(r.repeatDays)}",
                style = MaterialTheme.typography.bodySmall,
                color = care.subtleText
            )
        }

        Switch(
            checked = r.isActive,
            onCheckedChange = onToggleActive,
            modifier = Modifier.testTag("routine_switch_${r.id}")
        )

        IconButton(
            onClick = onEdit,
            modifier = Modifier.testTag("routine_edit_${r.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Edit ${r.name}",
                tint = MaterialTheme.colorScheme.primary
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("routine_delete_${r.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete ${r.name}",
                tint = care.skipped
            )
        }
    }
}

@Composable
private fun RoutineTemplateCard(
    template: RoutineTemplateDefinition,
    onSelect: () -> Unit
) {
    val care = LocalMemoCareColors.current
    val (iconBg, iconFg) = categoryTint(template.category)

    CareCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = templateIcon(template.id),
                        contentDescription = template.title,
                        tint = iconFg,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = template.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = template.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = care.subtleText
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    template.slots.forEach { slot ->
                        Text(
                            text = "• ${slot.slotLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Button(
                onClick = onSelect,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("install_template_${template.id}"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = CtaButtonDefaults.StandardPadding
            ) {
                CtaButtonContent(
                    text = "Fill From Prescription",
                    leadingIcon = Icons.Rounded.EditNote,
                    tier = CtaTextTier.PRIMARY
                )
            }
        }
    }
}
