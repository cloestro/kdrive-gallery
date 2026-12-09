package com.cloestro.kdrivegallery.data.metadata

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Everything the viewer can show about one photo, in the spirit of the iOS
 * Photos "info" panel.
 */
data class PhotoMetadata(
    val name: String,
    val takenAt: LocalDateTime,
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: String? = null,
    val focalLength: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long = 0,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val hasExif: Boolean = false,
    val takenAtFromExif: Boolean = false,
) {
    val hasLocation: Boolean
        get() = latitude != null && longitude != null

    val device: String?
        get() {
            val parts = listOfNotNull(
                make?.takeIf { it.isNotBlank() },
                model?.takeIf { it.isNotBlank() && !it.equals(make, ignoreCase = true) },
            )
            return parts.joinToString(" ").takeIf { it.isNotBlank() }
        }

    fun dateLabel(): String = takenAt.format(TOP_DATE)

    fun timeLabel(): String = takenAt.format(TOP_TIME)

    fun exactDateLabel(): String = takenAt.format(EXACT_DATE)

    fun resolutionLabel(): String? =
        if (width != null && height != null && width > 0 && height > 0) "$width × $height" else null

    companion object {
        private val TOP_DATE: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
        private val TOP_TIME: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        private val EXACT_DATE: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'at' HH:mm:ss", Locale.getDefault())
    }
}
