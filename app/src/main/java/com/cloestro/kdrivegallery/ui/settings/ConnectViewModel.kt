package com.cloestro.kdrivegallery.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cloestro.kdrivegallery.data.api.userMessage
import com.cloestro.kdrivegallery.data.model.ConnectionInfo
import com.cloestro.kdrivegallery.data.repository.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ConnectUiState(
    val isConnecting: Boolean = false,
    val error: String? = null,
    val info: String? = null,
)

class ConnectViewModel(
    private val repository: MediaRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ConnectUiState())
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    fun connect(token: String) {
        if (token.isBlank()) return
        runDiscovery { repository.connectWithToken(token.trim()) }
    }

    fun rediscover() {
        runDiscovery { repository.rediscoverSelection() }
    }

    suspend fun exportExifJson(): Result<String> = repository.exportExifBackupJson()

    fun restoreExifJson(json: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.value = ConnectUiState(isConnecting = true, info = "Restoring EXIF data…")
            repository.restoreExifBackupJson(json).fold(
                onSuccess = { count -> _uiState.value = ConnectUiState(info = "EXIF backup restored ($count photos updated). Sync photos first if nothing was updated.") },
                onFailure = { e -> _uiState.value = ConnectUiState(error = e.userMessage()) },
            )
        }
    }

    fun showInfo(msg: String) { _uiState.value = ConnectUiState(info = msg) }
    fun showError(msg: String) { _uiState.value = ConnectUiState(error = msg) }

    fun clearMessages() {
        _uiState.value = ConnectUiState()
    }

    private fun runDiscovery(block: suspend () -> Result<ConnectionInfo>) {
        viewModelScope.launch {
            _uiState.value = ConnectUiState(isConnecting = true)
            block().fold(
                onSuccess = { result -> _uiState.value = ConnectUiState(info = result.toMessage()) },
                onFailure = { error -> _uiState.value = ConnectUiState(error = error.userMessage()) },
            )
        }
    }

    private fun ConnectionInfo.toMessage(): String =
        if (foundPhotosFolder) {
            "Connected to ${drive.name}. Using the top-level \"${folder.name}\" folder."
        } else {
            "Connected to ${drive.name}. No top-level \"Photos\" folder was found, so the drive root is selected."
        }
}
