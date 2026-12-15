package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.firebase.GoogleAuthHelper
import com.example.firebase.GoogleSignInResult
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CareCard
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.LocalMemoCareColors
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    skipAutoSignIn: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val careColors = LocalMemoCareColors.current

    var isSigningIn by remember { mutableStateOf(false) }
    var attemptedSilent by remember { mutableStateOf(skipAutoSignIn) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Attempt silent auto-sign-in once for returning authorized accounts
    LaunchedEffect(Unit) {
        if (!attemptedSilent) {
            attemptedSilent = true
            isSigningIn = true
            when (val res = GoogleAuthHelper.attemptSilentSignIn(context)) {
                is GoogleSignInResult.Success -> Unit
                is GoogleSignInResult.Error -> errorMessage = res.message
                GoogleSignInResult.Cancelled, GoogleSignInResult.NoSavedCredential -> Unit
            }
            isSigningIn = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                modifier = Modifier.size(92.dp),
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp
            ) {
                Image(
                    painter = painterResource(id = R.drawable.memocare_app_icon),
                    contentDescription = "MemoCare Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "MemoCare",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Calm daily reminders & connected family care — in one peaceful app.",
                style = MaterialTheme.typography.bodyLarge,
                color = careColors.subtleText,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            CareCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AuthFeatureRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Reliable Routine Chains",
                        subtitle = "Meals, medications, and follow-ups flow in sequence without overwhelm."
                    )
                    AuthFeatureRow(
                        icon = Icons.Rounded.Diversity1,
                        title = "Live Care Circle Sync",
                        subtitle = "Family caregivers see skipped or missed doses automatically — no awkward texting."
                    )
                    AuthFeatureRow(
                        icon = Icons.Rounded.EditCalendar,
                        title = "Remote Schedule Support",
                        subtitle = "Trusted caregivers can update routines, adjust meal times, and send gentle notes."
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = careColors.skippedContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = careColors.skipped
                        )
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = careColors.skipped,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (isSigningIn) return@Button
                    errorMessage = null
                    scope.launch {
                        isSigningIn = true
                        when (val res = GoogleAuthHelper.signInInteractive(context)) {
                            is GoogleSignInResult.Success -> Unit
                            is GoogleSignInResult.Cancelled -> Unit
                            is GoogleSignInResult.NoSavedCredential ->
                                errorMessage = "Please select a Google account to continue."
                            is GoogleSignInResult.Error ->
                                errorMessage = res.message
                        }
                        isSigningIn = false
                    }
                },
                enabled = !isSigningIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .testTag("google_sign_in_button"),
                shape = RoundedCornerShape(18.dp),
                contentPadding = CtaButtonDefaults.StandardPadding
            ) {
                if (isSigningIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    AutoFitCtaText(
                        text = "Signing in...",
                        tier = CtaTextTier.PRIMARY,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                } else {
                    CtaButtonContent(
                        text = "Continue with Google",
                        leadingIcon = Icons.Rounded.AccountCircle,
                        tier = CtaTextTier.PRIMARY,
                        iconSize = 24.dp,
                        spacing = 10.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Your Care Circle stays private and encrypted. Only family members with your 6-character code can connect.",
                style = MaterialTheme.typography.bodySmall,
                color = careColors.subtleText,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val careColors = LocalMemoCareColors.current
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = careColors.subtleText
            )
        }
    }
}
