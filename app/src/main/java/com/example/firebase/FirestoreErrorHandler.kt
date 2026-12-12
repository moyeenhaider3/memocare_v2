package com.example.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE, UPDATE, DELETE, LIST, GET, WRITE
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun extractFirestoreException(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    fun handleFirestoreError(
        error: Throwable,
        operationType: OperationType,
        path: String?
    ): String {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val providerArray = JSONArray()
        currentUser?.providerData?.forEach { info ->
            providerArray.put(
                JSONObject().apply {
                    put("providerId", info.providerId)
                    put("displayName", info.displayName ?: JSONObject.NULL)
                    put("email", info.email ?: JSONObject.NULL)
                }
            )
        }

        val payload = JSONObject().apply {
            put("error", error.message ?: error.toString())
            put("operationType", operationType.name)
            put("path", path ?: JSONObject.NULL)
            put(
                "authInfo",
                JSONObject().apply {
                    put("userId", currentUser?.uid ?: JSONObject.NULL)
                    put("email", currentUser?.email ?: JSONObject.NULL)
                    put("emailVerified", currentUser?.isEmailVerified ?: false)
                    put("isAnonymous", currentUser?.isAnonymous ?: false)
                    put("providerInfo", providerArray)
                }
            )
        }
        val json = payload.toString()
        Log.e(TAG, "Firestore Error: $json", error)
        return friendlyMessage(error)
    }

    fun friendlyMessage(error: Throwable): String {
        val fsEx = extractFirestoreException(error)
        return when (fsEx?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Access denied. Please make sure you are signed in and part of this Care Circle."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "You appear to be offline. Changes will sync automatically once reconnected."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "We couldn't find that Care Circle or record."
            FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                "Sync could not complete right now. Please try again."
            else -> error.message?.takeIf { it.isNotBlank() }
                ?: "Something went wrong while syncing with MemoCare Cloud."
        }
    }
}
