package com.cloestro.kdrivegallery.data.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cloestro.kdrivegallery.KDriveGalleryApp
import com.cloestro.kdrivegallery.R

/**
 * Runs a full library sync in the foreground so it can continue when the screen is off
 * or the app leaves the foreground (subject to Android OS constraints).
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo("Syncing photos…")

    override suspend fun doWork(): Result {
        val app = applicationContext as KDriveGalleryApp
        val auth = app.container.authRepository.state.value
        if (!auth.isSignedIn || auth.driveId == 0) return Result.success()

        try {
            setForeground(createForegroundInfo("Syncing photos…"))
        } catch (_: Exception) {
            // Notification/foreground may be unavailable (e.g. missing permission); continue best-effort.
        }

        return try {
            val result = app.container.mediaRepository.fullRefreshCurrentFolder { found ->
                setProgressAsync(workDataOf(PROGRESS_FOUND to found))
                try {
                    // Best-effort progress update.
                    setForegroundAsync(createForegroundInfo("Syncing photos… $found found"))
                } catch (_: Exception) {
                }
            }
            if (result.isSuccess) {
                Result.success(workDataOf(PROGRESS_FOUND to result.getOrDefault(0)))
            } else {
                val msg = result.exceptionOrNull()?.message ?: "Sync failed"
                Result.failure(workDataOf(ERROR_MESSAGE to msg))
            }
        } catch (e: Exception) {
            if (isStopped) Result.retry() else Result.failure(workDataOf(ERROR_MESSAGE to (e.message ?: "Sync failed")))
        }
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Photo sync", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shows progress while syncing photos"
            manager.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("KDrive Gallery")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }

    companion object {
        const val UNIQUE_NAME = "full-sync"
        const val PROGRESS_FOUND = "found"
        const val ERROR_MESSAGE = "error"
        private const val CHANNEL_ID = "full_sync"
        private const val NOTIF_ID = 1002

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .addTag(UNIQUE_NAME)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
