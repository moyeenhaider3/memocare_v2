package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.example.firebase.CareCircleConstants
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.URLEncoder
import kotlin.coroutines.resume

object InviteLinkHelper {
    private const val TAG = "InviteLinkHelper"
    private const val PACKAGE_NAME = "io.github.moyeenhaider3.memocare"
    private const val PREFS_NAME = "memocare_invite_prefs"
    private const val KEY_PENDING_CODE = "pending_invite_code"
    private const val KEY_REFERRER_CHECKED = "install_referrer_checked"

    fun buildPlayStoreInviteUrl(code: String): String {
        val clean = CareCircleConstants.normalizeInviteCode(code)
        val encodedReferrer = URLEncoder.encode("invite_code=$clean", "UTF-8")
        return "https://play.google.com/store/apps/details?id=$PACKAGE_NAME&referrer=$encodedReferrer"
    }

    fun buildDeepLinkUrl(code: String): String {
        val clean = CareCircleConstants.normalizeInviteCode(code)
        return "memocare://join?code=$clean"
    }

    fun buildCaregiverInviteMessage(
        caregiverName: String,
        patientName: String,
        code: String,
        draftCount: Int
    ): String {
        val cleanCode = CareCircleConstants.normalizeInviteCode(code)
        val playUrl = buildPlayStoreInviteUrl(cleanCode)
        val deepLink = buildDeepLinkUrl(cleanCode)
        val sender = caregiverName.ifBlank { "Your family member" }
        val greeting = if (patientName.isNotBlank()) "Hi $patientName," else "Hi,"
        val draftNote = if (draftCount > 0) {
            "I drafted $draftCount reminder${if (draftCount == 1) "" else "s"} for you to review and approve."
        } else {
            "I set up a Care Circle so we can stay in sync on daily reminders."
        }
        return buildString {
            appendLine(greeting)
            appendLine("$sender invited you to MemoCare. $draftNote")
            appendLine()
            appendLine("1) Install MemoCare from Google Play:")
            appendLine(playUrl)
            appendLine()
            appendLine("2) Already installed? Tap to open directly:")
            appendLine(deepLink)
            appendLine()
            appendLine("Or enter this 6-character code inside MemoCare: $cleanCode")
            append("(Code expires in 72 hours. Nothing is shared until you approve.)")
        }
    }

    fun buildPatientInviteMessage(patientName: String, code: String): String {
        val cleanCode = CareCircleConstants.normalizeInviteCode(code)
        val playUrl = buildPlayStoreInviteUrl(cleanCode)
        val deepLink = buildDeepLinkUrl(cleanCode)
        val sender = patientName.ifBlank { "Your loved one" }
        return buildString {
            appendLine("$sender invited you to join their MemoCare Care Circle as a Caregiver.")
            appendLine()
            appendLine("Install MemoCare:")
            appendLine(playUrl)
            appendLine()
            appendLine("Already installed? Tap:")
            appendLine(deepLink)
            appendLine()
            appendLine("Or enter 6-character code: $cleanCode")
            append("(Expires in 72 hours. Access starts after approval.)")
        }
    }

    fun shareViaWhatsApp(context: Context, message: String): Boolean {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(waIntent)
            true
        }.getOrElse {
            shareGeneric(context, message, "Share MemoCare Invite")
            false
        }
    }

    fun shareViaSms(context: Context, message: String): Boolean {
        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:")
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(smsIntent)
            true
        }.getOrElse {
            shareGeneric(context, message, "Share MemoCare Invite")
            false
        }
    }

    fun shareGeneric(context: Context, message: String, chooserTitle: String = "Share Invite") {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    /**
     * Extracts a valid 6-char invite code from `memocare://join?code=XXXXXX` or `https://.../join?code=XXXXXX`.
     */
    fun extractInviteCodeFromIntent(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        val fromQuery = uri.getQueryParameter("code")
            ?: uri.getQueryParameter("invite_code")
            ?: uri.lastPathSegment?.takeIf { it.length == 6 }
        val normalized = fromQuery?.let { CareCircleConstants.normalizeInviteCode(it) }
        return normalized?.takeIf { CareCircleConstants.isValidInviteCode(it) }
    }

    fun extractInviteCodeFromReferrerString(referrer: String?): String? {
        if (referrer.isNullOrBlank()) return null
        val parsedUri = Uri.parse("https://memocare.local/?$referrer")
        val raw = parsedUri.getQueryParameter("invite_code")
            ?: parsedUri.getQueryParameter("code")
        val normalized = raw?.let { CareCircleConstants.normalizeInviteCode(it) }
        return normalized?.takeIf { CareCircleConstants.isValidInviteCode(it) }
    }

    fun savePendingInviteCode(context: Context, code: String) {
        val clean = CareCircleConstants.normalizeInviteCode(code)
        if (!CareCircleConstants.isValidInviteCode(clean)) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_CODE, clean)
            .apply()
    }

    fun getPendingInviteCode(context: Context): String? {
        val code = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PENDING_CODE, null)
        return code?.takeIf { CareCircleConstants.isValidInviteCode(it) }
    }

    fun clearPendingInviteCode(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_CODE)
            .apply()
    }

    /**
     * One-time query to Google Play Install Referrer to capture caregiver invite codes on first install.
     */
    suspend fun fetchInstallReferrerInviteCodeOnce(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_REFERRER_CHECKED, false)) {
            return getPendingInviteCode(context)
        }
        val detected = runCatching {
            suspendCancellableCoroutine<String?> { cont ->
                val client = InstallReferrerClient.newBuilder(context.applicationContext).build()
                client.startConnection(object : InstallReferrerStateListener {
                    override fun onInstallReferrerSetupFinished(responseCode: Int) {
                        val code = if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                            runCatching {
                                extractInviteCodeFromReferrerString(client.installReferrer?.installReferrer)
                            }.getOrNull()
                        } else {
                            null
                        }
                        runCatching { client.endConnection() }
                        if (cont.isActive) cont.resume(code)
                    }

                    override fun onInstallReferrerServiceDisconnected() {
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        }.onFailure {
            Log.d(TAG, "Install referrer unavailable: ${it.message}")
        }.getOrNull()

        prefs.edit().putBoolean(KEY_REFERRER_CHECKED, true).apply()
        if (!detected.isNullOrBlank()) {
            savePendingInviteCode(context, detected)
        }
        return detected ?: getPendingInviteCode(context)
    }
}
