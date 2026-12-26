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
import de.benjaminseunig.simplemirror.image.EXPORT_PREFIX_MIRROR
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.image.PixelSize
import de.benjaminseunig.simplemirror.image.exportFileName
import de.benjaminseunig.simplemirror.render.MirrorExporter
import de.benjaminseunig.simplemirror.render.toShaderUniforms
import de.benjaminseunig.simplemirror.ui.SaveFailure
import de.benjaminseunig.simplemirror.ui.toSaveFailure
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
import java.time.LocalDateTime

data class EditorUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val preview: Bitmap? = null,
    val thumbnail: Bitmap? = null,
    val settings: EffectSettings = EffectSettings(),
    /** Stand beim Öffnen bzw. beim letzten Speichern. */
    val baseline: EffectSettings = settings,
    /** Fortschritt 0..1 während des Exports, sonst null. */
    val exportProgress: Float? = null,
) {
    val isExporting: Boolean get() = exportProgress != null
    val hasUnsavedChanges: Boolean get() = settings != baseline
}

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
    data object Save : EditorEvent
}

sealed interface EditorMessage {
    data object DecodeFailed : EditorMessage

    /** [reducedTo] ist gesetzt, wenn die GPU nur eine kleinere Auflösung geschafft hat. */
    data class Saved(val reducedTo: PixelSize?) : EditorMessage
    data class SaveFailed(val reason: SaveFailure) : EditorMessage
}


class EditorViewModel(
    private val repository: ImageRepository,
    private val exporter: MirrorExporter,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(
        EditorUiState(settings = savedState.get<Bundle>(KEY_SETTINGS)?.toEffectSettings() ?: EffectSettings()),
    )
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _messages = Channel<EditorMessage>(Channel.BUFFERED)
    val messages: Flow<EditorMessage> = _messages.receiveAsFlow()

    private var loadJob: Job? = null
    private var exportJob: Job? = null

    init {
        // Nach Prozess-Tod: Quelle liegt noch im Cache, nur die Bitmap wird neu dekodiert.
        val path = savedState.get<String>(KEY_SOURCE)
        if (path != null) {
            val baseline = savedState.get<Bundle>(KEY_BASELINE)?.toEffectSettings()
                ?: _state.value.settings.also { savedState[KEY_BASELINE] = it.toBundle() }
            _state.update { it.copy(isOpen = true, isLoading = true, baseline = baseline) }
            load { File(path) }
        } else {
            // Reste einer Sitzung, die ohne Schließen endete (z. B. App aus der Übersicht gewischt).
            clearCache()
        }
    }

    fun onEvent(event: EditorEvent) {
        when (event) {
            is EditorEvent.OpenImage -> {
                setBaseline(_state.value.settings)
                _state.update { it.copy(isLoading = true) }
                load {
                    // Ein laufender Export liest noch die alte Quelle, die der Import löscht.
                    exportJob?.join()
                    repository.importSource(event.uri)
                }
            }
            EditorEvent.Close -> {
                savedState.remove<String>(KEY_SOURCE)
                savedState.remove<Bundle>(KEY_BASELINE)
                _state.update { EditorUiState(settings = it.settings, exportProgress = it.exportProgress) }
                clearCache()
            }
            EditorEvent.Save -> save()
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

    private fun setBaseline(settings: EffectSettings) {
        savedState[KEY_BASELINE] = settings.toBundle()
        _state.update { it.copy(baseline = settings) }
    }

    private fun load(source: suspend () -> File) {
        val running = loadJob
        running?.cancel()
        loadJob = viewModelScope.launch {
            // Ein abgebrochenes Aufräumen darf die neue Quelle nicht mehr erwischen.
            running?.join()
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
                savedState.remove<Bundle>(KEY_BASELINE)
                _state.update { EditorUiState(settings = it.settings, exportProgress = it.exportProgress) }
                repository.clearSource()
                _messages.send(EditorMessage.DecodeFailed)
            }
        }
    }

    /** Löscht die Foto-Kopie im Cache, sobald kein Export sie mehr liest. Ein neues Foto bricht das ab. */
    private fun clearCache() {
        val running = loadJob
        running?.cancel()
        loadJob = viewModelScope.launch {
            running?.join()
            exportJob?.join()
            repository.clearSource()
        }
    }

    private fun save() {
        val path = savedState.get<String>(KEY_SOURCE) ?: return
        if (_state.value.isExporting) return
        // Momentaufnahme: Weiterbearbeiten während des Exports verändert das gespeicherte Bild nicht.
        val settings = _state.value.settings
        val uniforms = settings.toShaderUniforms()
        _state.update { it.copy(exportProgress = 0f) }
        exportJob = viewModelScope.launch {
            val message = try {
                val result = exporter.export(
                    source = File(path),
                    uniforms = uniforms,
                    fileName = exportFileName(EXPORT_PREFIX_MIRROR, LocalDateTime.now()),
                ) { progress -> _state.update { it.copy(exportProgress = progress) } }
                // Nicht mehr, wenn der Editor inzwischen geschlossen wurde.
                if (_state.value.isOpen) setBaseline(settings)
                EditorMessage.Saved(reducedTo = if (result.reduced) result.size else null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                EditorMessage.SaveFailed(e.toSaveFailure())
            } finally {
                _state.update { it.copy(exportProgress = null) }
            }
            _messages.send(message)
        }
    }

    private companion object {
        const val KEY_SOURCE = "source_path"
        const val KEY_SETTINGS = "effect_settings"
        const val KEY_BASELINE = "effect_baseline"
    }
}
