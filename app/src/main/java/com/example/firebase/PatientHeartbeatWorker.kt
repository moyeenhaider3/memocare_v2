package com.example.firebase

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

/**
 * Lightweight periodic heartbeat run on the Patient's phone every 2 hours (when connected)
 * so Caregivers only receive a 6-hour offline-parent alert when the phone is genuinely
 * unreachable—not simply during a quiet stretch between morning and evening doses.
 */
class PatientHeartbeatWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return Result.success()
        if (currentUser.isAnonymous) return Result.success()

        return try {
            val firestoreRepo = CareCircleFirestoreRepository(applicationContext)
            val db = AppDatabase.getDatabase(applicationContext)
            val syncManager = CareCircleSyncManager(applicationContext, db.reminderDao(), firestoreRepo)
            firestoreRepo.updatePatientHeartbeat()
            syncManager.pushLiveSnapshot()
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "PatientHeartbeatWorker sync deferred: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "PatientHeartbeatWorker"
        private const val UNIQUE_WORK_NAME = "memocare_patient_heartbeat"

        fun schedulePeriodicHeartbeat(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<PatientHeartbeatWorker>(2, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelPeriodicHeartbeat(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
