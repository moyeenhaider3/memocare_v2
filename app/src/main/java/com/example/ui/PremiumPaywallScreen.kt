package com.example.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.billing.BillingManager
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumPaywallScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val billingManager = remember { BillingManager.getInstance(context) }
    val entitlement by billingManager.entitlement.collectAsState()
    val care = LocalMemoCareColors.current

    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Pricing & MemoCare Gold", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("paywall_back_button")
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
                    .widthIn(max = 580.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Hero Header
                CareCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.primary
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "MemoCare Gold",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "30 days free to try full family cloud sync & push alerts. Clear pricing up front — your loved one's alarms NEVER stop.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Clear Guarantee: What Stays Free Forever
                CareCard(
                    containerColor = care.doneContainer.copy(alpha = 0.65f),
                    borderColor = care.done,
                    modifier = Modifier.testTag("paywall_free_forever_card")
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
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = care.done
                            )
                            Text(
                                text = "Always Free — Alarms Never Stop",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = care.onDoneContainer
                            )
                        }
                        PlanFeatureRow(
                            Icons.Rounded.Alarm,
                            "On-Device Reminders & Exact Alarms",
                            "Unlimited local reminders, chained routines, full-screen alerts, and spoken voice reminders stay free forever — even if your trial ends."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.FactCheck,
                            "Offline Daily Care Log",
                            "All Done, Snoozed, and Skipped history on your phone works completely offline with zero ads."
                        )
                        Text(
                            text = "Safety Promise: MemoCare will never silently disable or pause existing alarms when a trial or subscription ends.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = care.onDoneContainer
                        )
                    }
                }

                // What Requires MemoCare Gold After 30-Day Free Trial (Cloud-Cost Features)
                CareCard(modifier = Modifier.testTag("paywall_gold_cloud_card")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "MemoCare Gold (After 30-Day Free Trial)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Covers cloud servers & real-time push alert delivery:",
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                        PlanFeatureRow(
                            Icons.Rounded.NotificationsActive,
                            "Instant Caregiver Cloud Push Alerts",
                            "Real-time push notifications sent to family caregivers when a dose is skipped or missed."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.Diversity1,
                            "Multi-Patient Family Sync & Remote Edits",
                            "Manage schedules remotely across devices and monitor live sync status."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.PictureAsPdf,
                            "Doctor-Ready Adherence PDF Exports",
                            "Export clean summaries with per-reminder adherence stats anytime."
                        )
                    }
                }

                // Transparent Pricing & Auto-Renewal Terms BEFORE Trial Starts
                CareCard(modifier = Modifier.testTag("paywall_terms_card")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("MemoCare Gold Monthly", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (entitlement.daysRemainingInTrial > 0 && !entitlement.isSubscribed) {
                                        "30-Day Free Trial (${entitlement.daysRemainingInTrial} days left)"
                                    } else {
                                        "30-Day Free Trial for New Subscribers"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = care.done,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = entitlement.localizedRecurringPrice,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Cancel anytime", style = MaterialTheme.typography.bodySmall, color = care.subtleText)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text(
                            text = "Pricing & Renewal Terms: $0 today during your 30-day free trial. After the trial, Google Play automatically renews at ${entitlement.localizedRecurringPrice} unless canceled at least 24 hours before renewal in Google Play > Subscriptions. We send clear notice before your trial ends, and your loved one's on-device alarms remain free forever.",
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                    }
                }

                entitlement.statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (entitlement.isSubscribed) {
                    CareCard(containerColor = care.doneContainer, borderColor = care.done) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = care.done)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "MemoCare Gold is Active",
                                style = MaterialTheme.typography.titleMedium,
                                color = care.onDoneContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            if (activity != null) {
                                billingManager.purchaseSubscription(activity)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("paywall_start_trial_button"),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        AutoFitCtaText(
                            text = "Start 30-Day Free Trial (${entitlement.localizedRecurringPrice} after)",
                            tier = CtaTextTier.PRIMARY
                        )
                    }

                    TextButton(
                        onClick = {
                            billingManager.restorePurchases { _, message ->
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("paywall_restore_button"),
                        contentPadding = CtaButtonDefaults.CompactPadding
                    ) {
                        AutoFitCtaText(text = "Restore Play Store Purchases", tier = CtaTextTier.COMPACT)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PlanFeatureRow(icon: ImageVector, title: String, subtitle: String) {
    val care = LocalMemoCareColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = care.subtleText)
        }
    }
}
