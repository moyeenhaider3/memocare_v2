package com.example.ui.components

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.LocalFontScale
import com.example.ui.theme.LocalMemoCareColors
import com.example.ui.theme.PlusJakartaSans
import com.example.util.TimeFormatters

enum class CtaTextTier {
    HERO,
    PRIMARY,
    COMPACT
}

object CtaButtonDefaults {
    val StandardPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    val CompactPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    val TightPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
}

/**
 * Single-line CTA label that uses a unified typography scale across all screens and
 * automatically shrinks its font size in a single layout pass so labels never wrap
 * onto two lines under Medium, Large, or Extra Large text settings.
 */
@Composable
fun AutoFitCtaText(
    text: String,
    modifier: Modifier = Modifier,
    tier: CtaTextTier = CtaTextTier.PRIMARY,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Center
) {
    val scale = LocalFontScale.current
    val (targetSp, minSp, weight) = when (tier) {
        CtaTextTier.HERO -> Triple(
            when {
                scale >= 1.25f -> 20f
                scale >= 1.10f -> 19f
                else -> 18f
            },
            13f,
            FontWeight.Bold
        )
        CtaTextTier.PRIMARY -> Triple(
            when {
                scale >= 1.25f -> 17.5f
                scale >= 1.10f -> 16.5f
                else -> 15.5f
            },
            11f,
            FontWeight.Bold
        )
        CtaTextTier.COMPACT -> Triple(
            when {
                scale >= 1.25f -> 15f
                scale >= 1.10f -> 14.5f
                else -> 13.5f
            },
            10.5f,
            FontWeight.SemiBold
        )
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = remember(weight) {
        TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = weight
        )
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = when (textAlign) {
            TextAlign.Start, TextAlign.Left -> Alignment.CenterStart
            TextAlign.End, TextAlign.Right -> Alignment.CenterEnd
            else -> Alignment.Center
        }
    ) {
        val maxWidthPx = constraints.maxWidth
        val resolvedSp = if (!constraints.hasBoundedWidth || maxWidthPx <= 0) {
            targetSp
        } else {
            val safeMaxPx = (maxWidthPx - 2).coerceAtLeast(1)
            remember(
                text,
                targetSp,
                minSp,
                weight,
                safeMaxPx,
                density.density,
                density.fontScale
            ) {
                val targetWidth = textMeasurer.measure(
                    text = text,
                    style = baseStyle.copy(
                        fontSize = targetSp.sp,
                        lineHeight = (targetSp * 1.25f).sp
                    ),
                    maxLines = 1,
                    softWrap = false
                ).size.width

                if (targetWidth <= safeMaxPx) {
                    targetSp
                } else {
                    var low = minSp
                    var high = targetSp
                    while (high - low > 0.25f) {
                        val mid = (low + high) / 2f
                        val width = textMeasurer.measure(
                            text = text,
                            style = baseStyle.copy(
                                fontSize = mid.sp,
                                lineHeight = (mid * 1.25f).sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width
                        if (width <= safeMaxPx) {
                            low = mid
                        } else {
                            high = mid
                        }
                    }
                    low
                }
            }
        }

        Text(
            text = text,
            style = baseStyle.copy(
                fontSize = resolvedSp.sp,
                lineHeight = (resolvedSp * 1.25f).sp
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    }
}

@Composable
fun RowScope.CtaButtonContent(
    text: String,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    tier: CtaTextTier = CtaTextTier.PRIMARY,
    color: Color = Color.Unspecified,
    iconTint: Color = LocalContentColor.current,
    iconSize: Dp = when (tier) {
        CtaTextTier.HERO -> 24.dp
        CtaTextTier.PRIMARY -> 18.dp
        CtaTextTier.COMPACT -> 16.dp
    },
    spacing: Dp = if (tier == CtaTextTier.COMPACT) 5.dp else 8.dp
) {
    if (leadingIcon != null) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
        Spacer(modifier = Modifier.width(spacing))
    }
    AutoFitCtaText(
        text = text,
        tier = tier,
        color = color,
        modifier = Modifier.weight(1f, fill = false)
    )
    if (trailingIcon != null) {
        Spacer(modifier = Modifier.width(spacing))
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun CareCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalMemoCareColors.current.cardBorder,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val careColors = LocalMemoCareColors.current
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(careColors.borderWidth, borderColor)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border,
            shadowElevation = if (careColors.isDark || careColors.isHighContrast) 0.dp else 1.dp
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border,
            shadowElevation = if (careColors.isDark || careColors.isHighContrast) 0.dp else 1.dp
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun categoryIcon(type: String): ImageVector = when (type) {
    "Medical" -> Icons.Rounded.Medication
    "Meal" -> Icons.Rounded.Restaurant
    "Hydration" -> Icons.Rounded.WaterDrop
    "Kids" -> Icons.Rounded.School
    else -> Icons.Rounded.WbSunny
}

@Composable
fun categoryTint(type: String): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    val care = LocalMemoCareColors.current
    return when (type) {
        "Medical" -> cs.primaryContainer to cs.onPrimaryContainer
        "Meal" -> care.warningContainer to care.onWarningContainer
        "Hydration" -> cs.primaryContainer to cs.primary
        "Kids" -> care.doneContainer to care.onDoneContainer
        else -> cs.surfaceVariant to cs.onSurfaceVariant
    }
}

@Composable
fun StatusPill(
    action: String?,
    overdueMinutes: Int? = null,
    modifier: Modifier = Modifier
) {
    val care = LocalMemoCareColors.current
    val cs = MaterialTheme.colorScheme

    val (label, bg, fg) = when {
        action == "DONE" -> Triple("Done", care.doneContainer, care.onDoneContainer)
        action == "SNOOZED" -> Triple("Snoozed", care.warningContainer, care.onWarningContainer)
        action == "SKIPPED" -> Triple("Skipped", care.skippedContainer, care.skipped)
        action == "MISSED" -> Triple("Missed", care.skippedContainer, care.skipped)
        action == "PAUSED_BY_PARENT" -> Triple("Paused", cs.surfaceVariant, cs.onSurfaceVariant)
        overdueMinutes != null && overdueMinutes > 0 -> Triple(
            "Overdue ${TimeFormatters.formatDurationHuman(overdueMinutes)}",
            care.warningContainer,
            care.onWarningContainer
        )
        else -> return
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(99.dp),
        color = bg,
        border = if (care.isHighContrast) BorderStroke(1.5.dp, cs.outline) else null
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

val SKIP_REASON_OPTIONS = listOf(
    "Already took it earlier" to Icons.Rounded.CheckCircleOutline,
    "Not feeling well today" to Icons.Rounded.Healing,
    "Ran out of medicine" to Icons.Rounded.Inventory2,
    "Doctor advised to skip" to Icons.Rounded.MedicalServices,
    "Skip without a reason" to Icons.Rounded.SkipNext
)

@Composable
fun SkipReasonDialog(
    reminderName: String,
    careCircleConnected: Boolean,
    onConfirmSkip: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val care = LocalMemoCareColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Skip $reminderName?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap a quick reason so your care log stays accurate.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = care.subtleText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SKIP_REASON_OPTIONS.forEachIndexed { index, (label, icon) ->
                    val reasonPayload = if (index == SKIP_REASON_OPTIONS.lastIndex) "" else label
                    OutlinedButton(
                        onClick = { onConfirmSkip(reasonPayload) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("skip_reason_option_$index"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(care.borderWidth, care.cardBorder),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            AutoFitCtaText(
                                text = label,
                                tier = CtaTextTier.COMPACT,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (careCircleConnected) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Diversity1,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Your Care Circle dashboard updates automatically so family stays informed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("skip_dialog_cancel")
            ) {
                AutoFitCtaText(text = "Go Back", tier = CtaTextTier.COMPACT)
            }
        }
    )
}

fun hasMissingCriticalPermissions(context: Context): Boolean {
    val notifMissing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
    } else false

    val exactMissing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        am?.canScheduleExactAlarms() == false
    } else false

    return notifMissing || exactMissing
}
