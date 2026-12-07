package com.cloestro.kdrivegallery.data.model

/** A kDrive the current token can access. */
data class DriveRef(
    val id: Int,
    val name: String,
    /** Shared/external drives are usable but should be considered after personal drives. */
    val isExternal: Boolean = false,
)

/** A directory inside a kDrive. */
data class FolderRef(
    val id: Long,
    val name: String,
)

/** Result of the automatic onboarding flow. */
data class ConnectionInfo(
    val drive: DriveRef,
    val folder: FolderRef,
    val foundPhotosFolder: Boolean,
)
