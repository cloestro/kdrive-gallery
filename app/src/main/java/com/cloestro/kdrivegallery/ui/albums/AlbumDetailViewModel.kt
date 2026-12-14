package com.cloestro.kdrivegallery.ui.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.AlbumRepository
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AlbumDetailUiState(
    val title: String = "Album",
    val isCustom: Boolean = false,
    val canAddPhotos: Boolean = false,
    val isConfidential: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AlbumDetailViewModel(
    private val repository: MediaRepository,
    authRepository: AuthRepository,
    private val albumRepository: AlbumRepository,
) : ViewModel() {
    private val authState = authRepository.state
    private val albumIdFlow = MutableStateFlow<String?>(null)

    val state: StateFlow<AlbumDetailUiState> = albumIdFlow.flatMapLatest { id ->
        when {
            id == null -> flowOf(AlbumDetailUiState())
            id == "builtin:recents" -> flowOf(AlbumDetailUiState("Recents", isCustom = false, canAddPhotos = false))
            id == "builtin:favorites" -> flowOf(AlbumDetailUiState("Favorites", isCustom = false, canAddPhotos = false))
            id == "builtin:videos" -> flowOf(AlbumDetailUiState("Videos", isCustom = false, canAddPhotos = false))
            id.startsWith("custom:") -> {
                val longId = id.removePrefix("custom:").toLongOrNull()
                if (longId == null) flowOf(AlbumDetailUiState("Album"))
                else albumRepository.observeAlbum(longId).map { entity ->
                    AlbumDetailUiState(
                        title = entity?.name ?: "Album",
                        isCustom = true,
                        canAddPhotos = true,
                        isConfidential = entity?.isConfidential == true,
                    )
                }
            }
            else -> flowOf(AlbumDetailUiState("Album"))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumDetailUiState())

    val items: StateFlow<List<MediaItem>> = combine(albumIdFlow, authState) { id, auth -> id to auth }
        .flatMapLatest { (id, auth) ->
            when {
                id == null -> flowOf(emptyList())
                id == "builtin:recents" -> {
                    if (auth.isSignedIn && auth.driveId != 0) repository.observePhotos(auth.driveId, auth.folderId) else flowOf(emptyList())
                }
                id == "builtin:favorites" -> {
                    if (auth.isSignedIn && auth.driveId != 0) repository.observeFavorites(auth.driveId, auth.folderId) else flowOf(emptyList())
                }
                id == "builtin:videos" -> {
                    if (auth.isSignedIn && auth.driveId != 0) repository.observeVideos(auth.driveId, auth.folderId) else flowOf(emptyList())
                }
                id.startsWith("custom:") -> {
                    val longId = id.removePrefix("custom:").toLongOrNull() ?: return@flatMapLatest flowOf(emptyList())
                    albumRepository.observeAlbumMedia(longId)
                }
                else -> flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All photos available to pick from when adding to a custom album. */
    val allPhotos: StateFlow<List<MediaItem>> = authState.flatMapLatest { auth ->
        if (auth.isSignedIn && auth.driveId != 0) repository.observePhotos(auth.driveId, auth.folderId) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setAlbumId(id: String) {
        albumIdFlow.value = id
    }

    fun rename(name: String) {
        val id = customId() ?: return
        viewModelScope.launch { albumRepository.renameAlbum(id, name) }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = customId() ?: return
        viewModelScope.launch {
            albumRepository.deleteAlbum(id)
            onDeleted()
        }
    }

    fun addMedia(mediaIds: List<String>) {
        val id = customId() ?: return
        viewModelScope.launch { albumRepository.addMedia(id, mediaIds) }
    }

    fun removeMedia(mediaIds: List<String>) {
        val id = customId() ?: return
        viewModelScope.launch { albumRepository.removeMedia(id, mediaIds) }
    }

    fun setConfidential(confidential: Boolean) {
        val id = customId() ?: return
        viewModelScope.launch { albumRepository.setConfidential(id, confidential) }
    }

    private fun customId(): Long? = albumIdFlow.value?.removePrefix("custom:")?.toLongOrNull()
}
