package com.cloestro.kdrivegallery.data.auth

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores Infomaniak credentials and the selected drive/folder.
 *
 * Infomaniak currently only exposes the kDrive `drive` scope to personal API
 * tokens (and to manually authorised OAuth clients). A normal third-party
 * OAuth2 application receives identity scopes only, so the app uses an
 * encrypted personal API token while discovering the drive and folder for the
 * user automatically.
 */
class AuthRepository(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "auth",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    fun accessToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

    fun isSignedIn(): Boolean = !accessToken().isNullOrBlank()

    fun currentDriveId(): Int = prefs.getInt(KEY_DRIVE_ID, 0)

    fun currentFolderId(): Long = prefs.getLong(KEY_FOLDER_ID, 1L)

    /** Store a personal API token without touching the current selection. */
    fun setToken(token: String) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, token.trim())
            .putString(KEY_MODE, MODE_TOKEN)
            .apply()
        _state.value = readState()
    }

    /** Persist the drive/folder chosen during onboarding or in the folder picker. */
    fun setSelection(
        driveId: Int,
        driveName: String?,
        folderId: Long,
        folderName: String?,
    ) {
        setFolderSelection(driveId, driveName, listOf(com.cloestro.kdrivegallery.data.model.FolderRef(folderId, folderName ?: "Folder")))
    }

    /** Persist one or more selected root folders. */
    fun setFolderSelection(
        driveId: Int,
        driveName: String?,
        folders: List<com.cloestro.kdrivegallery.data.model.FolderRef>,
    ) {
        val safe = folders.ifEmpty { listOf(com.cloestro.kdrivegallery.data.model.FolderRef(1L, "Root")) }
        val ids = safe.map { it.id }.distinct()
        val names = safe.map { it.name }
        prefs.edit()
            .putInt(KEY_DRIVE_ID, driveId)
            .putString(KEY_DRIVE_NAME, driveName)
            .putLong(KEY_FOLDER_ID, ids.first())
            .putString(KEY_FOLDER_NAME, names.first())
            .putString(KEY_FOLDER_IDS, ids.joinToString(","))
            .putString(KEY_FOLDER_NAMES, names.joinToString("|||"))
            .apply()
        _state.value = readState()
    }

    fun markSyncedNow() {
        prefs.edit().putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis()).apply()
        _state.value = readState()
    }

    /**
     * Records that the trash was scanned far enough back to cover every deletion
     * that is still retained by kDrive. Quick sync uses this to avoid walking the
     * whole trash every time.
     */
    fun markTrashSyncedNow() {
        prefs.edit().putLong(KEY_LAST_TRASH_SYNC_MS, System.currentTimeMillis()).apply()
        _state.value = readState()
    }

    fun setWifiOnlyMetadataScan(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY_METADATA_SCAN, enabled).apply()
        _state.value = readState()
    }

    fun signOut() {
        prefs.edit().clear().apply()
        _state.value = readState()
    }

    private fun readState(): AuthState {
        val token = prefs.getString(KEY_ACCESS_TOKEN, null)
        val folderId = prefs.getLong(KEY_FOLDER_ID, 1L)
        val folderName = prefs.getString(KEY_FOLDER_NAME, null)
        val folderIds = prefs.getString(KEY_FOLDER_IDS, null)
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(folderId)
        val folderNames = prefs.getString(KEY_FOLDER_NAMES, null)
            ?.split("|||")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(folderName ?: "Root")
        return AuthState(
            isSignedIn = !token.isNullOrBlank(),
            driveId = prefs.getInt(KEY_DRIVE_ID, 0),
            driveName = prefs.getString(KEY_DRIVE_NAME, null),
            folderId = folderIds.first(),
            folderName = folderNames.first(),
            folderIds = folderIds,
            folderNames = folderNames,
            mode = prefs.getString(KEY_MODE, MODE_TOKEN) ?: MODE_TOKEN,
            lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L),
            lastTrashSyncEpochMs = prefs.getLong(KEY_LAST_TRASH_SYNC_MS, 0L),
            wifiOnlyMetadataScan = prefs.getBoolean(KEY_WIFI_ONLY_METADATA_SCAN, false),
        )
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_DRIVE_ID = "drive_id"
        private const val KEY_DRIVE_NAME = "drive_name"
        private const val KEY_FOLDER_ID = "folder_id"
        private const val KEY_FOLDER_NAME = "folder_name"
        private const val KEY_FOLDER_IDS = "folder_ids"
        private const val KEY_FOLDER_NAMES = "folder_names"
        private const val KEY_MODE = "mode"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_LAST_TRASH_SYNC_MS = "last_trash_sync_ms"
        private const val KEY_WIFI_ONLY_METADATA_SCAN = "wifi_only_metadata_scan"
        const val MODE_TOKEN = "token"
    }
}

data class AuthState(
    val isSignedIn: Boolean = false,
    val driveId: Int = 0,
    val driveName: String? = null,
    val folderId: Long = 1L,
    val folderName: String? = null,
    val folderIds: List<Long> = listOf(1L),
    val folderNames: List<String> = listOf("Root"),
    val mode: String = AuthRepository.MODE_TOKEN,
    val lastSyncEpochMs: Long = 0L,
    val lastTrashSyncEpochMs: Long = 0L,
    val wifiOnlyMetadataScan: Boolean = false,
)
