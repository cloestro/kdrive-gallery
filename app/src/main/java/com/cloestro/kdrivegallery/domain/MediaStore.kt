package com.cloestro.kdrivegallery.domain

import com.cloestro.kdrivegallery.data.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Simple in-memory store for the initial scaffold.
 * Replace with a ViewModel + Room-backed repository.
 */
class MediaStore {
    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items.asStateFlow()

    fun setItems(items: List<MediaItem>) {
        _items.value = items
    }
}
