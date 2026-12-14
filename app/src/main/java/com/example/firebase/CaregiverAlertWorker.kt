package com.example.firebase

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.billing.BillingEntitlementState
import com.example.billing.BillingManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

object CaregiverNotificationHelper {
    const val CHANNEL_ID = "memocare_caregiver_alerts_channel"
    private const val PREFS_NAME = "memocare_caregiver_notified"
    private const val KEY_NOTIFIED_IDS = "notified_alert_ids"
    private const val KEY_OFFLINE_PREFIX = "offline_alerted_sync_"
    private const val KEY_TRIAL_MILESTONE_PREFIX = "trial_notice_sent_"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Care Circle Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when a loved one skips/misses a reminder or their phone goes offline"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun notifyNewUnreadAlerts(context: Context, unreadAlerts: List<CaregiverAlert>) {
        if (unreadAlerts.isEmpty()) return
        ensureChannel(context)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val freshAlerts = unreadAlerts.filter { it.id.isNotBlank() && it.id !in alreadyNotified }
        if (freshAlerts.isEmpty()) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_caregiver_alerts", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            9021,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        freshAlerts.take(3).forEachIndexed { idx, alert ->
            val patient = alert.patientName.ifBlank { "Your loved one" }
            val actionWord = if (alert.alertType == CareCircleConstants.ALERT_MISSED) "missed" else "skipped"
            val title = "$patient $actionWord ${alert.reminderTitle}"
            val body = if (alert.skipReason.isNotBlank()) {
                "Reason: ${alert.skipReason}. Tap to check in."
            } else {
                "Tap to open Care Circle and check in."
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()

            nm.notify(8100 + alert.id.hashCode().and(0x0FFF) + idx, notification)
            alreadyNotified.add(alert.id)
        }

