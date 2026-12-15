package com.example.ui

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.analytics.MemoCareAnalytics
import com.example.data.AppDatabase
import com.example.data.ReminderRepository
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CtaButtonContent
import com.example.ui.components.CtaButtonDefaults
import com.example.ui.components.CtaTextTier
import com.example.ui.components.SkipReasonDialog
import com.example.ui.components.categoryIcon
import com.example.ui.theme.AlertCardAlabaster
import com.example.ui.theme.AlertDeepCanvas
import com.example.ui.theme.AlertDoneEmerald
import com.example.ui.theme.DeepCalmTeal
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.WarmAmberBg
import com.example.ui.theme.WarmCharcoal
import com.example.ui.theme.WarmMutedInk
import com.example.util.AlarmReadinessChecker
import com.example.util.TimeFormatters
import com.example.util.TtsSpeaker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

class AlertActivity : ComponentActivity() {
    companion object {
        const val EXTRA_IS_TEST_ALERT = "IS_TEST_ALERT"
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var ttsSpeaker: TtsSpeaker? = null
    private var escalationJob: Job? = null
    private val actionCommitted = AtomicBoolean(false)

    private lateinit var repository: ReminderRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()

        val db = AppDatabase.getDatabase(applicationContext)
        repository = ReminderRepository(db.reminderDao(), applicationContext)
        ttsSpeaker = TtsSpeaker(applicationContext)

        handleAlertIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        actionCommitted.set(false)
        stopAudioAndVibration()
        escalationJob?.cancel()
        handleAlertIntent(intent)
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun handleAlertIntent(intent: Intent) {
        val isTestAlert = intent.getBooleanExtra(EXTRA_IS_TEST_ALERT, false)
        val isPreview = intent.getBooleanExtra("PREVIEW_MODE", false) || isTestAlert
        val reminderId = intent.getIntExtra("REMINDER_ID", -1)
        val reminderName = intent.getStringExtra("REMINDER_NAME")
            ?: if (isTestAlert) "Test Reminder Alert" else "Medication Reminder"
        val reminderNotes = intent.getStringExtra("REMINDER_NOTES")
            ?: if (isTestAlert) "If you can see and hear this clearly, your alarms are ready." else ""
        val reminderType = intent.getStringExtra("REMINDER_TYPE") ?: "Medical"

        if (!isPreview && reminderId == -1) {
            finish()
            return
        }

        lifecycleScope.launch {
            var nextStepPreview: String? = null
            if (!isPreview) {
                val reminder = withContext(Dispatchers.IO) {
                    repository.getReminderById(reminderId)
                }
                // Guard against duplicate opening from stale notifications
                if (reminder == null || !reminder.isActive || (
                        reminder.lastAction in listOf("DONE", "SKIPPED", "MISSED") &&
                            reminder.lastActionTime != null &&
                            isSameDay(reminder.lastActionTime!!, System.currentTimeMillis())
                        )
                ) {
                    dismissNotification(reminderId)
                    finish()
                    return@launch
                }

                val children = withContext(Dispatchers.IO) {
                    repository.getChildrenReminders(reminderId)
                }
                nextStepPreview = children.firstOrNull { it.isActive }?.let { child ->
                    "${child.name} (${child.offsetMinutes}m after)"
                }
            } else if (!isTestAlert) {
                nextStepPreview = "Follow-Up Step (30m after)"
            }

            val themeMode = repository.getThemeMode()
            val textSize = repository.getPrefString("text_size", "Large")
            val snoozeDuration = repository.getPrefInt("snooze_duration", 10)
            val escalationMinutes = repository.getPrefInt("escalation_delay", 5)
            val ttsEnabled = repository.getPrefBoolean("tts_enabled", true)
            val ttsSlow = repository.getPrefBoolean("tts_slow_speed", true)
            val careCircleConnected = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)

            startAlarmRingAndVibrate()

            val spokenScript = if (isTestAlert) {
                "MemoCare test alert. If you can hear this voice clearly, your reminders are ready."
            } else {
                buildSpokenMessage(reminderName, reminderNotes)
            }
            if (ttsEnabled) {
                ttsSpeaker?.speak(spokenScript, slowAndClear = ttsSlow)
            }

            if (!isPreview) {
                startEscalationTimer(
                    reminderId = reminderId,
                    reminderName = reminderName,
                    delayMinutes = escalationMinutes,
                    ttsEnabled = ttsEnabled,
                    ttsSlow = ttsSlow
                )
            }

            setContent {
                MyApplicationTheme(
                    themeMode = themeMode,
                    textSizePref = textSize,
                    forceDarkSystemBars = true
                ) {
                    var isMuted by remember { mutableStateOf(false) }
                    var showSkipSheet by remember { mutableStateOf(false) }

                    AlertTakeoverScreen(
                        isPreview = isPreview,
                        isTestAlert = isTestAlert,
                        reminderName = reminderName,
                        reminderNotes = reminderNotes,
                        reminderType = reminderType,
                        nextStepPreview = nextStepPreview,
                        snoozeMinutes = snoozeDuration,
                        isMuted = isMuted,
                        onToggleMute = {
                            isMuted = !isMuted
                            if (isMuted) stopAudioAndVibration() else startAlarmRingAndVibrate()
                        },
                        onReplayVoice = {
                            ttsSpeaker?.speak(spokenScript, slowAndClear = ttsSlow)
                        },
                        onDone = {
                            if (isTestAlert) {
                                AlarmReadinessChecker.markTestAlertPassed(applicationContext)
                                val readiness = AlarmReadinessChecker.check(applicationContext)
                                MemoCareAnalytics.trackTestAlertPassed(
                                    context = applicationContext,
                                    permissionsComplete = readiness.allRecommendedReady
                                )
                            }
                            commitAction(isPreview, reminderId, "DONE", "")
                        },
                        onSnooze = {
                            commitAction(isPreview, reminderId, "SNOOZED", "")
                        },
                        onRequestSkip = {
                            stopAudioAndVibration()
                            isMuted = true
                            showSkipSheet = true
                        }
                    )

                    if (showSkipSheet) {
                        SkipReasonDialog(
                            reminderName = reminderName,
                            careCircleConnected = careCircleConnected && !isPreview,
                            onConfirmSkip = { reason ->
                                showSkipSheet = false
                                commitAction(isPreview, reminderId, "SKIPPED", reason)
                            },
                            onDismiss = { showSkipSheet = false }
                        )
                    }
                }
            }
        }
    }

