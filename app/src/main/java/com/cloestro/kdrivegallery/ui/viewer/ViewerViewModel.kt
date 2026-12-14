package com.cloestro.kdrivegallery.ui.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadata
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadataRepository
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.AlbumRepository
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class ViewerViewModel(
    private val repository: MediaRepository,
    authRepository: AuthRepository,
    private val metadataRepository: PhotoMetadataRepository,
    private val albumRepository: AlbumRepository,
) : ViewModel() {

    private val authState = authRepository.state

    /** Every item in the current drive/folder, used for swiping and the filmstrip. */
    val items: StateFlow<List<MediaItem>> = authState
        .flatMapLatest { state ->
            if (state.isSignedIn && state.driveId != 0) {
                repository.observePhotos(state.driveId, state.folderId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun itemsForAlbum(albumId: String?): Flow<List<MediaItem>> {
        if (albumId.isNullOrBlank()) return items
        return when {
            albumId == "builtin:recents" -> authState.flatMapLatest { s ->
                if (s.isSignedIn && s.driveId != 0) repository.observePhotos(s.driveId, s.folderId) else flowOf(emptyList())
            }
            albumId == "builtin:favorites" -> authState.flatMapLatest { s ->
                if (s.isSignedIn && s.driveId != 0) repository.observeFavorites(s.driveId, s.folderId) else flowOf(emptyList())
            }
            albumId == "builtin:videos" -> authState.flatMapLatest { s ->
                if (s.isSignedIn && s.driveId != 0) repository.observeVideos(s.driveId, s.folderId) else flowOf(emptyList())
            }
            albumId.startsWith("custom:") -> {
                val id = albumId.removePrefix("custom:").toLongOrNull() ?: return flowOf(emptyList())
                albumRepository.observeAlbumMedia(id)
            }
            else -> items
        }
    }

    suspend fun load(id: String): MediaItem? = repository.getById(id)

    suspend fun metadataFor(item: MediaItem): PhotoMetadata = metadataRepository.metadataFor(item)
}
