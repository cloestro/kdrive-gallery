package com.cloestro.kdrivegallery.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cloestro.kdrivegallery.AppContainer
import com.cloestro.kdrivegallery.ui.albums.AlbumsViewModel
import com.cloestro.kdrivegallery.ui.map.MapViewModel
import com.cloestro.kdrivegallery.ui.photos.PhotosViewModel
import com.cloestro.kdrivegallery.ui.search.SearchViewModel
import com.cloestro.kdrivegallery.ui.settings.ConnectViewModel
import com.cloestro.kdrivegallery.ui.settings.FolderPickerViewModel
import com.cloestro.kdrivegallery.ui.viewer.ViewerViewModel

fun appViewModelFactory(container: AppContainer, context: android.content.Context): ViewModelProvider.Factory = viewModelFactory {
    initializer { PhotosViewModel(container.mediaRepository, container.authRepository) }
    initializer { AlbumsViewModel(container.mediaRepository, container.authRepository) }
    initializer { SearchViewModel(container.mediaRepository, container.authRepository) }
    initializer { MapViewModel(container.mediaRepository, container.authRepository, container.metadataRepository, context.applicationContext) }
    initializer {
        ViewerViewModel(container.mediaRepository, container.authRepository, container.metadataRepository)
    }
    initializer { ConnectViewModel(container.mediaRepository) }
    initializer { FolderPickerViewModel(container.mediaRepository, container.authRepository) }
}
