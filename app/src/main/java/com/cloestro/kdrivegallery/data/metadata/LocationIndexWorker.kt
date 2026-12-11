package com.cloestro.kdrivegallery.data.metadata

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cloestro.kdrivegallery.KDriveGalleryApp
import com.cloestro.kdrivegallery.R

/**
 * Scans photos for EXIF metadata (capture date/time and GPS location).
 * Runs as a foreground data-sync worker so it can continue when the screen is off.
 */
class LocationIndexWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo("Scanning photo metadata…")

    override suspend fun doWork(): Result {
        val app = applicationContext as KDriveGalleryApp
        val auth = app.container.authRepository.state.value
        if (!auth.isSignedIn || auth.driveId == 0) return Result.success()

        try {
            setForeground(createForegroundInfo("Scanning photo metadata…"))
        } catch (_: Exception) {
            // Notification/foreground may be unavailable (e.g. missing permission); continue best-effort.
        }

        val repo = app.container.mediaRepository
        val meta = app.container.metadataRepository
        var total = 0

        return try {
            while (!isStopped) {
                val done = repo.indexExifMetadata(auth.driveId, meta, batchSize = 60) { indexed ->
                    setProgressAsync(workDataOf(PROGRESS_INDEXED to total + indexed))
                }
                if (done == 0) return Result.success(workDataOf(PROGRESS_INDEXED to total))
                total += done
                setProgressAsync(workDataOf(PROGRESS_INDEXED to total))
                try {
                    setForeground(createForegroundInfo("Scanning photo metadata… $total scanned"))
                } catch (_: Exception) {
                }
            }
            // Stopped by system (quota/app lifecycle): reschedule to continue.
            enqueueContinuation()
            Result.success(workDataOf(PROGRESS_INDEXED to total))
        } catch (e: Exception) {
            if (isStopped) {
                enqueueContinuation()
                Result.success(workDataOf(PROGRESS_INDEXED to total))
            } else {
                Result.retry()
            }
        }
    }

    private fun enqueueContinuation() {
        val app = applicationContext as KDriveGalleryApp
        val wifiOnly = app.container.authRepository.state.value.wifiOnlyMetadataScan
        enqueue(applicationContext, wifiOnly, replace = true)
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Photo metadata scan", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shows progress while scanning photo metadata"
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
        const val UNIQUE_NAME = "location-index"
        const val PROGRESS_INDEXED = "indexed"
        private const val CHANNEL_ID = "location_index"
        private const val NOTIF_ID = 1001

        fun enqueue(context: Context, wifiOnly: Boolean = false, replace: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<LocationIndexWorker>()
                .addTag(UNIQUE_NAME)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NAME,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
