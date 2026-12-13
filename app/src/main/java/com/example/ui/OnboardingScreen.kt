package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import com.example.ui.theme.MemoCareThemeMode
import com.example.util.TimeFormatters

@Composable
fun OnboardingScreen(
    viewModel: CareViewModel,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val prefs by viewModel.prefsState.collectAsStateWithLifecycle()
    val patientCircle by viewModel.patientCircle.collectAsStateWithLifecycle()
    val care = LocalMemoCareColors.current

    var step by remember { mutableIntStateOf(0) } // 0 = Welcome, 1 = Care Circle, 2 = Comfort & Meals
    var userName by remember(prefs.userName) { mutableStateOf(prefs.userName) }
    var userPhone by remember(prefs.userPhone) { mutableStateOf(prefs.userPhone) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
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
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Step Dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { idx ->
                            Box(
                                modifier = Modifier
                                    .height(8.dp)
                                    .width(if (idx == step) 28.dp else 10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx <= step) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            viewModel.completeOnboarding()
                            onComplete()
                        },
                        modifier = Modifier.testTag("onboarding_skip_all"),
                        contentPadding = CtaButtonDefaults.TightPadding
                    ) {
                        AutoFitCtaText(text = "Skip", tier = CtaTextTier.COMPACT)
                    }
                }

                // Main Step Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (step) {
                        0 -> {
                            Surface(
                                modifier = Modifier.size(80.dp),
                                shape = RoundedCornerShape(22.dp),
                                shadowElevation = 4.dp
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.memocare_app_icon),
                                    contentDescription = "MemoCare Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = "Welcome to MemoCare",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "A calm, clear medication & daily routine companion designed for older adults and family caregivers together.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = care.subtleText
                            )
                            CareCard {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OnboardingBullet(
                                        Icons.Rounded.RecordVoiceOver,
                                        "Clear full-screen spoken reminders"
                                    )
                                    OnboardingBullet(
                                        Icons.Rounded.Link,
                                        "Smart chains around real meal times"
                                    )
                                    OnboardingBullet(
                                        Icons.Rounded.Diversity1,
                                        "Live Care Circle dashboard for family caregivers"
                                    )
                                }
                            }
                        }

                        1 -> {
                            Text(
                                text = "Your Care Circle Profile",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "Optional — share your 6-character code with a family member anytime.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = care.subtleText
                            )
                            OutlinedTextField(
                                value = userName,
                                onValueChange = { userName = it },
                                label = { Text("Who is using MemoCare?") },
                                placeholder = { Text("e.g., Dad or Grandma Meera") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_user_name")
                            )
                            OutlinedTextField(
                                value = userPhone,
                                onValueChange = { userPhone = it.take(32) },
                                label = { Text("Your Phone Number (optional, for 1-tap family call)") },
                                placeholder = { Text("+1 555 123 4567") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_user_phone")
                            )
                            val code = patientCircle?.inviteCode.orEmpty()
                            if (code.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "YOUR CARE CIRCLE CODE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = code,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Find & share this code anytime in Settings.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        2 -> {
                            Text(
                                text = "Comfort & Meal Times",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "Choose comfortable reading settings and your usual meal times.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = care.subtleText
                            )

                            Text("Appearance", style = MaterialTheme.typography.titleSmall)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                MemoCareThemeMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = prefs.themeMode == mode,
                                        onClick = { viewModel.updateThemeMode(mode) },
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

                            Text("Text Size", style = MaterialTheme.typography.titleSmall)
                            val sizes = listOf("Medium" to "Medium", "Large" to "Large", "Extra Large" to "XL")
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                sizes.forEachIndexed { idx, (prefVal, label) ->
                                    SegmentedButton(
                                        selected = prefs.textSize == prefVal,
                                        onClick = { viewModel.updateTextSize(prefVal) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, sizes.size),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        AutoFitCtaText(text = label, tier = CtaTextTier.COMPACT)
                                    }
                                }
                            }

                            Text("Usual Meal Times", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MealChipButton(
                                    label = "Breakfast",
                                    time24 = prefs.mealBreakfast,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        TimeFormatters.showTimePicker(context, prefs.mealBreakfast) {
                                            viewModel.updateMealTime("meal_breakfast", it)
                                        }
                                    }
                                )
                                MealChipButton(
                                    label = "Lunch",
                                    time24 = prefs.mealLunch,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        TimeFormatters.showTimePicker(context, prefs.mealLunch) {
                                            viewModel.updateMealTime("meal_lunch", it)
                                        }
                                    }
                                )
                                MealChipButton(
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
                        }
                    }
                }

                // Bottom Action Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step-- },
                            modifier = Modifier
                                .heightIn(min = 54.dp)
                                .testTag("onboarding_back_button"),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CtaButtonDefaults.CompactPadding
                        ) {
                            AutoFitCtaText(text = "Back", tier = CtaTextTier.PRIMARY)
                        }
                    }

                    Button(
                        onClick = {
                            when (step) {
                                0 -> step = 1
                                1 -> {
                                    viewModel.updatePatientCareProfile(
                                        userName = userName,
                                        userPhone = userPhone
                                    )
                                    step = 2
                                }
                                else -> {
                                    viewModel.completeOnboarding()
                                    onComplete()
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 54.dp)
                            .testTag("onboarding_next_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        AutoFitCtaText(
                            text = when (step) {
                                0 -> "Get Started"
                                1 -> "Continue"
                                else -> "Start Using MemoCare"
                            },
                            tier = CtaTextTier.PRIMARY
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingBullet(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MealChipButton(
    label: String,
    time24: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 60.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            Text(
                text = TimeFormatters.formatTime12Hour(time24),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
        }
    }
}
