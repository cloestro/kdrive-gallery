package com.cloestro.kdrivegallery.data.repository

import com.cloestro.kdrivegallery.data.api.KDriveApi
import com.cloestro.kdrivegallery.data.api.KDriveApiResponse
import com.cloestro.kdrivegallery.data.api.KDriveFile
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.db.MediaDao
import com.cloestro.kdrivegallery.data.db.MediaEntity
import com.cloestro.kdrivegallery.data.model.ConnectionInfo
import com.cloestro.kdrivegallery.data.model.DriveRef
import com.cloestro.kdrivegallery.data.model.FolderRef
import com.cloestro.kdrivegallery.data.model.MediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class MediaRepository(
    private val api: KDriveApi,
    private val mediaDao: MediaDao,
    private val authRepository: AuthRepository,
    private val okHttpClient: okhttp3.OkHttpClient,
) {
    fun observePhotos(driveId: Int, folderId: Long): Flow<List<MediaItem>> =
        mediaDao.observeByDriveAllFolders(driveId).map { list -> list.map { it.toModel() } }

    fun observeVideos(driveId: Int, folderId: Long): Flow<List<MediaItem>> =
        mediaDao.observeVideosAllFolders(driveId).map { list -> list.map { it.toModel() } }

    fun observeFavorites(driveId: Int, folderId: Long): Flow<List<MediaItem>> =
        mediaDao.observeFavoritesAllFolders(driveId).map { list -> list.map { it.toModel() } }

    fun observeSearch(driveId: Int, folderId: Long, query: String): Flow<List<MediaItem>> =
        mediaDao.observeSearchAllFolders(driveId, query).map { list -> list.map { it.toModel() } }

    fun observeLocated(driveId: Int): Flow<List<MediaItem>> =
        mediaDao.observeLocated(driveId).map { list -> list.map { it.toModel() } }

    fun observeLocatedCount(driveId: Int): Flow<Int> = mediaDao.observeLocatedCount(driveId)

    fun observePendingExifCount(driveId: Int): Flow<Int> = mediaDao.observePendingExifCount(driveId)

    suspend fun resetExifIndex(driveId: Int) = mediaDao.resetExifIndex(driveId)

    /**
     * Index EXIF metadata (capture date/time and GPS location) for photos not scanned yet.
     * Downloads only the first bytes of each original (Range request) and parses EXIF.
     * Photos are marked indexed only when EXIF was read successfully; fetch failures are retried later.
     */
    suspend fun indexExifMetadata(
        driveId: Int,
        metadataRepository: com.cloestro.kdrivegallery.data.metadata.PhotoMetadataRepository,
        batchSize: Int = 80,
        onProgress: (indexed: Int) -> Unit = {},
    ): Int {
        val pending = mediaDao.getUnindexedForExif(driveId, batchSize)
        if (pending.isEmpty()) return 0
        var done = 0
        for (entity in pending) {
            val item = entity.toModel()
            val meta = runCatching { metadataRepository.readMetadataOrNull(item) }.getOrNull()
            if (meta != null) {
                val takenAtMs = if (meta.takenAtFromExif) {
                    meta.takenAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                } else {
                    entity.takenAtEpochMs
                }
                mediaDao.updateExif(
                    id = entity.id,
                    latitude = meta.latitude,
                    longitude = meta.longitude,
                    takenAtEpochMs = takenAtMs,
                )
                done++
            }
            if (done % 10 == 0) onProgress(done)
        }
        onProgress(done)
        return done
    }

    suspend fun getById(id: String): MediaItem? = mediaDao.getById(id)?.toModel()

    /**
     * Onboarding: store the token, list the accessible drives, then pick a
     * drive that has a top-level `Photos` folder (case-insensitive). Falls back
     * to the first drive's root when no such folder exists.
     */
    suspend fun connectWithToken(token: String): Result<ConnectionInfo> {
        authRepository.setToken(token)
        return discoverAndSelect(keepExistingIfNoPhotos = false).onFailure {
            authRepository.signOut()
        }
    }

    /** Re-run drive/folder discovery using the already stored token. */
    suspend fun rediscoverSelection(): Result<ConnectionInfo> {
        if (!authRepository.isSignedIn()) {
            return Result.failure(IllegalStateException("Not signed in"))
        }
        return discoverAndSelect(keepExistingIfNoPhotos = true)
    }

    private suspend fun discoverAndSelect(keepExistingIfNoPhotos: Boolean = false): Result<ConnectionInfo> = runCatching {
        val drives = discoverDrives().getOrThrow()
        require(drives.isNotEmpty()) { "No kDrive is available for this token." }

        var selected: Pair<DriveRef, FolderRef?>? = null
        var lastError: Throwable? = null
        var listedAtLeastOneDrive = false

        for (drive in drives) {
            val result = findPhotosFolder(drive.id)
            if (result.isSuccess) listedAtLeastOneDrive = true
            val photos = result.getOrNull()
            if (photos != null) {
                selected = drive to photos
                break
            }
            result.exceptionOrNull()?.let { lastError = it }
        }

        if (selected == null && !listedAtLeastOneDrive && lastError != null) {
            throw lastError!!
        }

        val (drive, photos) = selected ?: (drives.first() to null)
        if (photos == null && keepExistingIfNoPhotos) {
            val current = authRepository.state.value
            if (current.driveId == drive.id && current.folderIds.isNotEmpty()) {
                return@runCatching ConnectionInfo(
                    drive = drive,
                    folder = FolderRef(current.folderIds.first(), current.folderNames.firstOrNull() ?: "Folder"),
                    foundPhotosFolder = false,
                )
            }
        }
        val folder = photos ?: FolderRef(KDriveApi.ROOT_FOLDER_ID, "Root")
        authRepository.setSelection(drive.id, drive.name, folder.id, folder.name)
        ConnectionInfo(drive = drive, folder = folder, foundPhotosFolder = photos != null)
    }

    suspend fun discoverDrives(): Result<List<DriveRef>> = runCatching {
        val response = api.getDrives()
        response.requireSuccess()
        response.data?.drives.orEmpty()
            .filter { it.id > 0 && it.role?.lowercase() !in UNUSABLE_DRIVE_ROLES }
            .map {
                DriveRef(
                    id = it.id,
                    name = it.name.ifBlank { "Drive ${it.id}" },
                    isExternal = it.role?.equals("external", ignoreCase = true) == true,
                )
            }
            // Prefer personal drives; fall back to shared/external ones if needed.
            .sortedBy { it.isExternal }
    }

    /** Find a directory named "Photos" directly under the drive root. */
    suspend fun findPhotosFolder(driveId: Int): Result<FolderRef?> = runCatching {
        val dirs = mutableListOf<KDriveFile>()
        listChildren(
            driveId = driveId,
            folderId = KDriveApi.ROOT_FOLDER_ID,
            depth = null,
            maxPages = DISCOVERY_MAX_PAGES,
        ) { item ->
            if (item.type.equals("dir", ignoreCase = true)) dirs += item
        }
        dirs.firstOrNull { it.name.equals(PHOTOS_FOLDER_NAME, ignoreCase = true) }
            ?.let { FolderRef(it.id, it.name) }
    }

    /** Direct sub-folders of [folderId], for the folder picker. */
    suspend fun listFolders(driveId: Int, folderId: Long): Result<List<FolderRef>> = runCatching {
        val dirs = mutableListOf<KDriveFile>()
        listChildren(
            driveId = driveId,
            folderId = folderId,
            depth = null,
            maxPages = DISCOVERY_MAX_PAGES,
        ) { item ->
            if (item.type.equals("dir", ignoreCase = true)) dirs += item
        }
        dirs.map { FolderRef(it.id, it.name) }
            .sortedBy { it.name.lowercase() }
    }

    /**
     * Syncs a folder and all of its descendants into the local index.
     *
     * For a normal folder the API can return the whole subtree in a single
     * cursor-paginated stream (`depth=unlimited`). The API refuses that flag on
     * the drive root, so in that case each top-level directory is listed
     * recursively instead.
     *
     * Items are upserted page by page so the UI can show photos while the sync is
     * still running. A final clear removes stale rows that no longer exist remotely.
     */
    suspend fun syncFolder(
        driveId: Int,
        folderId: Long,
        onProgress: (found: Int) -> Unit = {},
    ): Result<Int> = runCatching {
        require(authRepository.isSignedIn()) { "Not signed in" }

        data class ExistingMeta(val latitude: Double?, val longitude: Double?, val exifIndexed: Boolean, val takenAtEpochMs: Long)
        val existingMeta = mediaDao.getByFolder(driveId, folderId)
            .associate { it.id to ExistingMeta(it.latitude, it.longitude, it.exifIndexed, it.takenAtEpochMs) }

        val seenIds = LinkedHashSet<String>()
        val pending = ArrayList<MediaEntity>(BATCH_SIZE)
        var found = 0

        suspend fun flush() {
            if (pending.isEmpty()) return
            mediaDao.upsertAll(pending.toList())
            pending.clear()
            onProgress(found)
        }

        suspend fun consume(file: KDriveFile) {
            if (!file.isSupportedMedia()) return
            val base = file.toEntity(driveId, folderId)
            if (!seenIds.add(base.id)) return
            val old = existingMeta[base.id]
            val entity = if (old != null) {
                base.copy(
                    latitude = old.latitude,
                    longitude = old.longitude,
                    exifIndexed = old.exifIndexed,
                    takenAtEpochMs = if (old.exifIndexed) old.takenAtEpochMs else base.takenAtEpochMs,
                )
            } else base
            pending += entity
            found++
            if (pending.size >= BATCH_SIZE) flush()
        }

        if (folderId == KDriveApi.ROOT_FOLDER_ID) {
            val rootDirs = mutableListOf<KDriveFile>()
            listChildren(driveId, folderId, depth = null, maxPages = MAX_PAGES) { item ->
                if (item.type.equals("dir", ignoreCase = true)) rootDirs += item else consume(item)
            }
            flush()
            rootDirs.take(MAX_TOP_LEVEL_DIRS).forEach { dir ->
                listChildren(
                    driveId = driveId,
                    folderId = dir.id,
                    depth = KDriveApi.DEPTH_UNLIMITED,
                    maxPages = MAX_PAGES,
                ) { consume(it) }
                flush()
            }
        } else {
            listChildren(
                driveId = driveId,
                folderId = folderId,
                depth = KDriveApi.DEPTH_UNLIMITED,
                maxPages = MAX_PAGES,
            ) { consume(it) }
            flush()
        }

        flush()
        onProgress(found)

        // Remove items that disappeared remotely. Do this after we have the full set.
        if (seenIds.isEmpty()) {
            mediaDao.clearFolder(driveId, folderId)
        } else {
            val stale = mediaDao.idsForFolder(driveId, folderId).filterNot { it in seenIds }
            stale.chunked(500).forEach { mediaDao.deleteByIds(it) }
        }

        found
    }

    /**
     * Fast sync: fetch recently modified files from the whole drive and upsert them.
     * This is much faster than a full tree scan for large libraries and is enough to
     * pick up newly added photos.
     */
    suspend fun quickSyncRecent(onProgress: (found: Int) -> Unit = {}): Result<Int> = runCatching {
        val state = authRepository.state.value
        if (!state.isSignedIn || state.driveId == 0) error("Not connected")
        val lastSync = state.lastSyncEpochMs
        val primaryFolderId = state.folderIds.firstOrNull() ?: state.folderId

        val pending = ArrayList<MediaEntity>(BATCH_SIZE)
        var found = 0
        var cursor: String? = null
        var pages = 0
        val cutoffMs = if (lastSync > 0) lastSync - 2L * 24L * 60L * 60L * 1000L else 0L

        suspend fun flush() {
            if (pending.isEmpty()) return
            val ids = pending.map { it.id }
            val existing = ids.chunked(500).flatMap { mediaDao.getByIds(it) }.associateBy { it.id }
            val merged = pending.map { entity ->
                val old = existing[entity.id]
                if (old != null) {
                    entity.copy(
                        folderId = old.folderId,
                        latitude = old.latitude,
                        longitude = old.longitude,
                        exifIndexed = old.exifIndexed,
                        takenAtEpochMs = if (old.exifIndexed) old.takenAtEpochMs else entity.takenAtEpochMs,
                    )
                } else {
                    entity
                }
            }
            mediaDao.upsertAll(merged)
            pending.clear()
            onProgress(found)
        }

        while (pages < QUICK_MAX_PAGES) {
            val response = api.listLastModified(
                driveId = state.driveId,
                with = KDriveApi.FILE_WITH,
                limit = PAGE_SIZE,
                cursor = cursor,
            )
            response.requireSuccess()
            val items = response.data.orEmpty()
            if (items.isEmpty()) break

            var oldestSeenMs = Long.MAX_VALUE
            for (file in items) {
                if (!file.isSupportedMedia()) continue
                val tsSec = (file.lastModifiedAt ?: file.createdAt ?: 0L)
                val tsMs = if (tsSec > 0) tsSec * 1000L else 0L
                if (tsMs > 0 && tsMs < oldestSeenMs) oldestSeenMs = tsMs
                pending += file.toEntity(state.driveId, primaryFolderId)
                found++
                if (pending.size >= BATCH_SIZE) flush()
            }
            flush()
            pages++

            if (lastSync > 0 && oldestSeenMs < cutoffMs) break

            val next = response.cursor
            if (!response.hasMore || next.isNullOrBlank() || next == cursor) break
            cursor = next
        }

        flush()

        // Remove local rows for files that were deleted (moved to the trash) in
        // kDrive since the last scan. Best effort: a failure here must not make
        // the whole quick sync fail.
        runCatching {
            val completed = pruneTrashedMedia(
                driveId = state.driveId,
                selectedRoots = state.folderIds.ifEmpty { listOf(state.folderId) },
                cutoffSec = if (state.lastTrashSyncEpochMs > 0) {
                    (state.lastTrashSyncEpochMs - TRASH_CUTOFF_OVERLAP_MS) / 1000L
                } else {
                    0L
                },
            )
            if (completed) {
                authRepository.markTrashSyncedNow()
            }
        }

        authRepository.markSyncedNow()
        found
    }

    /**
     * Deletes local rows whose remote files are in the kDrive trash.
     *
     * Trash only lists deleted items at its root. When a folder is deleted, only
     * the folder itself is listed there, so its children are expanded explicitly
     * (bounded, to keep quick sync fast). Returns true when the scan covered the
     * whole relevant trash window and is safe to skip on the next quick sync.
     */
    private suspend fun pruneTrashedMedia(
        driveId: Int,
        selectedRoots: List<Long>,
        cutoffSec: Long,
    ): Boolean {
        val fileIds = LinkedHashSet<Long>()
        val rootsToClear = LinkedHashSet<Long>()
        val foldersToScan = ArrayDeque<Long>()
        val scannedFolders = HashSet<Long>()

        var completed = false
        var cursor: String? = null
        var pages = 0

        while (pages < TRASH_MAX_PAGES) {
            val response = api.listTrash(
                driveId = driveId,
                with = KDriveApi.FILE_WITH,
                limit = PAGE_SIZE,
                cursor = cursor,
            )
            response.requireSuccess()
            val items = response.data.orEmpty()
            if (items.isEmpty()) {
                completed = true
                break
            }

            var oldestDeletedAt = Long.MAX_VALUE
            var pageFullyDated = true
            for (item in items) {
                val deletedAt = item.deletedAt ?: 0L
                if (deletedAt > 0) {
                    if (deletedAt < oldestDeletedAt) oldestDeletedAt = deletedAt
                } else {
                    pageFullyDated = false
                }
                if (item.isDirectory()) {
                    if (item.id in selectedRoots) {
                        rootsToClear += item.id
                    } else {
                        foldersToScan += item.id
                    }
                } else {
                    fileIds += item.id
                }
            }
            pages++

            if (cutoffSec > 0 && pageFullyDated && oldestDeletedAt < cutoffSec) {
                completed = true
                break
            }

            val next = response.cursor
            if (!response.hasMore || next.isNullOrBlank() || next == cursor) {
                completed = true
                break
            }
            cursor = next
        }

        // Expand trashed folders so photos nested inside a deleted folder are
        // removed as well. Bounded: a pathological trash can never stall sync.
        var folderPages = 0
        var foldersVisited = 0
        var expansionTruncated = false
        while (foldersToScan.isNotEmpty()) {
            if (folderPages >= TRASH_FOLDER_MAX_PAGES || foldersVisited >= TRASH_FOLDER_MAX_FOLDERS) {
                expansionTruncated = true
                break
            }
            val folderId = foldersToScan.removeFirst()
            if (!scannedFolders.add(folderId)) continue
            foldersVisited++

            var childCursor: String? = null
            while (folderPages < TRASH_FOLDER_MAX_PAGES) {
                val response = api.listTrashedFolderFiles(
                    driveId = driveId,
                    fileId = folderId,
                    with = KDriveApi.FILE_WITH,
                    limit = PAGE_SIZE,
                    cursor = childCursor,
                )
                response.requireSuccess()
                val children = response.data.orEmpty()
                if (children.isEmpty()) break

                for (child in children) {
                    if (child.isDirectory()) {
                        if (child.id in selectedRoots) {
                            rootsToClear += child.id
                        } else {
                            foldersToScan += child.id
                        }
                    } else {
                        fileIds += child.id
                    }
                }
                folderPages++

                val next = response.cursor
                if (!response.hasMore || next.isNullOrBlank() || next == childCursor) break
                childCursor = next
            }
        }

        rootsToClear.forEach { rootId -> mediaDao.clearFolder(driveId, rootId) }

        fileIds.chunked(500).forEach { chunk ->
            mediaDao.deleteByIds(chunk.map { fileId -> "$driveId:$fileId" })
        }

        return completed && !expansionTruncated
    }

    suspend fun refreshCurrentFolder(onProgress: (found: Int) -> Unit = {}): Result<Int> {
        val state = authRepository.state.value
        if (!state.isSignedIn || state.driveId == 0) {
            return Result.failure(IllegalStateException("Not connected"))
        }
        // Fast path for large libraries: pick up recently modified files quickly.
        if (state.lastSyncEpochMs > 0) {
            return quickSyncRecent(onProgress)
        }
        return fullRefreshCurrentFolder(onProgress)
    }

    /** Full tree scan. Slower, but detects deletions/moves and does a complete resync. */
    suspend fun fullRefreshCurrentFolder(onProgress: (found: Int) -> Unit = {}): Result<Int> {
        val state = authRepository.state.value
        if (!state.isSignedIn || state.driveId == 0) {
            return Result.failure(IllegalStateException("Not connected"))
        }
        val folders = state.folderIds.ifEmpty { listOf(state.folderId) }
        var total = 0
        var lastFailure: Throwable? = null
        for ((index, folderId) in folders.withIndex()) {
            val result = syncFolder(state.driveId, folderId) { found ->
                onProgress(total + found)
            }
            if (result.isSuccess) {
                total += result.getOrDefault(0)
            } else {
                lastFailure = result.exceptionOrNull()
            }
        }
        // Remove media from folders that are no longer selected, but only after
        // a fully successful sync to avoid wiping the library on partial failures.
        // Also avoid wiping everything when sync returned nothing.
        if (lastFailure == null && total > 0) {
            runCatching { mediaDao.deleteFoldersNotIn(state.driveId, folders) }
        }

        return if (lastFailure != null && total == 0) {
            Result.failure(lastFailure!!)
        } else {
            if (lastFailure == null) authRepository.markSyncedNow()
            Result.success(total)
        }
    }

    /** Fetch every page of one directory listing, emitting each item as it arrives. */
    private suspend fun listChildren(
        driveId: Int,
        folderId: Long,
        depth: String?,
        maxPages: Int,
        onItem: suspend (KDriveFile) -> Unit,
    ) {
        var cursor: String? = null
        var pages = 0

        while (pages < maxPages) {
            val response = api.listFiles(
                driveId = driveId,
                folderId = folderId,
                depth = depth,
                limit = PAGE_SIZE,
                cursor = cursor,
            )
            response.requireSuccess()

            response.data.orEmpty().forEach { onItem(it) }
            pages++

            val next = response.cursor
            if (!response.hasMore || next.isNullOrBlank() || next == cursor) break
            cursor = next
        }
    }

    suspend fun exportExifBackupJson(): Result<String> = runCatching {
        val state = authRepository.state.value
        if (!state.isSignedIn || state.driveId == 0) error("Not connected")
        val items = mediaDao.getExifIndexed(state.driveId)
        val arr = org.json.JSONArray()
        for (e in items) {
            val o = org.json.JSONObject()
            o.put("fileId", e.fileId)
            o.put("takenAtEpochMs", e.takenAtEpochMs)
            if (e.latitude != null) o.put("latitude", e.latitude) else o.put("latitude", org.json.JSONObject.NULL)
            if (e.longitude != null) o.put("longitude", e.longitude) else o.put("longitude", org.json.JSONObject.NULL)
            arr.put(o)
        }
        val root = org.json.JSONObject()
        root.put("version", 1)
        root.put("driveId", state.driveId)
        root.put("exportedAtEpochMs", System.currentTimeMillis())
        root.put("count", items.size)
        root.put("items", arr)
        root.toString()
    }

    suspend fun restoreExifBackupJson(jsonText: String): Result<Int> = runCatching {
        val state = authRepository.state.value
        if (!state.isSignedIn || state.driveId == 0) error("Not connected")
        val root = org.json.JSONObject(jsonText)
        val backupDriveId = root.optInt("driveId", state.driveId)
        val arr = root.optJSONArray("items") ?: org.json.JSONArray()
        var applied = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val fileId = o.optLong("fileId", -1L)
            if (fileId <= 0) continue
            val takenAtEpochMs = o.optLong("takenAtEpochMs", 0L)
            if (takenAtEpochMs <= 0L) continue
            val lat = if (o.isNull("latitude")) null else o.optDouble("latitude").takeIf { !it.isNaN() }
            val lon = if (o.isNull("longitude")) null else o.optDouble("longitude").takeIf { !it.isNaN() }
            val id = "${state.driveId}:$fileId"
            val updated = mediaDao.applyExifBackup(id = id, latitude = lat, longitude = lon, takenAtEpochMs = takenAtEpochMs)
            if (updated > 0) applied++
        }
        applied
    }

    private fun <T> KDriveApiResponse<T>.requireSuccess() {
        if (!result.isNullOrBlank() && result != "success") {
            throw IllegalStateException(
                error?.description
                    ?: error?.code
                    ?: "kDrive API error ($result)",
            )
        }
    }

    private fun MediaEntity.toModel() = MediaItem(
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

    private fun KDriveFile.isDirectory(): Boolean = type.equals("dir", ignoreCase = true)

    private fun KDriveFile.isSupportedMedia(): Boolean {
        val ext = (extension ?: name.substringAfterLast('.', "")).lowercase()
        return ext in PHOTO_EXTENSIONS || ext in VIDEO_EXTENSIONS
    }

    private fun KDriveFile.toEntity(driveId: Int, folderId: Long): MediaEntity {
        val ext = (extension ?: name.substringAfterLast('.', "")).lowercase()
        val tsSec = (lastModifiedAt ?: createdAt ?: 0L)
        val takenAtMs = if (tsSec > 0) tsSec * 1000L else System.currentTimeMillis()
        return MediaEntity(
            id = "$driveId:$id",
            driveId = driveId,
            fileId = id,
            name = name,
            isVideo = ext in VIDEO_EXTENSIONS,
            takenAtEpochMs = takenAtMs,
            thumbnailUrl = KDriveApi.thumbnailUrl(driveId, id),
            previewUrl = KDriveApi.previewUrl(driveId, id),
            sizeBytes = size ?: 0L,
            isFavorite = isFavorite ?: false,
            folderId = folderId,
            latitude = null,
            longitude = null,
            exifIndexed = false,
        )
    }

    companion object {
        private const val BACKUP_FILE_NAME = "KDriveGallery-exif-backup.json"
        private const val PAGE_SIZE = 500
        private const val BATCH_SIZE = 250
        private const val MAX_PAGES = 200
        private const val QUICK_MAX_PAGES = 10
        private const val TRASH_MAX_PAGES = 10
        private const val TRASH_FOLDER_MAX_PAGES = 60
        private const val TRASH_FOLDER_MAX_FOLDERS = 40
        /** Re-scan a little overlapping window so a deletion near the boundary is never missed. */
        private const val TRASH_CUTOFF_OVERLAP_MS = 2L * 24L * 60L * 60L * 1000L
        private const val DISCOVERY_MAX_PAGES = 10
        private const val MAX_TOP_LEVEL_DIRS = 200
        private const val PHOTOS_FOLDER_NAME = "Photos"

        private val UNUSABLE_DRIVE_ROLES = setOf("none")

        private val PHOTO_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "heic", "heif", "webp", "gif", "dng", "tif", "tiff", "avif",
        )
        private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "mkv", "webm", "avi", "3gp")
    }
}
