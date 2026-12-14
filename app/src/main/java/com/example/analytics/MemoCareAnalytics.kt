package com.example.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Strict privacy-safe analytics wrapper.
 *
 * Security & Privacy Guarantee:
 * - Only closed enum event names and strictly allowlisted non-PHI parameter keys/values are emitted.
 * - Free-text strings (medicine names, doses, notes, skip reasons, patient/caregiver names, emails, phones)
 *   are NEVER accepted or transmitted.
 */
interface AnalyticsSink {
    fun log(eventName: String, params: Map<String, Any>)
}

class FirebaseAnalyticsSink(context: Context) : AnalyticsSink {
    private val firebaseAnalytics: FirebaseAnalytics? = runCatching {
        FirebaseAnalytics.getInstance(context.applicationContext)
    }.getOrNull()

    override fun log(eventName: String, params: Map<String, Any>) {
        val fa = firebaseAnalytics ?: return
        runCatching {
            val bundle = Bundle()
            params.forEach { (k, v) ->
                when (v) {
                    is String -> bundle.putString(k, v)
                    is Long -> bundle.putLong(k, v)
                    is Int -> bundle.putLong(k, v.toLong())
                    is Boolean -> bundle.putString(k, if (v) "true" else "false")
                }
            }
            fa.logEvent(eventName, bundle)
        }.onFailure {
            Log.d("MemoCareAnalytics", "Analytics log skipped: ${it.message}")
        }
    }
}

enum class AnalyticsRole(val wireValue: String) {
    PATIENT("patient"),
    CAREGIVER("caregiver")
}

enum class ReminderCreateSource(val wireValue: String) {
    ONBOARDING("onboarding"),
    MANUAL("manual"),
    TEMPLATE("template"),
    CAREGIVER_DRAFT("caregiver_draft")
}

enum class InviteChannel(val wireValue: String) {
    WHATSAPP("whatsapp"),
    SMS("sms"),
    SHARE_SHEET("share_sheet"),
    CODE_COPY("code_copy")
}

enum class PairingDirection(val wireValue: String) {
    CAREGIVER_FIRST("caregiver_first"),
    PATIENT_FIRST("patient_first")
}

enum class SubscriptionEventType(val wireValue: String) {
    TRIAL_STARTED("trial_started"),
    SUBSCRIPTION_ACTIVE("subscription_active")
}

object MemoCareAnalytics {
    private const val PREFS_NAME = "memocare_analytics_prefs"
    private const val KEY_INSTALL_TS = "install_timestamp_ms"
    private const val KEY_FIRST_OPEN_LOGGED = "ev_first_open"
    private const val KEY_FIRST_REMINDER_LOGGED = "ev_first_reminder"
    private const val KEY_TEST_ALERT_LOGGED = "ev_test_alert"
    private const val KEY_DAY14_LOGGED = "ev_day14"
    private const val KEY_FIRST_COMPLETION_SEEN_PREFIX = "ev_first_done_"

    const val EVENT_APP_INSTALL = "mc_app_install"
    const val EVENT_ROLE_CHOSEN = "mc_role_chosen"
    const val EVENT_FIRST_REMINDER = "mc_first_reminder_created"
    const val EVENT_TEST_ALERT_PASSED = "mc_test_alert_passed"
    const val EVENT_INVITE_SENT = "mc_invite_sent"
    const val EVENT_PAIRING_DONE = "mc_pairing_done"
    const val EVENT_FIRST_COMPLETION_SEEN = "mc_first_completion_seen"
    const val EVENT_DAY_14_RETENTION = "mc_day_14_retention"
    const val EVENT_SUBSCRIPTION = "mc_subscription"

    private val ALLOWED_PARAM_KEYS = setOf(
        "role",
        "via_invite",
        "source",
        "permissions_complete",
        "channel",
        "direction",
        "days_since_install",
        "sub_event",
        "plan"
    )

    @Volatile
    private var customSinkForTests: AnalyticsSink? = null

    fun setSinkForTesting(sink: AnalyticsSink?) {
        customSinkForTests = sink
    }

