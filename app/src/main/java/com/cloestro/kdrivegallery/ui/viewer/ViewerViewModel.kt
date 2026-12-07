package com.cloestro.kdrivegallery.ui.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.auth.AuthRepository
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadata
import com.cloestro.kdrivegallery.data.metadata.PhotoMetadataRepository
import com.cloestro.kdrivegallery.data.model.MediaItem
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
) : ViewModel() {

    /** Every item in the current drive/folder, used for swiping and the filmstrip. */
    val items: StateFlow<List<MediaItem>> = authRepository.state
        .flatMapLatest { state ->
            if (state.isSignedIn && state.driveId != 0) {
                repository.observePhotos(state.driveId, state.folderId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun load(id: String): MediaItem? = repository.getById(id)

    suspend fun metadataFor(item: MediaItem): PhotoMetadata = metadataRepository.metadataFor(item)
}
