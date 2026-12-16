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
import androidx.compose.ui.platform.LocalUriHandler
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
    val uriHandler = LocalUriHandler.current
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
                            text = "Only the Caregiver pays — one subscription covers your family. Try full cloud alerts free for 30 days. Your loved one's alarms NEVER stop.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Clear Guarantee: What Stays Free Forever (Both Patient & Free Caregiver)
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
                                text = "Always Free Forever (No Payment Needed)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = care.onDoneContainer
                            )
                        }
                        PlanFeatureRow(
                            Icons.Rounded.Alarm,
                            "All Patient Reminders, Exact Alarms & Voice",
                            "Unlimited local reminders, chained routines, full-screen spoken alerts, and offline daily logs are 100% free for patients forever — alarms NEVER stop."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.PictureAsPdf,
                            "Doctor-Ready Adherence PDF Exports (Free for Everyone)",
                            "Both Patients and Caregivers can export formatted Doctor PDFs anytime for free — generated locally on your device."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.Visibility,
                            "Free Caregiver View-Only Access (After Trial)",
                            "Even without upgrading, a free Caregiver keeps read-only daily status when opening the app, one-tap calling, and local Doctor PDF exports."
                        )
                        Text(
                            text = "Safety Promise: Patients never need to pay, and MemoCare will never silently disable existing alarms.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = care.onDoneContainer
                        )
                    }
                }

                // What Requires MemoCare Gold After 30-Day Free Trial (Caregiver Pays)
                CareCard(modifier = Modifier.testTag("paywall_gold_cloud_card")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "MemoCare Gold (Caregiver Pays — After 30-Day Trial)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Covers cloud alert delivery & remote caregiving tools across all your connected loved ones:",
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                        PlanFeatureRow(
                            Icons.Rounded.NotificationsActive,
                            "Automatic Missed & Skipped-Dose Push Alerts",
                            "Instant caregiver push and background alerts when a dose is skipped or missed (pauses after day 30 without Gold)."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.WifiOff,
                            "Proactive 6-Hour Offline-Parent Alerts",
                            "Automatic caregiver notification if your loved one's phone hasn't synced for 6+ hours."
                        )
                        PlanFeatureRow(
                            Icons.Rounded.Diversity1,
                            "Remote Schedule Editing & Multi-Loved-One Sync",
                            "Edit routines or meal times remotely and monitor more than one loved one from one Caregiver subscription."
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
                                Text("MemoCare Gold Monthly (Caregiver)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                            text = "Who Pays & Renewal Terms: Only the Caregiver subscribes ($0 today for 30 days, then Google Play automatically renews at ${entitlement.localizedRecurringPrice} unless canceled at least 24 hours before renewal in Google Play > Subscriptions). We notify BOTH the Caregiver and the Patient 7 days before automatic missed-dose alerts pause. Free Caregivers keep view-only status & Doctor PDFs, and Patient alarms stay free forever.",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("paywall_privacy_policy_button")
                    ) {
                        Text(
                            text = "Privacy Policy",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = care.subtleText
                    )
                    TextButton(
                        onClick = {
                            runCatching { uriHandler.openUri(TERMS_OF_SERVICE_URL) }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("paywall_terms_button")
                    ) {
                        Text(
                            text = "Terms of Service",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

private const val PRIVACY_POLICY_URL = "https://moyeenhaider3.github.io/memocare/privacy/"
private const val TERMS_OF_SERVICE_URL = "https://moyeenhaider3.github.io/memocare/terms/"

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