        // Keep set bounded to latest 120 IDs
        val bounded = alreadyNotified.toList().takeLast(120).toSet()
        prefs.edit().putStringSet(KEY_NOTIFIED_IDS, bounded).apply()
    }

    /**
     * Proactively notifies the caregiver when any connected parent's phone hasn't synced for
     * at least [CareCircleConstants.OFFLINE_ALERT_THRESHOLD_MILLIS] (6 hours).
     * Deduplicates once per offline outage (per circleId + lastSyncMillis) and resets when sync resumes.
     *
     * @return list of circle IDs for which a fresh offline notification was fired.
     */
    fun notifyOfflinePatientsIfNeeded(
        context: Context,
        circlesWithSync: List<Pair<CareCircle, Long?>>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        if (circlesWithSync.isEmpty()) return emptyList()
        ensureChannel(context)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alertedCircleIds = mutableListOf<String>()

        for ((circle, lastSyncMillis) in circlesWithSync) {
            val circleId = circle.id.ifBlank { circle.patientUid }
            if (circleId.isBlank() || lastSyncMillis == null || lastSyncMillis <= 0L) continue

            val elapsedMs = (nowMillis - lastSyncMillis).coerceAtLeast(0L)
            val key = KEY_OFFLINE_PREFIX + circleId

            if (elapsedMs < CareCircleConstants.OFFLINE_ALERT_THRESHOLD_MILLIS) {
                // Phone is syncing again — clear previous outage marker so future outages alert fresh
                if (prefs.contains(key)) {
                    prefs.edit().remove(key).apply()
                }
                continue
            }

            val lastAlertedSync = prefs.getLong(key, -1L)
            if (lastAlertedSync == lastSyncMillis) {
                // Already alerted caregiver for this specific offline episode
                continue
            }

            val patientName = circle.patientName.ifBlank { "Your loved one" }
            val hoursAgo = (elapsedMs / (60L * 60L * 1000L)).coerceAtLeast(6L)
            val title = "$patientName's phone hasn't synced"
            val body = "No sync for ${hoursAgo}h. Their phone may be offline, turned off, or out of battery. Tap to check in or call."

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_caregiver_alerts", false)
            }
            val pi = PendingIntent.getActivity(
                context,
                9400 + circleId.hashCode().and(0x03FF),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()

            nm.notify(8700 + circleId.hashCode().and(0x03FF), notification)
            prefs.edit().putLong(key, lastSyncMillis).apply()
            alertedCircleIds.add(circleId)
        }

        return alertedCircleIds
    }

    fun markOfflineAlertNotified(context: Context, circleId: String, syncMillis: Long) {
        if (circleId.isBlank() || syncMillis <= 0L) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_OFFLINE_PREFIX + circleId, syncMillis).apply()
    }

    /**
     * Sends clear, non-spammy advance notices to the Caregiver before automatic missed-dose
     * and offline-parent alerts pause at the end of the 30-day free trial.
     *
     * @return milestone key ("7d", "1d", or "expired") if a fresh notification was posted, else null.
     */
    fun notifyCaregiverTrialAdvanceNoticeIfNeeded(
        context: Context,
        entitlement: BillingEntitlementState
    ): String? {
        if (entitlement.isSubscribed) return null
        val milestone = when {
            entitlement.isTrialExpired -> "expired"
            entitlement.daysRemainingInTrial == 1 -> "1d"
            entitlement.daysRemainingInTrial in 2..CareCircleConstants.TRIAL_ADVANCE_NOTICE_DAYS -> "7d"
            else -> return null
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = KEY_TRIAL_MILESTONE_PREFIX + milestone
        if (prefs.getBoolean(key, false)) return null

        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val (title, body) = when (milestone) {
            "7d" -> "MemoCare trial ends in ${entitlement.daysRemainingInTrial} days" to
                "Automatic missed-dose & 6h offline-phone alerts will pause after your trial unless you upgrade (${entitlement.localizedRecurringPrice}). View-only check-in, Doctor PDFs, and your loved one's alarms stay free forever."
            "1d" -> "Final day of MemoCare free trial" to
                "Automatic missed-dose & offline-phone alerts pause tomorrow unless you upgrade. Your loved one's reminders and alarms will keep ringing normally for free."
            else -> "Caregiver missed-dose alerts are paused" to
                "Your 30-day trial ended. You still have free view-only status, calling, and Doctor PDFs — and your loved one's alarms never stop. Upgrade to MemoCare Gold anytime to resume alerts."
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_caregiver_alerts", false)
        }
        val pi = PendingIntent.getActivity(
            context,
            9601,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(8900 + milestone.hashCode().and(0x00FF), notification)
        prefs.edit().putBoolean(key, true).apply()
        return milestone
    }
}

class CaregiverAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return Result.success()
        if (currentUser.isAnonymous) return Result.success()

        return try {
            val entitlement = BillingManager.getInstance(applicationContext).entitlement.value
            CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(
                applicationContext,
                entitlement
            )

            // Post-trial Free Caregivers keep view-only status in the app; automatic alerts pause cleanly
            if (!entitlement.hasCloudGoldAccess) {
                return Result.success()
            }

            val repo = CareCircleFirestoreRepository(applicationContext)
            val unread = repo.fetchUnreadAlertsForCaregiver().getOrElse { emptyList() }
            if (unread.isNotEmpty()) {
                CaregiverNotificationHelper.notifyNewUnreadAlerts(applicationContext, unread)
            }

            val circlesWithSync = repo.fetchCaregiverCirclesWithSyncTimestamps().getOrElse { emptyList() }
            if (circlesWithSync.isNotEmpty()) {
                CaregiverNotificationHelper.notifyOfflinePatientsIfNeeded(applicationContext, circlesWithSync)
            }

            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "CaregiverAlertWorker check failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "CaregiverAlertWorker"
        private const val UNIQUE_WORK_NAME = "memocare_caregiver_alert_poll"

        fun schedulePeriodicChecks(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<CaregiverAlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelPeriodicChecks(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
