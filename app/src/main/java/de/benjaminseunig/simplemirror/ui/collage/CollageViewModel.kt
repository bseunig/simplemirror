package de.benjaminseunig.simplemirror.ui.collage

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.benjaminseunig.simplemirror.collage.CellCrop
import de.benjaminseunig.simplemirror.collage.CollageDesign
import de.benjaminseunig.simplemirror.collage.CollageExporter
import de.benjaminseunig.simplemirror.collage.CollageLayout
import de.benjaminseunig.simplemirror.collage.CollageSettings
import de.benjaminseunig.simplemirror.collage.LayoutCatalog
import de.benjaminseunig.simplemirror.collage.toBundle
import de.benjaminseunig.simplemirror.collage.toCollageSettings
import de.benjaminseunig.simplemirror.image.EXPORT_PREFIX_COLLAGE
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.image.exportFileName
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

data class CollageUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    /** Vorschau-Bitmaps (≤ 1024 px), in derselben Reihenfolge wie [CollageSettings.photos]. */
    val photos: List<Bitmap> = emptyList(),
    val settings: CollageSettings = CollageSettings(),
    /** Stand beim Öffnen bzw. beim letzten Speichern. */
    val baseline: CollageSettings = settings,
    val selectedCell: Int? = null,
    /** Fortschritt 0..1 während des Exports, sonst null. */
    val exportProgress: Float? = null,
) {
    val layout: CollageLayout? get() = settings.layout
    val availableLayouts: List<CollageLayout> get() = LayoutCatalog.forPhotoCount(photos.size)
    val isExporting: Boolean get() = exportProgress != null
    val hasUnsavedChanges: Boolean get() = settings != baseline
}

sealed interface CollageEvent {
    /** Neue Collage vom Start-Screen. */
    data class OpenPhotos(val uris: List<Uri>) : CollageEvent

    /** „Fotos ändern“: neue Auswahl ersetzt die bisherige, Gestaltung und passendes Layout bleiben. */
    data class ChangePhotos(val uris: List<Uri>) : CollageEvent
    data object Close : CollageEvent
    data class SelectLayout(val id: String) : CollageEvent

    /** null hebt die Auswahl auf. */
    data class SelectCell(val index: Int?) : CollageEvent
    data class UpdateCellTransform(val index: Int, val crop: CellCrop) : CollageEvent
    data class ResetCrop(val index: Int) : CollageEvent
    data class SwapCells(val from: Int, val to: Int) : CollageEvent
    data class ReplacePhoto(val index: Int, val uri: Uri) : CollageEvent
    data class UpdateDesign(val design: CollageDesign) : CollageEvent
    data object Save : CollageEvent
}

sealed interface CollageMessage {
    /** Einzelne Fotos waren nicht lesbar; die Collage wurde mit den übrigen geöffnet (SPEC 9). */
    data class PhotosSkipped(val count: Int) : CollageMessage

    /** Weniger als zwei lesbare Fotos – keine (neue) Collage möglich. */
    data object NotEnoughPhotos : CollageMessage
    data object ReplaceFailed : CollageMessage
    data object Saved : CollageMessage
    data class SaveFailed(val reason: SaveFailure) : CollageMessage
}