    private fun buildSpokenMessage(name: String, notes: String): String {
        val cleanNotes = notes.trim()
        return if (cleanNotes.isNotEmpty()) {
            "Reminder: Time for $name. $cleanNotes"
        } else {
            "Reminder: Time for $name."
        }
    }

    private fun startEscalationTimer(
        reminderId: Int,
        reminderName: String,
        delayMinutes: Int,
        ttsEnabled: Boolean,
        ttsSlow: Boolean
    ) {
        val waitMs = delayMinutes.coerceIn(1, 30) * 60_000L
        escalationJob?.cancel()
        escalationJob = lifecycleScope.launch {
            delay(waitMs)
            if (actionCommitted.get()) return@launch
            if (ttsEnabled) {
                ttsSpeaker?.speak(
                    "Gentle reminder: $reminderName is still waiting for your response.",
                    slowAndClear = ttsSlow
                )
            }
            delay(waitMs)
            if (actionCommitted.compareAndSet(false, true)) {
                stopAudioAndVibration()
                dismissNotification(reminderId)
                withContext(Dispatchers.IO) {
                    repository.confirmReminder(
                        reminderId = reminderId,
                        action = "MISSED",
                        reasonNote = "No response after ${delayMinutes * 2} minutes"
                    )
                }
                finish()
            }
        }
    }

