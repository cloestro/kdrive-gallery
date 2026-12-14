package com.cloestro.kdrivegallery.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "albums")
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val isConfidential: Boolean = false,
)

@Entity(
    tableName = "album_items",
    primaryKeys = ["albumId", "mediaId"],
    indices = [Index(value = ["mediaId"]), Index(value = ["albumId", "addedAtEpochMs"])],
)
data class AlbumItemEntity(
    val albumId: Long,
    val mediaId: String,
    val addedAtEpochMs: Long = System.currentTimeMillis(),
)
