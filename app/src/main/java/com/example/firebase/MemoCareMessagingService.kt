package com.example.firebase

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Handles Firebase Cloud Messaging (FCM) push tokens and instant Caregiver push notifications.
 * Falls back gracefully to CaregiverAlertWorker polling when Cloud Functions are not deployed.
 */
class MemoCareMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        serviceScope.launch {
            runCatching {
                val repo = CareCircleFirestoreRepository(applicationContext)
                if (repo.currentUserIdOrNull() != null) {
                    repo.registerFcmToken(token)
                }
            }.onFailure {
                Log.w(TAG, "Deferred FCM token sync: ${it.message}")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val eventType = data["eventType"].orEmpty()
        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title
            ?: "MemoCare Family Update"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.body
            ?: "Open MemoCare to view the latest Care Circle update."
        val openAlerts = eventType in setOf("SKIPPED", "MISSED")
        if (eventType == "PATIENT_OFFLINE") {
            val circleId = data["circleId"].orEmpty()
            val syncMs = data["lastSyncMillis"]?.toLongOrNull() ?: 0L
            CaregiverNotificationHelper.markOfflineAlertNotified(applicationContext, circleId, syncMs)
        }

        postPushNotification(
            context = applicationContext,
            title = title,
            body = body,
            openAlerts = openAlerts,
            notificationId = (data["eventId"]?.hashCode() ?: System.currentTimeMillis().toInt())
        )
    }

    companion object {
        private const val TAG = "MemoCareMessaging"
        private const val CHANNEL_ID = "memocare_caregiver_push_v1"

        suspend fun syncCurrentToken(context: Context, repo: CareCircleFirestoreRepository) {
            if (repo.currentUserIdOrNull() == null) return
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                if (token.isNotBlank()) {
                    repo.registerFcmToken(token)
                }
            }.onFailure {
                Log.d(TAG, "FCM token fetch skipped: ${it.message}")
            }
        }

        suspend fun clearCurrentToken(context: Context, repo: CareCircleFirestoreRepository) {
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                if (token.isNotBlank()) {
                    repo.removeFcmToken(token)
                }
            }
        }

        fun postPushNotification(
            context: Context,
            title: String,
            body: String,
            openAlerts: Boolean,
            notificationId: Int
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Family Caregiver Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Instant push notifications for skipped/missed reminders and family pairing."
                }
                nm.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_caregiver_alerts", openAlerts)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching { nm.notify(notificationId, notification) }
        }
    }
}