    private fun commitAction(isPreview: Boolean, reminderId: Int, action: String, reason: String) {
        if (!actionCommitted.compareAndSet(false, true)) return
        escalationJob?.cancel()
        stopAudioAndVibration()
        ttsSpeaker?.stop()

        if (isPreview) {
            finish()
            return
        }

        dismissNotification(reminderId)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                repository.confirmReminder(reminderId, action, reason)
            }
            finish()
        }
    }

    private fun dismissNotification(reminderId: Int) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(reminderId)
        } catch (_: Exception) {
        }
    }

    private fun startAlarmRingAndVibrate() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(applicationContext, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e("AlertActivity", "Alarm sound error", e)
        }

        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 500, 700, 500, 1200)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.e("AlertActivity", "Vibration error", e)
        }
    }

    private fun stopAudioAndVibration() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null
        } catch (_: Exception) {
        }
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        escalationJob?.cancel()
        stopAudioAndVibration()
        ttsSpeaker?.shutdown()
        super.onDestroy()
    }

    private fun isSameDay(t1: Long, t2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }
}

@Composable
internal fun AlertTakeoverScreen(
    isPreview: Boolean,
    isTestAlert: Boolean,
    reminderName: String,
    reminderNotes: String,
    reminderType: String,
    nextStepPreview: String?,
    snoozeMinutes: Int,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onReplayVoice: () -> Unit,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onRequestSkip: () -> Unit,
    clockTextOverride: String? = null
) {
    val currentTimeText = remember(clockTextOverride) {
        clockTextOverride ?: TimeFormatters.formatTimestamp12Hour(System.currentTimeMillis())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AlertDeepCanvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Controls Row: Mute Ring & Replay Voice
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = when {
                            isTestAlert -> "TEST ALERT • $currentTimeText"
                            isPreview -> "PREVIEW • $currentTimeText"
                            else -> currentTimeText
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = onToggleMute,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("alert_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.NotificationsOff,
                            contentDescription = if (isMuted) "Unmute ringtone" else "Mute ringtone"
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onReplayVoice,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("alert_speak_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = "Read reminder aloud"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // High-Contrast Alabaster Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = AlertCardAlabaster,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(DeepCalmTeal.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon(reminderType),
                            contentDescription = reminderType,
                            tint = DeepCalmTeal,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Text(
                        text = reminderType.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = DeepCalmTeal,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = reminderName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = WarmCharcoal,
                        textAlign = TextAlign.Center
                    )

                    if (reminderNotes.isNotBlank()) {
                        Text(
                            text = reminderNotes,
                            style = MaterialTheme.typography.bodyLarge,
                            color = WarmMutedInk,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (!nextStepPreview.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = WarmAmberBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = WarmCharcoal,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Up next: $nextStepPreview",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WarmCharcoal
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Primary Giant Accessible Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .testTag("alert_done_button"),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = CtaButtonDefaults.StandardPadding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertDoneEmerald,
                        contentColor = Color.White
                    )
                ) {
                    CtaButtonContent(
                        text = when {
                            isTestAlert -> "Yes, I Saw & Heard It!"
                            isPreview -> "Close Preview (Done)"
                            else -> "I've Done It"
                        },
                        leadingIcon = Icons.Rounded.CheckCircle,
                        tier = CtaTextTier.HERO,
                        iconSize = 26.dp,
                        spacing = 10.dp
                    )
                }

                if (!isTestAlert) {
                    OutlinedButton(
                        onClick = onSnooze,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("alert_snooze_button"),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = CtaButtonDefaults.StandardPadding,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White
                        )
                    ) {
                        CtaButtonContent(
                            text = "Snooze for $snoozeMinutes min",
                            leadingIcon = Icons.Rounded.Snooze,
                            tier = CtaTextTier.PRIMARY,
                            iconSize = 22.dp
                        )
                    }

                    TextButton(
                        onClick = onRequestSkip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("alert_skip_button"),
                        contentPadding = CtaButtonDefaults.CompactPadding
                    ) {
                        AutoFitCtaText(
                            text = "Skip This Time",
                            tier = CtaTextTier.COMPACT,
                            color = Color(0xFFFED7D7)
                        )
                    }
                }
            }
        }
    }
}
