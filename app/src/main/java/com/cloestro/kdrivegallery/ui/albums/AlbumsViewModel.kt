package com.cloestro.kdrivegallery.ui.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class AlbumsViewModel(
    repository: MediaRepository,
    authRepository: AuthRepository,
) : ViewModel() {
    val authState = authRepository.state

    val favorites: StateFlow<List<MediaItem>> = authState
        .flatMapLatest { s ->
            if (s.isSignedIn && s.driveId != 0) repository.observeFavorites(s.driveId, s.folderId)
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val videos: StateFlow<List<MediaItem>> = authState
        .flatMapLatest { s ->
            if (s.isSignedIn && s.driveId != 0) repository.observeVideos(s.driveId, s.folderId)
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val all: StateFlow<List<MediaItem>> = authState
        .flatMapLatest { s ->
            if (s.isSignedIn && s.driveId != 0) repository.observePhotos(s.driveId, s.folderId)
            else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
