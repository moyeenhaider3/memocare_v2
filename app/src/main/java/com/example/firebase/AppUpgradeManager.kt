package com.example.firebase

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Remote app upgrade configuration stored in Firestore at `/app_config/android`.
 */
data class AppUpgradeConfig(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val minSupportedVersionCode: Int = 0,
    val isMajorUpgrade: Boolean = false,
    val title: String = "Update Available",
    val description: String = "A newer version of MemoCare is available on Google Play.",
    val playStoreUrl: String = DEFAULT_PLAY_STORE_URL,
    val ctaText: String = "Update Now",
    val laterText: String = "Later"
) {
    val isForceUpgrade: Boolean
        get() = isMajorUpgrade || (minSupportedVersionCode > 0 && BuildConfig.VERSION_CODE < minSupportedVersionCode)

    val shouldPromptUpgrade: Boolean
        get() = latestVersionCode > BuildConfig.VERSION_CODE ||
            (minSupportedVersionCode > 0 && BuildConfig.VERSION_CODE < minSupportedVersionCode)

    companion object {
        const val DEFAULT_PLAY_STORE_URL =
            "https://play.google.com/store/apps/details?id=io.github.moyeenhaider3.memocare"

        fun fromMap(map: Map<String, Any?>): AppUpgradeConfig {
            val latestCode = (map["latestVersionCode"] as? Number)?.toInt() ?: 0
            val minCode = (map["minSupportedVersionCode"] as? Number)?.toInt() ?: 0
            val latestName = (map["latestVersionName"] as? String).orEmpty().trim()
            val major = (map["isMajorUpgrade"] as? Boolean) ?: false
            val title = (map["title"] as? String)?.trim().orEmpty()
                .ifBlank { if (major || (minCode > 0 && BuildConfig.VERSION_CODE < minCode)) "Major Update Required" else "Update Available" }
            val description = (map["description"] as? String)?.trim().orEmpty()
                .ifBlank { "A newer version of MemoCare is available with improvements and fixes." }
            val url = (map["playStoreUrl"] as? String)?.trim().orEmpty()
                .ifBlank { DEFAULT_PLAY_STORE_URL }
            val cta = (map["ctaText"] as? String)?.trim().orEmpty().ifBlank { "Update Now" }
            val later = (map["laterText"] as? String)?.trim().orEmpty().ifBlank { "Later" }

            return AppUpgradeConfig(
                latestVersionCode = latestCode,
                latestVersionName = latestName,
                minSupportedVersionCode = minCode,
                isMajorUpgrade = major,
                title = title,
                description = description,
                playStoreUrl = url,
                ctaText = cta,
                laterText = later
            )
        }
    }
}

object AppUpgradeManager {
    private const val TAG = "AppUpgradeManager"
    private const val COLLECTION = "app_config"
    private const val DOCUMENT = "android"

    suspend fun fetchUpgradeConfig(context: Context): AppUpgradeConfig? {
        return try {
            val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            val snap = db.collection(COLLECTION).document(DOCUMENT).get().await()
            if (!snap.exists()) return null
            val data = snap.data ?: return null
            val config = AppUpgradeConfig.fromMap(data)
            if (config.shouldPromptUpgrade) config else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "App upgrade check skipped: ${e.message}")
            null
        }
    }

    fun openPlayStore(context: Context, fallbackUrl: String = AppUpgradeConfig.DEFAULT_PLAY_STORE_URL) {
        val packageName = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(marketIntent)
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(webIntent) }
        }
    }
}

@Composable
fun AppUpgradeDialog(
    config: AppUpgradeConfig,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isForce = config.isForceUpgrade

    AlertDialog(
        onDismissRequest = {
            if (!isForce) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isForce,
            dismissOnClickOutside = !isForce
        ),
        icon = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = config.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (config.latestVersionName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Version ${config.latestVersionName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        },
        text = {
            Text(
                text = config.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = { AppUpgradeManager.openPlayStore(context, config.playStoreUrl) },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(config.ctaText)
            }
        },
        dismissButton = if (!isForce) {
            {
                TextButton(onClick = onDismiss) {
                    Text(config.laterText)
                }
            }
        } else {
            null
        }
    )
}
