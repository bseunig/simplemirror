package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.Param
import de.benjaminseunig.simplemirror.effect.Side
import de.benjaminseunig.simplemirror.effect.TunnelParam
import de.benjaminseunig.simplemirror.effect.toBundle
import de.benjaminseunig.simplemirror.effect.toEffectSettings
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
    val thumbnail: Bitmap? = null,
    val settings: EffectSettings = EffectSettings(),
)

sealed interface EditorEvent {
    data class OpenImage(val uri: Uri) : EditorEvent
    data object Close : EditorEvent
    data class SelectEffect(val type: EffectType) : EditorEvent

    /** Position von Achse bzw. Zentrum, normiert 0..1; null lässt die Koordinate unverändert. */
    data class UpdatePosition(val x: Float? = null, val y: Float? = null) : EditorEvent

    /** Vorlage-Seite je Achse; null lässt die Seite unverändert. */
    data class UpdateTemplate(val x: Side? = null, val y: Side? = null) : EditorEvent
    data class UpdateParam(val param: Param, val value: Float) : EditorEvent
    data class ToggleTunnel(val enabled: Boolean) : EditorEvent
    data class UpdateTunnel(val param: TunnelParam, val value: Float) : EditorEvent

    /** Ziehen auf der Vorschau: Position des Musters bzw. Tunnelzentrum, normiert 0..1. */
    data class DragTo(val x: Float, val y: Float) : EditorEvent
    data object Reset : EditorEvent
}

enum class EditorMessage { DecodeFailed }

class EditorViewModel(
    private val repository: ImageRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(
        EditorUiState(settings = savedState.get<Bundle>(KEY_SETTINGS)?.toEffectSettings() ?: EffectSettings()),
    )
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _messages = Channel<EditorMessage>(Channel.BUFFERED)
    val messages: Flow<EditorMessage> = _messages.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        // Nach Prozess-Tod: Quelle liegt noch im Cache, nur die Bitmap wird neu dekodiert.
        savedState.get<String>(KEY_SOURCE)?.let { path ->
            _state.update { it.copy(isOpen = true, isLoading = true) }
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
                _state.update { EditorUiState(settings = it.settings) }
            }
            is EditorEvent.SelectEffect -> updateSettings { it.copy(type = event.type) }
            is EditorEvent.UpdatePosition -> updateSettings { it.withPosition(event.x, event.y) }
            is EditorEvent.UpdateTemplate -> updateSettings { it.withTemplate(event.x, event.y) }
            is EditorEvent.UpdateParam -> updateSettings { it.withParam(event.param, event.value) }
            is EditorEvent.ToggleTunnel -> updateSettings { it.withTunnelEnabled(event.enabled) }
            is EditorEvent.UpdateTunnel -> updateSettings { it.withTunnel(event.param, event.value) }
            is EditorEvent.DragTo -> updateSettings { it.withDragPosition(event.x, event.y) }
            EditorEvent.Reset -> updateSettings { it.resetCurrent() }
        }
    }

    private fun updateSettings(transform: (EffectSettings) -> EffectSettings) {
        val settings = transform(_state.value.settings)
        savedState[KEY_SETTINGS] = settings.toBundle()
        _state.update { it.copy(settings = settings) }
    }

    private fun load(source: suspend () -> File) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val file = source()
                val preview = repository.decodeScaled(file, ImageRepository.PREVIEW_MAX_EDGE)
                val thumbnail = repository.decodeScaled(file, ImageRepository.THUMBNAIL_MAX_EDGE)
                savedState[KEY_SOURCE] = file.path
                _state.update { it.copy(isOpen = true, isLoading = false, preview = preview, thumbnail = thumbnail) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                savedState.remove<String>(KEY_SOURCE)
                _state.update { EditorUiState(settings = it.settings) }
                _messages.send(EditorMessage.DecodeFailed)
            }
        }
    }

    private companion object {
        const val KEY_SOURCE = "source_path"
        const val KEY_SETTINGS = "effect_settings"
    }
}
