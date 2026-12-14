package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.PrescriptionTemplateDialog
import com.example.ui.components.RoutineTemplateDefinition
import com.example.ui.components.SafeRoutineTemplates
import com.example.ui.theme.LocalMemoCareColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoCareGuideScreen(
    viewModel: CareViewModel,
    onBack: () -> Unit
) {
    val care = LocalMemoCareColors.current
    var activeTemplate by remember { mutableStateOf<RoutineTemplateDefinition?>(null) }
    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Family Guide", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("guide_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CareCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.primary
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "How MemoCare Works",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "MemoCare adapts to real life—meals, wake-up times, and follow-up timing gaps—while keeping every prescription detail entered and confirmed by you.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                GuideConceptCard(
                    icon = Icons.Rounded.Schedule,
                    title = "1. Daily Routine Anchors",
                    body = "Set Wake Up, Breakfast, Lunch, Dinner, and Bedtime once in Settings. If meals run late on any day, open 'Just Happened?' on the Today tab to shift today's reminders automatically."
                )

                GuideConceptCard(
                    icon = Icons.Rounded.Link,
                    title = "2. Safe Step-by-Step Chains",
                    body = "Link a follow-up reminder to start only after a previous task is marked Done. If someone skips a step, MemoCare pauses dependent steps safely and requires confirmation before overriding."
                )

                GuideConceptCard(
                    icon = Icons.Rounded.Diversity1,
                    title = "3. Consent-First Family Care Circle",
                    body = "A caregiver can set up a starter plan and send a WhatsApp or SMS invite link. Nothing is shared until the patient signs in, reviews what is shared, and explicitly taps Approve."
                )

                Text(
                    text = "Start From a Blank Routine Template",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 6.dp)
                )

                SafeRoutineTemplates.all.take(3).forEach { template ->
                    GuideExampleCard(
                        title = template.title,
                        description = template.subtitle,
                        buttonLabel = "Customize Template",
                        tag = "guide_template_${template.id}",
                        onAdd = { activeTemplate = template }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Tip: Visit Settings → Alarm Reliability to verify notifications, exact alarms, and run a live test alert on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = care.subtleText,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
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
            }
        )
    }
}

@Composable
private fun GuideConceptCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    val care = LocalMemoCareColors.current
    CareCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = care.subtleText)
            }
        }
    }
}

@Composable
private fun GuideExampleCard(
    title: String,
    description: String,
    buttonLabel: String,
    tag: String,
    onAdd: () -> Unit
) {
    val care = LocalMemoCareColors.current
    CareCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = care.subtleText)
            FilledTonalButton(
                onClick = onAdd,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(tag),
                shape = RoundedCornerShape(12.dp),
                contentPadding = CtaButtonDefaults.StandardPadding
            ) {
                CtaButtonContent(
                    text = buttonLabel,
                    leadingIcon = Icons.Rounded.EditNote,
                    tier = CtaTextTier.PRIMARY
                )
            }
        }
    }
}
