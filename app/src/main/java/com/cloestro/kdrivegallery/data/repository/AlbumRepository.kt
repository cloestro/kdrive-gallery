package com.cloestro.kdrivegallery.data.repository

import com.cloestro.kdrivegallery.data.db.AlbumDao
import com.cloestro.kdrivegallery.data.db.AlbumEntity
import com.cloestro.kdrivegallery.data.db.AlbumItemEntity
import com.cloestro.kdrivegallery.data.db.MediaDao
import com.cloestro.kdrivegallery.data.model.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class AlbumRepository(
    private val albumDao: AlbumDao,
    private val mediaDao: MediaDao,
) {
    fun observeAlbums(): Flow<List<AlbumEntity>> = albumDao.observeAlbums()

    fun observeAlbum(albumId: Long): Flow<AlbumEntity?> = albumDao.observeAlbum(albumId)

    fun observeAlbumMedia(albumId: Long): Flow<List<MediaItem>> =
        albumDao.observeAlbumMedia(albumId).map { list -> list.map { it.toModel() } }

    fun observeAlbumCount(albumId: Long): Flow<Int> = albumDao.observeAlbumCount(albumId)

    fun observeAlbumCover(albumId: Long): Flow<MediaItem?> =
        albumDao.observeAlbumCover(albumId).map { it?.toModel() }

    fun observeAlbumLocatedMedia(albumId: Long): Flow<List<MediaItem>> =
        albumDao.observeAlbumLocatedMedia(albumId).map { list -> list.map { it.toModel() } }

    suspend fun createAlbum(name: String, confidential: Boolean = false): Long {
        val trimmed = name.trim().ifBlank { "New album" }
        return albumDao.insertAlbum(AlbumEntity(name = trimmed, isConfidential = confidential))
    }

    suspend fun renameAlbum(albumId: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) albumDao.renameAlbum(albumId, trimmed)
    }

    suspend fun setConfidential(albumId: Long, confidential: Boolean) {
        albumDao.setConfidential(albumId, confidential)
    }

    suspend fun deleteAlbum(albumId: Long) {
        albumDao.clearAlbumItems(albumId)
        albumDao.deleteAlbum(albumId)
    }

    suspend fun addMedia(albumId: Long, mediaIds: List<String>) {
        if (mediaIds.isEmpty()) return
        val now = System.currentTimeMillis()
        albumDao.addItems(mediaIds.map { AlbumItemEntity(albumId = albumId, mediaId = it, addedAtEpochMs = now) })
    }

    suspend fun removeMedia(albumId: Long, mediaIds: List<String>) {
        if (mediaIds.isEmpty()) return
        albumDao.removeItems(albumId, mediaIds)
    }

    suspend fun getAlbum(albumId: Long): AlbumEntity? = albumDao.getAlbum(albumId)

    private fun com.cloestro.kdrivegallery.data.db.MediaEntity.toModel() = MediaItem(
        id = id,
        driveId = driveId,
        fileId = fileId,
        name = name,
        isVideo = isVideo,
        takenAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(takenAtEpochMs), ZoneId.systemDefault()),
        thumbnailUrl = thumbnailUrl,
        previewUrl = previewUrl,
        sizeBytes = sizeBytes,
        isFavorite = isFavorite,
        latitude = latitude,
        longitude = longitude,
    )
}