    private fun sink(context: Context): AnalyticsSink {
        return customSinkForTests ?: FirebaseAnalyticsSink(context)
    }

    private fun emitSanitized(context: Context, eventName: String, rawParams: Map<String, Any>) {
        val safeParams = rawParams.filterKeys { it in ALLOWED_PARAM_KEYS }
        sink(context).log(eventName, safeParams)
    }

    /**
     * Tracks first install open once and evaluates Day-14 retention on subsequent app opens.
     */
    fun trackAppOpenAndRetention(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var installTs = prefs.getLong(KEY_INSTALL_TS, 0L)
        if (installTs <= 0L) {
            installTs = nowMillis
            prefs.edit().putLong(KEY_INSTALL_TS, installTs).apply()
        }

        if (!prefs.getBoolean(KEY_FIRST_OPEN_LOGGED, false)) {
            prefs.edit().putBoolean(KEY_FIRST_OPEN_LOGGED, true).apply()
            emitSanitized(context, EVENT_APP_INSTALL, emptyMap())
        }

        val elapsedDays = ((nowMillis - installTs).coerceAtLeast(0L)) / (24L * 60L * 60L * 1000L)
        if (elapsedDays >= 14L && !prefs.getBoolean(KEY_DAY14_LOGGED, false)) {
            prefs.edit().putBoolean(KEY_DAY14_LOGGED, true).apply()
            emitSanitized(
                context,
                EVENT_DAY_14_RETENTION,
                mapOf("days_since_install" to elapsedDays.coerceAtMost(3650L))
            )
        }
    }

    fun trackRoleChosen(context: Context, role: AnalyticsRole, viaInvite: Boolean = false) {
        emitSanitized(
            context,
            EVENT_ROLE_CHOSEN,
            mapOf(
                "role" to role.wireValue,
                "via_invite" to viaInvite
            )
        )
    }

    fun trackFirstReminderCreated(context: Context, source: ReminderCreateSource) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_FIRST_REMINDER_LOGGED, false)) return
        prefs.edit().putBoolean(KEY_FIRST_REMINDER_LOGGED, true).apply()
        emitSanitized(
            context,
            EVENT_FIRST_REMINDER,
            mapOf("source" to source.wireValue)
        )
    }

    fun trackTestAlertPassed(context: Context, permissionsComplete: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_TEST_ALERT_LOGGED, false)) return
        prefs.edit().putBoolean(KEY_TEST_ALERT_LOGGED, true).apply()
        emitSanitized(
            context,
            EVENT_TEST_ALERT_PASSED,
            mapOf("permissions_complete" to permissionsComplete)
        )
    }

    fun trackInviteSent(context: Context, channel: InviteChannel, direction: PairingDirection) {
        emitSanitized(
            context,
            EVENT_INVITE_SENT,
            mapOf(
                "channel" to channel.wireValue,
                "direction" to direction.wireValue
            )
        )
    }

    fun trackPairingDone(context: Context, direction: PairingDirection) {
        emitSanitized(
            context,
            EVENT_PAIRING_DONE,
            mapOf("direction" to direction.wireValue)
        )
    }

    /**
     * Tracks once per paired circle (using a hashed key, never transmitting UID or patient name)
     * when the caregiver sees the patient's first completed reminder.
     */
    fun trackFirstCompletionSeen(context: Context, circleHashKey: String) {
        if (circleHashKey.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = KEY_FIRST_COMPLETION_SEEN_PREFIX + circleHashKey.hashCode()
        if (prefs.getBoolean(key, false)) return
        prefs.edit().putBoolean(key, true).apply()
        emitSanitized(context, EVENT_FIRST_COMPLETION_SEEN, emptyMap())
    }

    fun trackSubscription(context: Context, type: SubscriptionEventType, plan: String = "monthly_gold") {
        val safePlan = if (plan in setOf("monthly_gold", "annual_gold", "free_trial")) plan else "monthly_gold"
        emitSanitized(
            context,
            EVENT_SUBSCRIPTION,
            mapOf(
                "sub_event" to type.wireValue,
                "plan" to safePlan
            )
        )
    }
}
