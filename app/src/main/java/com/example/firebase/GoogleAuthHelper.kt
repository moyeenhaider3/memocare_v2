package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

sealed interface GoogleSignInResult {
    data class Success(val user: FirebaseUser) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data object NoSavedCredential : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"

    fun authStateFlow(auth: FirebaseAuth = Firebase.auth): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Silent auto-sign-in attempt for returning users who already authorized MemoCare.
     */
    suspend fun attemptSilentSignIn(context: Context): GoogleSignInResult {
        val activity = context.findActivity() ?: return GoogleSignInResult.NoSavedCredential
        val webClientId = resolveWebClientId(context) ?: return GoogleSignInResult.NoSavedCredential

        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(activity)
            val result = credentialManager.getCredential(activity, request)
            signInWithGoogleCredential(result.credential.data)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            GoogleSignInResult.NoSavedCredential
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent sign-in unavailable: ${e.message}")
            GoogleSignInResult.NoSavedCredential
        } catch (e: Exception) {
            Log.w(TAG, "Silent sign-in error", e)
            GoogleSignInResult.NoSavedCredential
        }
    }

    /**
     * Interactive "Continue with Google" button flow using GetSignInWithGoogleOption.
     */
    suspend fun signInInteractive(context: Context): GoogleSignInResult {
        val activity = context.findActivity()
            ?: return GoogleSignInResult.Error("Unable to open Google Sign-In from this screen.")
        val webClientId = resolveWebClientId(context)
            ?: return GoogleSignInResult.Error("Google Sign-In is not configured for this build.")

        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(activity)
            val result = credentialManager.getCredential(activity, request)
            signInWithGoogleCredential(result.credential.data)
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available", e)
            GoogleSignInResult.Error("No Google account found on this device. Please add a Google account in Android Settings.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager sign-in failed", e)
            GoogleSignInResult.Error(e.errorMessage?.toString() ?: "Google Sign-In could not be completed. Please try again.")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected sign-in failure", e)
            GoogleSignInResult.Error(e.message ?: "Sign-in failed. Please check your connection and try again.")
        }
    }

    private suspend fun signInWithGoogleCredential(bundle: android.os.Bundle): GoogleSignInResult {
        return try {
            val googleCred = GoogleIdTokenCredential.createFrom(bundle)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCred).await()
            val user = authResult.user
                ?: return GoogleSignInResult.Error("Could not complete Google authentication.")
            GoogleSignInResult.Success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase credential exchange failed", e)
            GoogleSignInResult.Error(e.message ?: "Authentication failed. Please try again.")
        }
    }

    suspend fun signOutSafely(context: Context, onBeforeSignOut: suspend () -> Unit = {}) {
        withContext(NonCancellable) {
            runCatching { onBeforeSignOut() }
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
            runCatching {
                Firebase.auth.signOut()
            }
        }
    }

    private fun resolveWebClientId(context: Context): String? {
        return runCatching {
            val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
        }.getOrNull() ?: runCatching {
            context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
