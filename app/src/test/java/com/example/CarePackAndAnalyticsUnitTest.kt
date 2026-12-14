package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.AnalyticsRole
import com.example.analytics.AnalyticsSink
import com.example.analytics.InviteChannel
import com.example.analytics.MemoCareAnalytics
import com.example.analytics.PairingDirection
import com.example.analytics.ReminderCreateSource
import com.example.analytics.SubscriptionEventType
import com.example.ui.components.SafeRoutineTemplates
import com.example.util.InviteLinkHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies:
 * 1. Prescription-safe routine templates contain zero hardcoded drug names, doses, or medical timings.
 * 2. Privacy-safe analytics tracks all 9 lifecycle events + Day-14 retention with strict non-PHI allowlist.
 * 3. Caregiver invite links (Play Store referrer + memocare:// deep link + 6-char code) build & parse cleanly.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CarePackAndAnalyticsUnitTest {

    private lateinit var context: Context
    private val capturedEvents = mutableListOf<Pair<String, Map<String, Any>>>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("memocare_analytics_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("memocare_invite_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        capturedEvents.clear()
        MemoCareAnalytics.setSinkForTesting(object : AnalyticsSink {
            override fun log(eventName: String, params: Map<String, Any>) {
                capturedEvents.add(eventName to params)
            }
        })
    }

    @After
    fun tearDown() {
        MemoCareAnalytics.setSinkForTesting(null)
    }

    @Test
    fun `SafeRoutineTemplates contains zero preset drug names doses or unconfirmed medical steps`() {
        val forbiddenTerms = listOf(
            "metformin", "insulin", "thyroid", "levothyroxine",
            "bp pill", "multivitamin", "500mg", "mg", "mcg", "units"
        )

        assertTrue(SafeRoutineTemplates.all.isNotEmpty())
        for (template in SafeRoutineTemplates.all) {
            val allText = buildString {
                append(template.title).append(' ')
                append(template.subtitle).append(' ')
                template.slots.forEach { slot ->
                    append(slot.slotLabel).append(' ')
                    append(slot.defaultName).append(' ')
                    append(slot.placeholder).append(' ')
                    append(slot.defaultNotes).append(' ')
                }
            }.lowercase()

            for (term in forbiddenTerms) {
                assertFalse(
                    "Template '${template.id}' must not contain preset medical term '$term'",
                    allText.contains(term)
                )
            }

            if (template.category == "Medical") {
                assertTrue(
                    "Medical template '${template.id}' must require prescription confirmation",
                    template.requiresPrescriptionConfirmation
                )
                for (slot in template.slots) {
                    assertTrue(
                        "Medical slot '${slot.slotLabel}' must leave defaultName blank for user entry",
                        slot.defaultName.isBlank()
                    )
                }
            }
        }
    }

    @Test
    fun `MemoCareAnalytics tracks all 9 funnel events plus Day-14 retention with zero PHI`() {
        val day0 = 1_700_000_000_000L
        val day13 = day0 + 13L * 24L * 60L * 60L * 1000L
        val day14 = day0 + 14L * 24L * 60L * 60L * 1000L

        // 1. Install
        MemoCareAnalytics.trackAppOpenAndRetention(context, nowMillis = day0)
        // Re-opening on Day 13 should NOT re-log install and should NOT log Day 14 yet
        MemoCareAnalytics.trackAppOpenAndRetention(context, nowMillis = day13)
        assertEquals(listOf(MemoCareAnalytics.EVENT_APP_INSTALL), capturedEvents.map { it.first })

        // 2–8. Core funnel events
        MemoCareAnalytics.trackRoleChosen(context, AnalyticsRole.CAREGIVER, viaInvite = false)
        MemoCareAnalytics.trackFirstReminderCreated(context, ReminderCreateSource.CAREGIVER_DRAFT)
        // Duplicate first-reminder call must be ignored
        MemoCareAnalytics.trackFirstReminderCreated(context, ReminderCreateSource.MANUAL)
        MemoCareAnalytics.trackTestAlertPassed(context, permissionsComplete = true)
        MemoCareAnalytics.trackInviteSent(context, InviteChannel.WHATSAPP, PairingDirection.CAREGIVER_FIRST)
        MemoCareAnalytics.trackPairingDone(context, PairingDirection.CAREGIVER_FIRST)
        MemoCareAnalytics.trackFirstCompletionSeen(context, circleHashKey = "patient_uid_alice_123")
        MemoCareAnalytics.trackFirstCompletionSeen(context, circleHashKey = "patient_uid_alice_123") // deduped
        MemoCareAnalytics.trackSubscription(context, SubscriptionEventType.TRIAL_STARTED, plan = "free_trial")

        // 9. Day-14 retention
        MemoCareAnalytics.trackAppOpenAndRetention(context, nowMillis = day14)
        MemoCareAnalytics.trackAppOpenAndRetention(context, nowMillis = day14 + 60_000L) // deduped

        val names = capturedEvents.map { it.first }
        assertEquals(
            listOf(
                MemoCareAnalytics.EVENT_APP_INSTALL,
                MemoCareAnalytics.EVENT_ROLE_CHOSEN,
                MemoCareAnalytics.EVENT_FIRST_REMINDER,
                MemoCareAnalytics.EVENT_TEST_ALERT_PASSED,
                MemoCareAnalytics.EVENT_INVITE_SENT,
                MemoCareAnalytics.EVENT_PAIRING_DONE,
                MemoCareAnalytics.EVENT_FIRST_COMPLETION_SEEN,
                MemoCareAnalytics.EVENT_SUBSCRIPTION,
                MemoCareAnalytics.EVENT_DAY_14_RETENTION
            ),
            names
        )

        // Verify strict non-PHI guarantee: no patient UID, medicine names, doses, or disallowed keys
        val allowedKeys = setOf(
            "role", "via_invite", "source", "permissions_complete",
            "channel", "direction", "days_since_install", "sub_event", "plan"
        )
        for ((eventName, params) in capturedEvents) {
            for ((key, value) in params) {
                assertTrue("Disallowed analytics key '$key' in $eventName", key in allowedKeys)
                assertFalse(
                    "Raw UID must never appear in analytics params",
                    value.toString().contains("alice", ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun `InviteLinkHelper generates tappable HTTPS App Link and parses HTTPS, Play referrer, and memocare fallback`() {
        val code = "mc4k9p"
        val appLink = InviteLinkHelper.buildAppLinkInviteUrl(code)
        val playUrl = InviteLinkHelper.buildPlayStoreInviteUrl(code)
        val deepLink = InviteLinkHelper.buildDeepLinkUrl(code)

        assertEquals("https://moyeenhaider3.github.io/memocare/join?code=MC4K9P", appLink)
        assertTrue(playUrl.contains("io.github.moyeenhaider3.memocare"))
        assertTrue(playUrl.contains("referrer=invite_code%3DMC4K9P"))
        assertEquals("memocare://join?code=MC4K9P", deepLink)

        val appLinkIntent = Intent(Intent.ACTION_VIEW, Uri.parse(appLink))
        val deepLinkIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink))
        assertEquals("MC4K9P", InviteLinkHelper.extractInviteCodeFromIntent(appLinkIntent))
        assertEquals("MC4K9P", InviteLinkHelper.extractInviteCodeFromIntent(deepLinkIntent))
        assertEquals("MC4K9P", InviteLinkHelper.extractInviteCodeFromReferrerString("invite_code=mc4k9p&utm_source=wa"))
        assertNull(InviteLinkHelper.extractInviteCodeFromReferrerString("utm_source=organic"))

        val caregiverMessage = InviteLinkHelper.buildCaregiverInviteMessage(
            caregiverName = "Sara",
            patientName = "Mom",
            code = code,
            draftCount = 2
        )
        assertTrue(caregiverMessage.contains(appLink))
        assertFalse(
            "Shared WhatsApp/SMS invite should not expose raw memocare:// scheme",
            caregiverMessage.contains("memocare://")
        )
        assertTrue(caregiverMessage.contains("MC4K9P"))
        assertTrue(caregiverMessage.contains("72 hours"))
        assertTrue(caregiverMessage.contains("approve", ignoreCase = true))

        val patientMessage = InviteLinkHelper.buildPatientInviteMessage(
            patientName = "Mom",
            code = code
        )
        assertTrue(patientMessage.contains(appLink))
        assertFalse(patientMessage.contains("memocare://"))
        assertTrue(patientMessage.contains("MC4K9P"))
    }
}
