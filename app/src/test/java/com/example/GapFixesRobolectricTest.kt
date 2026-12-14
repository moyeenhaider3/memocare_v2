package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.billing.BillingEntitlementState
import com.example.billing.SubscriptionTier
import com.example.firebase.CareCircle
import com.example.firebase.CareCircleConstants
import com.example.firebase.CaregiverAlertNoticeKind
import com.example.firebase.CaregiverNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Verifies the 4 product & reliability gap fixes:
 * 1. Proactive 6-hour offline-parent alerts with once-per-outage deduplication and auto-reset on sync.
 * 2. Dual-sided trial advance notices (both Caregiver notifications & Patient CareCircle status notices).
 * 3. Verified HTTPS Android App Link resolution on MainActivity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GapFixesRobolectricTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("memocare_caregiver_notified", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
    }

    @Test
    fun `offline parent alert fires at 6 hours, deduplicates per outage, and resets after fresh sync`() {
        val circle = CareCircle(
            id = "circle_mom",
            patientUid = "patient_mom",
            patientName = "Mom"
        )
        val hourMs = 60L * 60L * 1000L
        val t0 = 1_800_000_000_000L

        // 1. 5h 59m elapsed -> must NOT fire alert yet
        val underThreshold = CaregiverNotificationHelper.notifyOfflinePatientsIfNeeded(
            context = context,
            circlesWithSync = listOf(circle to t0),
            nowMillis = t0 + (6L * hourMs) - 60_000L
        )
        assertTrue(underThreshold.isEmpty())
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)

        // 2. Exactly 6h elapsed -> fires proactive offline alert once
        val atSixHours = CaregiverNotificationHelper.notifyOfflinePatientsIfNeeded(
            context = context,
            circlesWithSync = listOf(circle to t0),
            nowMillis = t0 + 6L * hourMs
        )
        assertEquals(listOf("circle_mom"), atSixHours)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        // 3. Re-checking at 7h with the same lastSyncMillis -> deduplicated (no spam)
        val repeatedSameOutage = CaregiverNotificationHelper.notifyOfflinePatientsIfNeeded(
            context = context,
            circlesWithSync = listOf(circle to t0),
            nowMillis = t0 + 7L * hourMs
        )
        assertTrue(repeatedSameOutage.isEmpty())
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        // 4. Phone syncs freshly at t1 -> clears previous outage marker
        val t1 = t0 + 8L * hourMs
        val afterSync = CaregiverNotificationHelper.notifyOfflinePatientsIfNeeded(
            context = context,
            circlesWithSync = listOf(circle to t1),
            nowMillis = t1 + 30L * 60L * 1000L
        )
        assertTrue(afterSync.isEmpty())

        // 5. A new 6h outage after t1 -> alerts fresh again
        val secondOutage = CaregiverNotificationHelper.notifyOfflinePatientsIfNeeded(
            context = context,
            circlesWithSync = listOf(circle to t1),
            nowMillis = t1 + 6L * hourMs + 5_000L
        )
        assertEquals(listOf("circle_mom"), secondOutage)
    }

    @Test
    fun `patient CareCircle computes 7-day ending-soon and paused notices per caregiver accurately`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_800_000_000_000L

        val circle = CareCircle(
            id = "circle_alice",
            patientUid = "patient_alice",
            caregiverUids = listOf("cg_gold", "cg_early_trial", "cg_7d", "cg_1d", "cg_expired", "cg_free"),
            caregiverNames = mapOf(
                "cg_gold" to "Subscribed Sam",
                "cg_early_trial" to "Early Emma",
                "cg_7d" to "Sara",
                "cg_1d" to "David",
                "cg_expired" to "Noah",
                "cg_free" to "Maya"
            ),
            caregiverAlertStatus = mapOf(
                "cg_gold" to mapOf("tier" to "gold", "trialEndsAtMillis" to 0L),
                "cg_early_trial" to mapOf("tier" to "trial", "trialEndsAtMillis" to (now + 15L * dayMs)),
                "cg_7d" to mapOf("tier" to "trial", "trialEndsAtMillis" to (now + 7L * dayMs)),
                "cg_1d" to mapOf("tier" to "trial", "trialEndsAtMillis" to (now + 12L * 60L * 60L * 1000L)),
                "cg_expired" to mapOf("tier" to "trial", "trialEndsAtMillis" to (now - 1_000L)),
                "cg_free" to mapOf("tier" to "free", "trialEndsAtMillis" to 0L)
            )
        )

        val notices = circle.caregiverAlertNotices(nowMillis = now)
        assertEquals(4, notices.size)

        val byUid = notices.associateBy { it.caregiverUid }
        assertNull(byUid["cg_gold"])
        assertNull(byUid["cg_early_trial"])

        assertEquals(CaregiverAlertNoticeKind.ENDING_SOON, byUid["cg_7d"]?.kind)
        assertEquals(7, byUid["cg_7d"]?.daysRemaining)
        assertEquals("Sara", byUid["cg_7d"]?.caregiverName)

        assertEquals(CaregiverAlertNoticeKind.ENDING_SOON, byUid["cg_1d"]?.kind)
        assertEquals(1, byUid["cg_1d"]?.daysRemaining)

        assertEquals(CaregiverAlertNoticeKind.PAUSED, byUid["cg_expired"]?.kind)
        assertEquals(0, byUid["cg_expired"]?.daysRemaining)

        assertEquals(CaregiverAlertNoticeKind.PAUSED, byUid["cg_free"]?.kind)
        assertEquals(0, byUid["cg_free"]?.daysRemaining)
    }

    @Test
    fun `caregiver trial advance notice fires 7d, 1d, and expired milestones once and skips when Gold`() {
        // 15 days left -> too early, no notice
        val earlyTrial = BillingEntitlementState(
            tier = SubscriptionTier.TRIAL,
            isSubscribed = false,
            daysRemainingInTrial = 15
        )
        assertNull(CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, earlyTrial))

        // 7 days left -> fires "7d" once, deduplicates second call
        val sevenDaysLeft = BillingEntitlementState(
            tier = SubscriptionTier.TRIAL,
            isSubscribed = false,
            daysRemainingInTrial = CareCircleConstants.TRIAL_ADVANCE_NOTICE_DAYS
        )
        assertEquals("7d", CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, sevenDaysLeft))
        assertNull(CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, sevenDaysLeft))

        // 1 day left -> fires "1d" once
        val oneDayLeft = BillingEntitlementState(
            tier = SubscriptionTier.TRIAL,
            isSubscribed = false,
            daysRemainingInTrial = 1
        )
        assertEquals("1d", CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, oneDayLeft))
        assertNull(CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, oneDayLeft))

        // Trial expired -> fires "expired" once
        val expired = BillingEntitlementState(
            tier = SubscriptionTier.FREE,
            isSubscribed = false,
            daysRemainingInTrial = 0
        )
        assertEquals("expired", CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, expired))
        assertNull(CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, expired))

        // Subscribed Gold caregiver -> never fires advance warning
        val gold = BillingEntitlementState(
            tier = SubscriptionTier.GOLD,
            isSubscribed = true,
            daysRemainingInTrial = 0
        )
        assertNull(CaregiverNotificationHelper.notifyCaregiverTrialAdvanceNoticeIfNeeded(context, gold))
    }

    @Test
    fun `MainActivity manifest intent filter resolves verified HTTPS App Link for join URL`() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://moyeenhaider3.github.io/memocare/join?code=MC4K9P")
        ).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            setPackage(context.packageName)
        }
        val matches = context.packageManager.queryIntentActivities(intent, 0)
        assertTrue(
            "MainActivity must handle https://moyeenhaider3.github.io/memocare/join App Links",
            matches.any { it.activityInfo.name.endsWith("MainActivity") }
        )
    }
}
