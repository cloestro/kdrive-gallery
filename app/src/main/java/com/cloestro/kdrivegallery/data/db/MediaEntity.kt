package com.cloestro.kdrivegallery.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media",
    indices = [Index(value = ["driveId", "folderId", "takenAtEpochMs"])]
)
data class MediaEntity(
    @PrimaryKey val id: String, // "{driveId}:{fileId}"
    val driveId: Int,
    val fileId: Long,
    val name: String,
    val isVideo: Boolean,
    val takenAtEpochMs: Long,
    val thumbnailUrl: String?,
    val previewUrl: String?,
    val sizeBytes: Long,
    val isFavorite: Boolean,
    val folderId: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** True once EXIF metadata has been read (date/location), even if none was found. */
    val exifIndexed: Boolean = false,
)
