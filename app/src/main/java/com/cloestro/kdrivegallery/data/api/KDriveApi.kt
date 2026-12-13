package com.cloestro.kdrivegallery.data.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Infomaniak kDrive REST API (minimal surface for the gallery).
 *
 * Auth: Bearer token added by OkHttp interceptor.
 * Docs: https://developer.infomaniak.com/
 * Reference: https://github.com/Infomaniak/android-kDrive (GPL-3.0)
 */
interface KDriveApi {

    /**
     * List children of a folder.
     *
     * kDrive v3 uses cursor pagination (`limit` + `cursor`), not page/per_page.
     * Passing v2-style parameters returns HTTP 422.
     *
     * When [depth] is `unlimited` the endpoint returns the whole subtree
     * recursively (except when [folderId] is the drive root, where the API
     * refuses it).
     */
    @GET("3/drive/{driveId}/files/{folderId}/files")
    suspend fun listFiles(
        @Path("driveId") driveId: Int,
        @Path("folderId") folderId: Long,
        @Query(value = "with", encoded = true) with: String = FILE_WITH,
        @Query("depth") depth: String? = null,
        @Query("limit") limit: Int = 200,
        @Query("cursor") cursor: String? = null,
    ): KDriveApiResponse<List<KDriveFile>>

    /**
     * List files recently modified across the whole drive (newest first).
     * Useful for quick incremental sync.
     */
    @GET("3/drive/{driveId}/files/last_modified")
    suspend fun listLastModified(
        @Path("driveId") driveId: Int,
        @Query(value = "with", encoded = true) with: String = FILE_WITH,
        @Query("limit") limit: Int = 200,
        @Query("cursor") cursor: String? = null,
    ): KDriveApiResponse<List<KDriveFile>>

    /**
     * List the root of the drive trash (newest deletions first).
     *
     * Individual deleted files show up here directly. Deleting a folder only
     * lists that folder, so its children have to be fetched with
     * [listTrashedFolderFiles].
     */
    @GET("3/drive/{driveId}/trash")
    suspend fun listTrash(
        @Path("driveId") driveId: Int,
        @Query(value = "with", encoded = true) with: String = FILE_WITH,
        @Query(value = "order_for[deleted_at]", encoded = true) orderForDeletedAt: String = "desc",
        @Query("order_by") orderBy: String = "deleted_at",
        @Query("limit") limit: Int = 200,
        @Query("cursor") cursor: String? = null,
    ): KDriveApiResponse<List<KDriveFile>>

    /** List the direct children of a folder that is currently in the trash. */
    @GET("3/drive/{driveId}/trash/{fileId}/files")
    suspend fun listTrashedFolderFiles(
        @Path("driveId") driveId: Int,
        @Path("fileId") fileId: Long,
        @Query(value = "with", encoded = true) with: String = FILE_WITH,
        @Query("limit") limit: Int = 200,
        @Query("cursor") cursor: String? = null,
    ): KDriveApiResponse<List<KDriveFile>>

    @GET("3/drive/{driveId}/files/{fileId}")
    suspend fun getFile(
        @Path("driveId") driveId: Int,
        @Path("fileId") fileId: Long,
        @Query(value = "with", encoded = true) with: String = FILE_WITH,
    ): KDriveApiResponse<KDriveFile>

    /**
     * List the drives accessible with the current token.
     * `data.drives` is the part we care about.
     */
    @GET("2/drive/init")
    suspend fun getDrives(
        @Query("with") with: String = "drives",
    ): KDriveApiResponse<KDriveInitData>

    companion object {
        const val BASE_URL = "https://api.infomaniak.com/"
        const val ROOT_FOLDER_ID = 1L
        const val DEPTH_UNLIMITED = "unlimited"

        // Subset of the official app's `fileWithQuery`, limited to what the gallery needs.
        const val FILE_WITH = "is_favorite,supported_by,conversion_capabilities,path"

        fun thumbnailUrl(driveId: Int, fileId: Long): String =
            "${BASE_URL}2/drive/$driveId/files/$fileId/thumbnail"

        fun previewUrl(driveId: Int, fileId: Long): String =
            "${BASE_URL}2/drive/$driveId/files/$fileId/preview"

        fun downloadUrl(driveId: Int, fileId: Long): String =
            "${BASE_URL}2/drive/$driveId/files/$fileId/download"
    }
}
