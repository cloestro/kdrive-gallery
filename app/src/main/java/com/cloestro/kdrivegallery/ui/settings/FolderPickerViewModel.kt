package com.cloestro.kdrivegallery.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.api.KDriveApi
import com.cloestro.kdrivegallery.data.api.userMessage
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.auth.AuthState
import com.cloestro.kdrivegallery.data.model.DriveRef
import com.cloestro.kdrivegallery.data.model.FolderRef
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FolderPickerUiState(
    val currentFolder: FolderRef = FolderRef(KDriveApi.ROOT_FOLDER_ID, "Root"),
    val isLoading: Boolean = false,
    val error: String? = null,
    val folders: List<FolderRef> = emptyList(),
    val canGoUp: Boolean = false,
    val selected: List<FolderRef> = emptyList(),
    val drives: List<DriveRef> = emptyList(),
    val drivesLoading: Boolean = false,
)

class FolderPickerViewModel(
    private val repository: MediaRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.state

    private val _uiState = MutableStateFlow(FolderPickerUiState())
    val uiState: StateFlow<FolderPickerUiState> = _uiState.asStateFlow()

    private val parents = ArrayDeque<FolderRef>()

    init {
        val auth = authRepository.state.value
        val initial = auth.folderIds.zip(auth.folderNames).map { (id, name) -> FolderRef(id, name) }
        _uiState.value = _uiState.value.copy(selected = initial)
        loadDrives()
        load(FolderRef(KDriveApi.ROOT_FOLDER_ID, "Root"))
    }

    fun loadDrives() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(drivesLoading = true)
            repository.discoverDrives().fold(
                onSuccess = { drives ->
                    _uiState.value = _uiState.value.copy(drives = drives, drivesLoading = false)
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(drivesLoading = false, error = e.userMessage())
                },
            )
        }
    }

    fun selectDrive(drive: DriveRef) {
        val current = authRepository.state.value
        if (current.driveId == drive.id) return
        // Switch drive; reset folder browsing/selection.
        authRepository.setFolderSelection(
            driveId = drive.id,
            driveName = drive.name,
            folders = listOf(FolderRef(KDriveApi.ROOT_FOLDER_ID, "Root")),
        )
        parents.clear()
        _uiState.value = _uiState.value.copy(
            selected = emptyList(),
            currentFolder = FolderRef(KDriveApi.ROOT_FOLDER_ID, "Root"),
            folders = emptyList(),
            error = null,
        )
        load(FolderRef(KDriveApi.ROOT_FOLDER_ID, "Root"), driveIdOverride = drive.id)
    }

    fun open(folder: FolderRef) {
        if (_uiState.value.isLoading) return
        parents.addLast(_uiState.value.currentFolder)
        load(folder)
    }

    fun goUp() {
        if (_uiState.value.isLoading || parents.isEmpty()) return
        load(parents.removeLast())
    }

    fun toggleSelection(folder: FolderRef) {
        val current = _uiState.value.selected.toMutableList()
        val idx = current.indexOfFirst { it.id == folder.id }
        if (idx >= 0) current.removeAt(idx) else current.add(folder)
        _uiState.value = _uiState.value.copy(selected = current)
    }

    fun isSelected(folderId: Long): Boolean =
        _uiState.value.selected.any { it.id == folderId }

    /** Persist the currently selected folders (or the current folder if none selected). */
    fun saveSelection() {
        val state = authRepository.state.value
        if (state.driveId == 0) return
        val selected = _uiState.value.selected.ifEmpty { listOf(_uiState.value.currentFolder) }
        authRepository.setFolderSelection(
            driveId = state.driveId,
            driveName = state.driveName,
            folders = selected,
        )
    }

    /** Backward-compatible: use the current folder only. */
    fun selectCurrent() {
        val state = authRepository.state.value
        if (state.driveId == 0) return
        val folder = _uiState.value.currentFolder
        _uiState.value = _uiState.value.copy(selected = listOf(folder))
        authRepository.setFolderSelection(
            driveId = state.driveId,
            driveName = state.driveName,
            folders = listOf(folder),
        )
    }

    private fun load(folder: FolderRef, driveIdOverride: Int? = null) {
        val state = authRepository.state.value
        val driveId = driveIdOverride ?: state.driveId
        if (driveId == 0) {
            _uiState.value = _uiState.value.copy(
                currentFolder = folder,
                canGoUp = parents.isNotEmpty(),
                error = "Select a drive first.",
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            currentFolder = folder,
            isLoading = true,
            error = null,
            folders = emptyList(),
            canGoUp = parents.isNotEmpty(),
        )

        viewModelScope.launch {
            repository.listFolders(driveId, folder.id).fold(
                onSuccess = { folders ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        folders = folders,
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = error.userMessage(),
                    )
                },
            )
        }
    }
}
