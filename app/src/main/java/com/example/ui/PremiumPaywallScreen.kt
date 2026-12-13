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
    val isSubscribed by billingManager.isSubscribed.collectAsState()
    val care = LocalMemoCareColors.current

    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("MemoCare Gold", style = MaterialTheme.typography.titleLarge) },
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
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Peace of mind for older adults and family caregivers with unlimited step-by-step routines and doctor-ready reports.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                CareCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GoldBenefit(
                            Icons.Rounded.Link,
                            "Unlimited Chained Routines",
                            "Link meals, medicines, and check-ins in exact multi-step order."
                        )
                        GoldBenefit(
                            Icons.Rounded.NotificationsActive,
                            "Full-Screen Spoken Alerts",
                            "Clear lock-screen takeover with slow, calm voice reminders."
                        )
                        GoldBenefit(
                            Icons.Rounded.PictureAsPdf,
                            "Doctor-Ready Adherence PDFs",
                            "Export clean summaries with per-medication statistics anytime."
                        )
                        GoldBenefit(
                            Icons.Rounded.Verified,
                            "100% Ad-Free & Calm",
                            "Zero distractions for seniors and caregivers."
                        )
                    }
                }

                CareCard {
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
                                Text("Monthly Plan", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "30-Day Free Trial",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = care.done,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("$4.99 / mo", style = MaterialTheme.typography.titleLarge)
                                Text("Cancel anytime", style = MaterialTheme.typography.bodySmall, color = care.subtleText)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text(
                            text = "No charge today. After your 30-day free trial, Google Play automatically renews at $4.99/month. Cancel anytime in Google Play Subscriptions at least 24 hours before renewal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = care.subtleText
                        )
                    }
                }

                if (isSubscribed) {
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
                                color = care.onDoneContainer
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            if (activity != null) {
                                billingManager.purchaseSubscription(activity) {
                                    Toast.makeText(context, "MemoCare Gold activated", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("paywall_start_trial_button"),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding
                    ) {
                        AutoFitCtaText(text = "Start 30-Day Free Trial", tier = CtaTextTier.PRIMARY)
                    }

                    TextButton(
                        onClick = {
                            billingManager.updateSubscriptionState(true)
                            Toast.makeText(context, "Subscription restored", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("paywall_restore_button"),
                        contentPadding = CtaButtonDefaults.CompactPadding
                    ) {
                        AutoFitCtaText(text = "Restore Purchases", tier = CtaTextTier.COMPACT)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun GoldBenefit(icon: ImageVector, title: String, subtitle: String) {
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
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = care.subtleText)
        }
    }
}
