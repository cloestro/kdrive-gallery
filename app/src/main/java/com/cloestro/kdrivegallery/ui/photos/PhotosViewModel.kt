package com.cloestro.kdrivegallery.ui.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.api.userMessage
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.auth.AuthState
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PhotosUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val syncedCount: Int? = null,
    val progressMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PhotosViewModel(
    private val repository: MediaRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val authState: StateFlow<AuthState> = authRepository.state

    val items: StateFlow<List<MediaItem>> = authState
        .flatMapLatest { state ->
            if (state.isSignedIn && state.driveId != 0) {
                repository.observePhotos(state.driveId, state.folderId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(PhotosUiState())
    val uiState: StateFlow<PhotosUiState> = _uiState

    private var lastSyncedDrive: Int? = null
    private var lastSyncedFolders: List<Long>? = null

    /** Sync on first launch or when the selected drive/folder changed. */
    fun autoRefresh() {
        val state = authState.value
        if (!state.isSignedIn || state.driveId == 0) return
        val folders = state.folderIds.ifEmpty { listOf(state.folderId) }
        if (state.driveId == lastSyncedDrive && folders == lastSyncedFolders) return
        refresh()
    }

    fun refresh() {
        val state = authState.value
        if (!state.isSignedIn || state.driveId == 0) return
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null,
                progressMessage = "Looking for photos…",
            )
            val result = repository.refreshCurrentFolder { found ->
                _uiState.value = _uiState.value.copy(
                    progressMessage = "Syncing photos… $found found",
                )
            }
            if (result.isSuccess) {
                lastSyncedDrive = state.driveId
                lastSyncedFolders = state.folderIds.ifEmpty { listOf(state.folderId) }
            }
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                error = result.exceptionOrNull()?.userMessage(),
                syncedCount = result.getOrNull(),
                progressMessage = null,
            )
        }
    }
}
