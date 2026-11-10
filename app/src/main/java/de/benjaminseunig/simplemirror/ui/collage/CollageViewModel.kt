package de.benjaminseunig.simplemirror.ui.collage

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.benjaminseunig.simplemirror.collage.CellCrop
import de.benjaminseunig.simplemirror.collage.CollageLayout
import de.benjaminseunig.simplemirror.collage.CollageSettings
import de.benjaminseunig.simplemirror.collage.LayoutCatalog
import de.benjaminseunig.simplemirror.collage.toBundle
import de.benjaminseunig.simplemirror.collage.toCollageSettings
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

data class CollageUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    /** Vorschau-Bitmaps (≤ 1024 px), in derselben Reihenfolge wie [CollageSettings.photos]. */
    val photos: List<Bitmap> = emptyList(),
    val settings: CollageSettings = CollageSettings(),
    val selectedCell: Int? = null,
) {
    val layout: CollageLayout? get() = settings.layout
    val availableLayouts: List<CollageLayout> get() = LayoutCatalog.forPhotoCount(photos.size)
}

sealed interface CollageEvent {
    data class OpenPhotos(val uris: List<Uri>) : CollageEvent
    data object Close : CollageEvent
    data class SelectLayout(val id: String) : CollageEvent

    /** null hebt die Auswahl auf. */
    data class SelectCell(val index: Int?) : CollageEvent
    data class UpdateCellTransform(val index: Int, val crop: CellCrop) : CollageEvent
}

sealed interface CollageMessage {
    /** Einzelne Fotos waren nicht lesbar; die Collage wurde mit den übrigen geöffnet (SPEC 9). */
    data class PhotosSkipped(val count: Int) : CollageMessage

    /** Weniger als zwei lesbare Fotos – keine Collage möglich. */
    data object NotEnoughPhotos : CollageMessage
}

class CollageViewModel(
    private val repository: ImageRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(CollageUiState())
    val state: StateFlow<CollageUiState> = _state.asStateFlow()

    private val _messages = Channel<CollageMessage>(Channel.BUFFERED)
    val messages: Flow<CollageMessage> = _messages.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        // Nach Prozess-Tod: Fotos liegen noch im Cache, nur die Bitmaps werden neu dekodiert.
        savedState.get<Bundle>(KEY_SETTINGS)?.toCollageSettings()?.takeIf { it.photos.isNotEmpty() }?.let { settings ->
            _state.update { it.copy(isOpen = true, isLoading = true, settings = settings) }
            load { settings.photos.map { File(it.path) } to 0 }
        }
    }

    fun onEvent(event: CollageEvent) {
        when (event) {
            is CollageEvent.OpenPhotos -> {
                _state.update { it.copy(isLoading = true) }
                load {
                    val files = repository.importCollage(event.uris)
                    files to event.uris.size - files.size
                }
            }
            CollageEvent.Close -> {
                loadJob?.cancel()
                savedState.remove<Bundle>(KEY_SETTINGS)
                _state.value = CollageUiState()
            }
            is CollageEvent.SelectLayout -> updateSettings { it.withLayout(event.id) }
            is CollageEvent.SelectCell -> _state.update { it.copy(selectedCell = event.index) }
            is CollageEvent.UpdateCellTransform -> updateSettings { it.withCrop(event.index, event.crop) }
        }
    }

    private fun updateSettings(transform: (CollageSettings) -> CollageSettings) {
        val settings = transform(_state.value.settings)
        savedState[KEY_SETTINGS] = settings.toBundle()
        _state.update { it.copy(settings = settings) }
    }

    /** [source] liefert die Dateien und die Zahl bereits beim Kopieren übersprungener Fotos. */
    private fun load(source: suspend () -> Pair<List<File>, Int>) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val (files, skippedOnImport) = source()
                val decoded = files.mapNotNull { file ->
                    runCatching { file to repository.decodeScaled(file, ImageRepository.COLLAGE_PREVIEW_MAX_EDGE) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrNull()
                }
                val skipped = skippedOnImport + files.size - decoded.size
                if (decoded.size < LayoutCatalog.MIN_PHOTOS) {
                    savedState.remove<Bundle>(KEY_SETTINGS)
                    _state.value = CollageUiState()
                    _messages.send(CollageMessage.NotEnoughPhotos)
                    return@launch
                }
                val previous = _state.value.settings
                val paths = decoded.map { it.first.path }
                // Beim Wiederherstellen bleiben Ausschnitte und Layout erhalten, bei neuer Auswahl nicht.
                val settings = if (previous.photos.map { it.path } == paths) {
                    previous
                } else {
                    previous.withPhotos(paths).copy(layoutId = null)
                }
                savedState[KEY_SETTINGS] = settings.toBundle()
                _state.value = CollageUiState(isOpen = true, photos = decoded.map { it.second }, settings = settings)
                if (skipped > 0) _messages.send(CollageMessage.PhotosSkipped(skipped))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                savedState.remove<Bundle>(KEY_SETTINGS)
                _state.value = CollageUiState()
                _messages.send(CollageMessage.NotEnoughPhotos)
            }
        }
    }

    private companion object {
        const val KEY_SETTINGS = "collage_settings"
    }
}
