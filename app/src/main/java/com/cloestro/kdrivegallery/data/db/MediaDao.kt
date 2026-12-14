package com.cloestro.kdrivegallery.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media WHERE driveId = :driveId AND folderId = :folderId AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeByDrive(driveId: Int, folderId: Long): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeByDriveAllFolders(driveId: Int): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND folderId = :folderId AND isVideo = 1 AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeVideos(driveId: Int, folderId: Long): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND isVideo = 1 AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeVideosAllFolders(driveId: Int): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND folderId = :folderId AND isFavorite = 1 AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeFavorites(driveId: Int, folderId: Long): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND isFavorite = 1 AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeFavoritesAllFolders(driveId: Int): Flow<List<MediaEntity>>

    @Query(
        "SELECT * FROM media WHERE driveId = :driveId AND folderId = :folderId AND name LIKE '%' || :query || '%' " +
            "AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) " +
            "ORDER BY takenAtEpochMs DESC LIMIT 200",
    )
    fun observeSearch(driveId: Int, folderId: Long, query: String): Flow<List<MediaEntity>>

    @Query(
        "SELECT * FROM media WHERE driveId = :driveId AND name LIKE '%' || :query || '%' " +
            "AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) " +
            "ORDER BY takenAtEpochMs DESC LIMIT 200",
    )
    fun observeSearchAllFolders(driveId: Int, query: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaEntity?

    @Query("SELECT * FROM media WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<MediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaEntity>)

    @Query("DELETE FROM media WHERE driveId = :driveId AND folderId = :folderId")
    suspend fun clearFolder(driveId: Int, folderId: Long)

    @Query("SELECT id FROM media WHERE driveId = :driveId AND folderId = :folderId")
    suspend fun idsForFolder(driveId: Int, folderId: Long): List<String>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND folderId = :folderId")
    suspend fun getByFolder(driveId: Int, folderId: Long): List<MediaEntity>

    @Query("SELECT id FROM media WHERE driveId = :driveId")
    suspend fun idsForDrive(driveId: Int): List<String>

    @Query("DELETE FROM media WHERE driveId = :driveId AND folderId NOT IN (:folderIds)")
    suspend fun deleteFoldersNotIn(driveId: Int, folderIds: List<Long>)

    @Query("DELETE FROM media WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM media WHERE driveId = :driveId AND latitude IS NOT NULL AND longitude IS NOT NULL AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1) ORDER BY takenAtEpochMs DESC")
    fun observeLocated(driveId: Int): kotlinx.coroutines.flow.Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE driveId = :driveId AND isVideo = 0 AND exifIndexed = 0 ORDER BY takenAtEpochMs DESC LIMIT :limit")
    suspend fun getUnindexedForExif(driveId: Int, limit: Int): List<MediaEntity>

    @Query(
        "UPDATE media SET latitude = :latitude, longitude = :longitude, takenAtEpochMs = :takenAtEpochMs, exifIndexed = 1 WHERE id = :id",
    )
    suspend fun updateExif(id: String, latitude: Double?, longitude: Double?, takenAtEpochMs: Long)

    @Query("SELECT COUNT(*) FROM media WHERE driveId = :driveId AND latitude IS NOT NULL AND longitude IS NOT NULL AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1)")
    fun observeLocatedCount(driveId: Int): kotlinx.coroutines.flow.Flow<Int>

    @Query("SELECT COUNT(*) FROM media WHERE driveId = :driveId AND isVideo = 0 AND exifIndexed = 0 AND id NOT IN (SELECT mediaId FROM album_items INNER JOIN albums ON albums.id = album_items.albumId WHERE albums.isConfidential = 1)")
    fun observePendingExifCount(driveId: Int): kotlinx.coroutines.flow.Flow<Int>

    @Query("UPDATE media SET latitude = NULL, longitude = NULL, exifIndexed = 0 WHERE driveId = :driveId AND isVideo = 0")
    suspend fun resetExifIndex(driveId: Int)

    @Query("SELECT * FROM media WHERE driveId = :driveId AND exifIndexed = 1")
    suspend fun getExifIndexed(driveId: Int): List<MediaEntity>

    @Query("UPDATE media SET latitude = :latitude, longitude = :longitude, takenAtEpochMs = :takenAtEpochMs, exifIndexed = 1 WHERE id = :id AND exifIndexed = 0")
    suspend fun applyExifBackup(id: String, latitude: Double?, longitude: Double?, takenAtEpochMs: Long): Int
}
