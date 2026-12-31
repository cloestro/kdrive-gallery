package com.cloestro.kdrivegallery.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumDao {
    @Query("SELECT * FROM albums ORDER BY createdAtEpochMs DESC")
    fun observeAlbums(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE id = :id LIMIT 1")
    suspend fun getAlbum(id: Long): AlbumEntity?

    @Query("SELECT * FROM albums WHERE id = :id LIMIT 1")
    fun observeAlbum(id: Long): Flow<AlbumEntity?>

    @Insert
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Query("UPDATE albums SET name = :name WHERE id = :id")
    suspend fun renameAlbum(id: Long, name: String)

    @Query("UPDATE albums SET isConfidential = :confidential WHERE id = :id")
    suspend fun setConfidential(id: Long, confidential: Boolean)

    @Query("DELETE FROM albums WHERE id = :id")
    suspend fun deleteAlbum(id: Long)

    @Query("DELETE FROM album_items WHERE albumId = :albumId")
    suspend fun clearAlbumItems(albumId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItems(items: List<AlbumItemEntity>)

    @Query("DELETE FROM album_items WHERE albumId = :albumId AND mediaId IN (:mediaIds)")
    suspend fun removeItems(albumId: Long, mediaIds: List<String>)

    @Query(
        """
        SELECT media.* FROM media
        INNER JOIN album_items ON album_items.mediaId = media.id
        WHERE album_items.albumId = :albumId
          AND (
            EXISTS (SELECT 1 FROM albums WHERE id = :albumId AND isConfidential = 1)
            OR media.id NOT IN (
                SELECT ai2.mediaId FROM album_items ai2
                INNER JOIN albums a2 ON a2.id = ai2.albumId
                WHERE a2.isConfidential = 1
            )
          )
        ORDER BY media.takenAtEpochMs DESC, album_items.addedAtEpochMs DESC
        """
    )
    fun observeAlbumMedia(albumId: Long): Flow<List<MediaEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM album_items
        INNER JOIN media ON media.id = album_items.mediaId
        WHERE album_items.albumId = :albumId
          AND (
            EXISTS (SELECT 1 FROM albums WHERE id = :albumId AND isConfidential = 1)
            OR media.id NOT IN (
                SELECT ai2.mediaId FROM album_items ai2
                INNER JOIN albums a2 ON a2.id = ai2.albumId
                WHERE a2.isConfidential = 1
            )
          )
        """
    )
    fun observeAlbumCount(albumId: Long): Flow<Int>

    @Query(
        """
        SELECT media.* FROM media
        INNER JOIN album_items ON album_items.mediaId = media.id
        WHERE album_items.albumId = :albumId
          AND (
            EXISTS (SELECT 1 FROM albums WHERE id = :albumId AND isConfidential = 1)
            OR media.id NOT IN (
                SELECT ai2.mediaId FROM album_items ai2
                INNER JOIN albums a2 ON a2.id = ai2.albumId
                WHERE a2.isConfidential = 1
            )
          )
        ORDER BY media.takenAtEpochMs DESC, album_items.addedAtEpochMs DESC
        LIMIT 1
        """
    )
    fun observeAlbumCover(albumId: Long): Flow<MediaEntity?>

    @Query(
        """
        SELECT media.* FROM media
        INNER JOIN album_items ON album_items.mediaId = media.id
        WHERE album_items.albumId = :albumId
          AND media.latitude IS NOT NULL AND media.longitude IS NOT NULL
        ORDER BY media.takenAtEpochMs DESC, album_items.addedAtEpochMs DESC
        """
    )
    fun observeAlbumLocatedMedia(albumId: Long): Flow<List<MediaEntity>>
}
