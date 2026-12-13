package com.cloestro.kdrivegallery.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Minimal models mirroring the Infomaniak kDrive API responses.
 * Fields are nullable/defaulted to tolerate API additions.
 */
@Serializable
data class KDriveApiResponse<T>(
    val result: String? = null,
    val data: T? = null,
    val error: KDriveApiError? = null,
    val cursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("response_at") val responseAt: Long? = null,
)

@Serializable
data class KDriveApiError(
    val code: String? = null,
    val description: String? = null,
)

/**
 * Payload of `GET /2/drive/init?with=drives`.
 * The real response contains much more; we only need the drive list.
 */
@Serializable
data class KDriveInitData(
    val drives: List<KDriveDrive> = emptyList(),
)

@Serializable
data class KDriveDrive(
    val id: Int,
    val name: String = "",
    /** "admin", "user", "external", "none", ... */
    val role: String? = null,
)

@Serializable
data class KDriveFile(
    val id: Long,
    val name: String,
    val type: String? = null, // "file" | "dir"
    @SerialName("last_modified_at") val lastModifiedAt: Long? = null,
    @SerialName("created_at") val createdAt: Long? = null,
    @SerialName("deleted_at") val deletedAt: Long? = null,
    @SerialName("parent_id") val parentId: Long? = null,
    val status: String? = null,
    val size: Long? = null,
    val extension: String? = null,
    @SerialName("has_thumbnail") val hasThumbnail: Boolean? = null,
    @SerialName("is_favorite") val isFavorite: Boolean? = null,
    val path: String? = null,
)