class CollageViewModel(
    private val repository: ImageRepository,
    private val exporter: CollageExporter,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(CollageUiState())
    val state: StateFlow<CollageUiState> = _state.asStateFlow()

    private val _messages = Channel<CollageMessage>(Channel.BUFFERED)
    val messages: Flow<CollageMessage> = _messages.receiveAsFlow()

    private var loadJob: Job? = null
    private var exportJob: Job? = null

    private enum class LoadMode { NEW, CHANGE, RESTORE }

    init {
        // Nach Prozess-Tod: Fotos liegen noch im Cache, nur die Bitmaps werden neu dekodiert.
        val settings = savedState.get<Bundle>(KEY_SETTINGS)?.toCollageSettings()?.takeIf { it.photos.isNotEmpty() }
        if (settings != null) {
            val baseline = savedState.get<Bundle>(KEY_BASELINE)?.toCollageSettings()
                ?: settings.also { savedState[KEY_BASELINE] = it.toBundle() }
            _state.update { it.copy(isOpen = true, isLoading = true, settings = settings, baseline = baseline) }
            load(LoadMode.RESTORE) { settings.photos.map { File(it.path) } to 0 }
        } else {
            // Reste einer Sitzung, die ohne Schließen endete (z. B. App aus der Übersicht gewischt).
            clearCache()
        }
    }

    fun onEvent(event: CollageEvent) {
        when (event) {
            is CollageEvent.OpenPhotos -> load(LoadMode.NEW) { importAll(event.uris) }
            is CollageEvent.ChangePhotos -> load(LoadMode.CHANGE) { importAll(event.uris) }
            CollageEvent.Close -> {
                savedState.remove<Bundle>(KEY_SETTINGS)
                savedState.remove<Bundle>(KEY_BASELINE)
                _state.value = CollageUiState(exportProgress = _state.value.exportProgress)
                clearCache()
            }
            is CollageEvent.SelectLayout -> updateSettings { it.withLayout(event.id) }
            is CollageEvent.SelectCell -> _state.update { it.copy(selectedCell = event.index) }
            is CollageEvent.UpdateCellTransform -> updateSettings { it.withCrop(event.index, event.crop) }
            is CollageEvent.ResetCrop -> updateSettings { it.withCrop(event.index, CellCrop()) }
            is CollageEvent.SwapCells -> swap(event.from, event.to)
            is CollageEvent.ReplacePhoto -> replace(event.index, event.uri)
            is CollageEvent.UpdateDesign -> updateSettings { settings -> settings.withDesign { event.design } }
            CollageEvent.Save -> save()
        }
    }

    private suspend fun importAll(uris: List<Uri>): Pair<List<File>, Int> {
        // Ein laufender Export liest noch die bisherigen Fotos, die nach dem Import gelöscht werden.
        exportJob?.join()
        val files = repository.importCollage(uris)
        return files to uris.size - files.size
    }

    private fun updateSettings(transform: (CollageSettings) -> CollageSettings) {
        val settings = transform(_state.value.settings)
        savedState[KEY_SETTINGS] = settings.toBundle()
        _state.update { it.copy(settings = settings) }
    }

    private fun swap(from: Int, to: Int) {
        // „Ersetzen“ merkt sich die Zelle; ein Tausch währenddessen würde das falsche Foto treffen.
        if (_state.value.isLoading) return
        val photos = _state.value.photos
        if (from == to || from !in photos.indices || to !in photos.indices) return
        val swapped = photos.toMutableList().apply {
            this[from] = photos[to]
            this[to] = photos[from]
        }
        updateSettings { it.swapped(from, to) }
        _state.update { it.copy(photos = swapped, selectedCell = null) }
    }

    /**
     * Ladevorgänge laufen nacheinander. Nur [cancelRunning] bricht den laufenden ab; sonst wartet der neue,
     * damit etwa „Ersetzen“ direkt nach einem Prozess-Neustart die Wiederherstellung nicht abbricht.
     */
    private fun enqueue(cancelRunning: Boolean, block: suspend () -> Unit) {
        val running = loadJob
        if (cancelRunning) running?.cancel()
        _state.update { it.copy(isLoading = true) }
        loadJob = viewModelScope.launch {
            if (running != null) {
                running.join()
                // Der abgewartete Vorgang hat den Ladezustand beendet.
                _state.update { it.copy(isLoading = true) }
            }
            block()
        }
    }

    /** Löscht die Foto-Kopien im Cache, sobald kein Export sie mehr liest. Eine neue Collage bricht das ab. */
    private fun clearCache() {
        val running = loadJob
        running?.cancel()
        loadJob = viewModelScope.launch {
            running?.join()
            exportJob?.join()
            repository.retainCollage(emptyList())
        }
    }

    private fun replace(index: Int, uri: Uri) {
        enqueue(cancelRunning = false) {
            if (index !in _state.value.photos.indices) {
                _state.update { it.copy(isLoading = false) }
                return@enqueue
            }
            try {
                exportJob?.join()
                val file = repository.importCollage(listOf(uri)).singleOrNull() ?: throw IllegalStateException("Import fehlgeschlagen")
                val bitmap = runCatching { repository.decodeScaled(file, ImageRepository.COLLAGE_PREVIEW_MAX_EDGE) }
                    .onFailure { file.delete() }
                    .getOrThrow()
                updateSettings { it.replaced(index, file.path) }
                repository.retainCollage(_state.value.settings.photos.map { it.path })
                _state.update { state ->
                    state.copy(isLoading = false, photos = state.photos.mapIndexed { i, b -> if (i == index) bitmap else b })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                _messages.send(CollageMessage.ReplaceFailed)
            }
        }
    }

    /** [source] liefert die Dateien und die Zahl bereits beim Kopieren übersprungener Fotos. */
    private fun load(mode: LoadMode, source: suspend () -> Pair<List<File>, Int>) {
        enqueue(cancelRunning = mode == LoadMode.NEW) {
            try {
                val (files, skippedOnImport) = source()
                val decoded = files.mapNotNull { file ->
                    runCatching { file to repository.decodeScaled(file, ImageRepository.COLLAGE_PREVIEW_MAX_EDGE) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrNull()
                }
                val skipped = skippedOnImport + files.size - decoded.size
                if (decoded.size < LayoutCatalog.MIN_PHOTOS) {
                    fail(mode)
                    return@enqueue
                }
                val paths = decoded.map { it.first.path }
                // Erst jetzt lesen: Gestaltung, die während des Ladens geändert wurde, bleibt erhalten.
                val previous = _state.value.settings
                val settings = when (mode) {
                    LoadMode.NEW -> CollageSettings().withPhotos(paths)
                    LoadMode.CHANGE -> previous.withPhotos(paths)
                    LoadMode.RESTORE -> if (previous.photos.map { it.path } == paths) previous else previous.withPhotos(paths)
                }
                savedState[KEY_SETTINGS] = settings.toBundle()
                if (mode == LoadMode.NEW) savedState[KEY_BASELINE] = settings.toBundle()
                repository.retainCollage(paths)
                _state.update {
                    CollageUiState(
                        isOpen = true,
                        photos = decoded.map { d -> d.second },
                        settings = settings,
                        baseline = if (mode == LoadMode.NEW) settings else it.baseline,
                        exportProgress = it.exportProgress,
                    )
                }
                if (skipped > 0) _messages.send(CollageMessage.PhotosSkipped(skipped))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(mode)
            }
        }
    }

    /** Neue Collage bzw. Wiederherstellung schließen; bei „Fotos ändern“ bleibt die bisherige Collage. */
    private suspend fun fail(mode: LoadMode) {
        if (mode == LoadMode.CHANGE) {
            repository.retainCollage(_state.value.settings.photos.map { it.path })
            _state.update { it.copy(isLoading = false) }
        } else {
            savedState.remove<Bundle>(KEY_SETTINGS)
            savedState.remove<Bundle>(KEY_BASELINE)
            repository.retainCollage(emptyList())
            _state.update { CollageUiState(exportProgress = it.exportProgress) }
        }
        _messages.send(CollageMessage.NotEnoughPhotos)
    }

    private fun save() {
        if (_state.value.isExporting || _state.value.photos.isEmpty()) return
        // Momentaufnahme: Weiterbearbeiten während des Exports verändert die gespeicherte Collage nicht.
        val settings = _state.value.settings
        _state.update { it.copy(exportProgress = 0f) }
        exportJob = viewModelScope.launch {
            val message = try {
                exporter.export(settings, exportFileName(EXPORT_PREFIX_COLLAGE, LocalDateTime.now())) { progress ->
                    _state.update { it.copy(exportProgress = progress) }
                }
                // Nicht mehr, wenn die Collage inzwischen geschlossen wurde.
                if (_state.value.isOpen) {
                    savedState[KEY_BASELINE] = settings.toBundle()
                    _state.update { it.copy(baseline = settings) }
                }
                CollageMessage.Saved
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                CollageMessage.SaveFailed(e.toSaveFailure())
            } finally {
                _state.update { it.copy(exportProgress = null) }
            }
            _messages.send(message)
        }
    }

    private companion object {
        const val KEY_SETTINGS = "collage_settings"
        const val KEY_BASELINE = "collage_baseline"
    }
}
