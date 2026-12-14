package com.cloestro.kdrivegallery.ui.map

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.metadata.LocationIndexWorker
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadataRepository
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MapUiState(
    val isIndexing: Boolean = false,
    val indexedThisRun: Int = 0,
    val message: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModel(
    private val repository: MediaRepository,
    private val authRepository: AuthRepository,
    private val metadataRepository: PhotoMetadataRepository,
    private val appContext: Context,
    private val albumRepository: com.cloestro.kdrivegallery.data.repository.AlbumRepository,
) : ViewModel() {
    val authState = authRepository.state
    private val albumIdFlow = MutableStateFlow<String?>(null)

    val locatedItems: StateFlow<List<MediaItem>> = kotlinx.coroutines.flow.combine(albumIdFlow, authState) { a, s -> a to s }
        .flatMapLatest { (albumId, state) ->
            val customId = albumId?.removePrefix("custom:")?.toLongOrNull()
            when {
                customId != null -> albumRepository.observeAlbumLocatedMedia(customId)
                state.isSignedIn && state.driveId != 0 -> repository.observeLocated(state.driveId)
                else -> flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setAlbumScope(albumId: String?) {
        albumIdFlow.value = albumId
    }

    val locatedCount: StateFlow<Int> = authState
        .flatMapLatest { state ->
            if (state.isSignedIn && state.driveId != 0) repository.observeLocatedCount(state.driveId)
            else flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val pendingCount: StateFlow<Int> = authState
        .flatMapLatest { state ->
            if (state.isSignedIn && state.driveId != 0) repository.observePendingExifCount(state.driveId)
            else flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val workManager = WorkManager.getInstance(appContext)

    val isBackgroundIndexing: StateFlow<Boolean> = workManager
        .getWorkInfosForUniqueWorkFlow(LocationIndexWorker.UNIQUE_NAME)
        .map { infos -> infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState

    init {
        viewModelScope.launch {
            var wasRunning = false
            isBackgroundIndexing.collect { running ->
                if (wasRunning && !running) {
                    _uiState.value = _uiState.value.copy(message = null)
                }
                wasRunning = running
            }
        }
    }

    fun indexLocations() {
        val state = authState.value
        if (!state.isSignedIn || state.driveId == 0) return
        val wifiOnly = state.wifiOnlyMetadataScan
        LocationIndexWorker.enqueue(appContext, wifiOnly = wifiOnly)
        _uiState.value = MapUiState(
            isIndexing = false,
            message = if (wifiOnly) "Metadata scan queued (Wi-Fi only)…" else "Metadata scan running in background…",
        )
    }

    fun rescanLocations() {
        val state = authState.value
        if (!state.isSignedIn || state.driveId == 0) return
        viewModelScope.launch {
            repository.resetExifIndex(state.driveId)
            val wifiOnly = authRepository.state.value.wifiOnlyMetadataScan
            LocationIndexWorker.enqueue(appContext, wifiOnly = wifiOnly)
            _uiState.value = MapUiState(
                isIndexing = false,
                message = if (wifiOnly) "Rescan queued (Wi-Fi only)…" else "Rescanning photo metadata in background…",
            )
        }
    }
}
