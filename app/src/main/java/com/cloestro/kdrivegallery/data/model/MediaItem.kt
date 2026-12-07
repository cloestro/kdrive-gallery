package com.cloestro.kdrivegallery.data.model

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A photo or video stored in Infomaniak kDrive.
 */
data class MediaItem(
    val id: String,
    val driveId: Int,
    val fileId: Long,
    val name: String,
    val isVideo: Boolean,
    val takenAt: LocalDateTime,
    val thumbnailUrl: String?,
    val previewUrl: String?,
    val sizeBytes: Long = 0,
    val isFavorite: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
    fun dayLabel(): String = takenAt.format(DAY_LABEL)

    companion object {
        private val DAY_LABEL: DateTimeFormatter =
            DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault())
    }
}
