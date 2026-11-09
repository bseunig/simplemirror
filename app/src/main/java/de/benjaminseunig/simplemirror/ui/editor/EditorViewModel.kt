package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.benjaminseunig.simplemirror.image.ImageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class EditorUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val preview: Bitmap? = null,
)

sealed interface EditorEvent {
    data class OpenImage(val uri: Uri) : EditorEvent
    data object Close : EditorEvent
}

enum class EditorMessage { DecodeFailed }

class EditorViewModel(
    private val repository: ImageRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _messages = Channel<EditorMessage>(Channel.BUFFERED)
    val messages: Flow<EditorMessage> = _messages.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        // Nach Prozess-Tod: Quelle liegt noch im Cache, nur die Bitmap wird neu dekodiert.
        savedState.get<String>(KEY_SOURCE)?.let { path ->
            _state.value = EditorUiState(isOpen = true, isLoading = true)
            load { File(path) }
        }
    }

    fun onEvent(event: EditorEvent) {
        when (event) {
            is EditorEvent.OpenImage -> {
                _state.update { it.copy(isLoading = true) }
                load { repository.importSource(event.uri) }
            }
            EditorEvent.Close -> {
                loadJob?.cancel()
                savedState.remove<String>(KEY_SOURCE)
                _state.value = EditorUiState()
            }
        }
    }

    private fun load(source: suspend () -> File) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val file = source()
                val bitmap = repository.decodeScaled(file, ImageRepository.PREVIEW_MAX_EDGE)
                savedState[KEY_SOURCE] = file.path
                _state.value = EditorUiState(isOpen = true, preview = bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                savedState.remove<String>(KEY_SOURCE)
                _state.value = EditorUiState()
                _messages.send(EditorMessage.DecodeFailed)
            }
        }
    }

    private companion object {
        const val KEY_SOURCE = "source_path"
    }
}
