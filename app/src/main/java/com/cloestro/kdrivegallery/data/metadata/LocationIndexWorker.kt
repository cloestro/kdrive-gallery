package com.cloestro.kdrivegallery.data.metadata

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

class LocationIndexWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo("Scanning photo locations…")

    override suspend fun doWork(): Result {
        val app = applicationContext as KDriveGalleryApp
        val auth = app.container.authRepository.state.value
        if (!auth.isSignedIn || auth.driveId == 0) return Result.success()

        try {
            setForeground(createForegroundInfo("Scanning photo locations…"))
        } catch (_: Exception) {
            // Notification/foreground may be unavailable (e.g. missing permission); continue best-effort.
        }

        val repo = app.container.mediaRepository
        val meta = app.container.metadataRepository
        var total = 0
        // Process in bounded chunks so WorkManager can schedule safely.
        // If more remain, enqueue a continuation.
        while (!isStopped && total < 600) {
            val done = repo.indexLocations(auth.driveId, meta, batchSize = 60) { indexed ->
                setProgressAsync(workDataOf(PROGRESS_INDEXED to total + indexed))
            }
            if (done == 0) return Result.success(workDataOf(PROGRESS_INDEXED to total))
            total += done
            setProgressAsync(workDataOf(PROGRESS_INDEXED to total))
            try {
                setForeground(createForegroundInfo("Scanning photo locations… $total scanned"))
            } catch (_: Exception) {
            }
        }
        if (!isStopped) {
            // More items may remain; enqueue another run.
            val request = OneTimeWorkRequestBuilder<LocationIndexWorker>()
                .addTag(UNIQUE_NAME)
                .build()
            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                UNIQUE_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
        return Result.success(workDataOf(PROGRESS_INDEXED to total))
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Photo sync", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shows progress while scanning photo locations"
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

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<LocationIndexWorker>()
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
