package de.benjaminseunig.simplemirror.ui

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.collage.CollageExporter
import de.benjaminseunig.simplemirror.collage.LayoutCatalog
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.render.MirrorExporter
import de.benjaminseunig.simplemirror.ui.collage.CollageEvent
import de.benjaminseunig.simplemirror.ui.collage.CollageMessage
import de.benjaminseunig.simplemirror.ui.collage.CollageScreen
import de.benjaminseunig.simplemirror.ui.collage.CollageViewModel
import de.benjaminseunig.simplemirror.ui.editor.EditorEvent
import de.benjaminseunig.simplemirror.ui.editor.EditorMessage
import de.benjaminseunig.simplemirror.ui.editor.EditorScreen
import de.benjaminseunig.simplemirror.ui.editor.EditorViewModel
import de.benjaminseunig.simplemirror.ui.start.StartScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SimpleMirrorApp() {
    val context = LocalContext.current
    val repository = remember { ImageRepository(context) }
    val editorViewModel: EditorViewModel = viewModel {
        EditorViewModel(repository, MirrorExporter(repository), createSavedStateHandle())
    }
    val editorState by editorViewModel.state.collectAsStateWithLifecycle()
    val collageViewModel: CollageViewModel = viewModel {
        CollageViewModel(repository, CollageExporter(repository), createSavedStateHandle())
    }
    val collageState by collageViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val resources = LocalResources.current
    LaunchedEffect(editorViewModel) {
        editorViewModel.messages.collect { message ->
            val text = when (message) {
                EditorMessage.DecodeFailed -> resources.getString(R.string.error_decode)
                is EditorMessage.Saved -> message.reducedTo?.let {
                    resources.getString(R.string.saved_reduced, it.width, it.height)
                } ?: resources.getString(R.string.saved)
                is EditorMessage.SaveFailed -> resources.getString(message.reason.textRes())
            }
            snackbarHostState.showSnackbar(text)
        }
    }
    LaunchedEffect(collageViewModel) {
        collageViewModel.messages.collect { message ->
            val text = when (message) {
                is CollageMessage.PhotosSkipped ->
                    resources.getQuantityString(R.plurals.collage_photos_skipped, message.count, message.count)
                CollageMessage.NotEnoughPhotos -> resources.getString(R.string.collage_not_enough_photos)
                CollageMessage.ReplaceFailed -> resources.getString(R.string.collage_replace_failed)
                CollageMessage.Saved -> resources.getString(R.string.saved)
                is CollageMessage.SaveFailed -> resources.getString(message.reason.textRes())
            }
            snackbarHostState.showSnackbar(text)
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) editorViewModel.onEvent(EditorEvent.OpenImage(uri))
    }

    // Die Kamera-App kann unseren Prozess beenden; die Ziel-URI muss das überstehen.
    var pendingCapture by rememberSaveable { mutableStateOf<Uri?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCapture
        pendingCapture = null
        if (saved && uri != null) {
            editorViewModel.onEvent(EditorEvent.OpenImage(uri))
        } else {
            scope.launch { repository.clearCaptures() }
        }
    }
    // Collage: 2–9 Fotos; bei nur einem Foto Hinweis und Auswahl erneut anbieten (SPEC 9).
    // Ist die Collage schon offen, ersetzt die Auswahl die bisherige („Fotos ändern“).
    lateinit var pickCollage: ManagedActivityResultLauncher<PickVisualMediaRequest, List<Uri>>
    pickCollage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = LayoutCatalog.MAX_PHOTOS),
    ) { uris ->
        when {
            uris.isEmpty() -> Unit
            uris.size < LayoutCatalog.MIN_PHOTOS -> scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = resources.getString(R.string.collage_min_photos),
                    actionLabel = resources.getString(R.string.action_choose_again),
                )
                if (result == SnackbarResult.ActionPerformed) {
                    pickCollage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            collageViewModel.state.value.isOpen -> collageViewModel.onEvent(CollageEvent.ChangePhotos(uris))
            else -> collageViewModel.onEvent(CollageEvent.OpenPhotos(uris))
        }
    }

    // „Ersetzen“ für eine Zelle; der Index muss einen Prozess-Tod während der Auswahl überstehen.
    var pendingReplace by rememberSaveable { mutableStateOf<Int?>(null) }
    val pickReplacement = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val index = pendingReplace
        pendingReplace = null
        if (uri != null && index != null) collageViewModel.onEvent(CollageEvent.ReplacePhoto(index, uri))
    }

    val cameraAvailable = remember {
        Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(context.packageManager) != null
    }

    val screen = when {
        editorState.isOpen -> Screen.EDITOR
        collageState.isOpen -> Screen.COLLAGE
        else -> Screen.START
    }
    val transitionState = remember { SeekableTransitionState(screen) }
    LaunchedEffect(screen) { transitionState.animateTo(screen) }

    val close = {
        when (screen) {
            Screen.EDITOR -> editorViewModel.onEvent(EditorEvent.Close)
            Screen.COLLAGE -> collageViewModel.onEvent(CollageEvent.Close)
            Screen.START -> Unit
        }
    }
    val hasUnsavedChanges = when (screen) {
        Screen.EDITOR -> editorState.hasUnsavedChanges
        Screen.COLLAGE -> collageState.hasUnsavedChanges
        Screen.START -> false
    }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    val requestClose = { if (hasUnsavedChanges) confirmClose = true else close() }
    LaunchedEffect(screen) { if (screen == Screen.START) confirmClose = false }
    if (confirmClose && screen != Screen.START) {
        CloseUnsavedDialog(
            onConfirm = {
                confirmClose = false
                close()
            },
            onDismiss = { confirmClose = false },
        )
    }

    // Predictive Back: Während der Geste schrumpft der Editor und der Start-Screen erscheint dahinter;
    // erst beim Loslassen wird der Editor geschlossen, beim Abbrechen springt er zurück.
    PredictiveBackHandler(enabled = screen != Screen.START) { progress ->
        try {
            progress.collect { transitionState.seekTo(it.progress, Screen.START) }
            close()
        } catch (e: CancellationException) {
            scope.launch { transitionState.animateTo(transitionState.currentState) }
            throw e
        }
    }
    // Der zuletzt aufgeführte aktive Handler gewinnt: erst die Zelle abwählen, dann nachfragen,
    // und nur ohne ungespeicherte Änderungen mit Vorschau schließen.
    BackHandler(enabled = hasUnsavedChanges) { confirmClose = true }
    BackHandler(enabled = screen == Screen.COLLAGE && collageState.selectedCell != null) {
        collageViewModel.onEvent(CollageEvent.SelectCell(null))
    }

    // Beim Schließen zeigt der ausgeblendete Editor bis zum Ende der Animation seinen letzten Zustand.
    val shownEditor = remember { LastOpen(editorState) }.update(editorState, editorState.isOpen)
    val shownCollage = remember { LastOpen(collageState) }.update(collageState, collageState.isOpen)
    val motion = MaterialTheme.motionScheme
    val transition = rememberTransition(transitionState, label = "screen")
    // Feste Schichtung: Der Start-Screen liegt unten, die Editoren darüber. So schrumpft beim
    // Zurückwischen der Editor über dem Start-Screen, statt von ihm verdeckt zu werden.
    Box {
        transition.AnimatedVisibility(
            visible = { it == Screen.START },
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.defaultEffectsSpec()),
        ) {
            StartScreen(
                isLoading = editorState.isLoading || collageState.isLoading,
                cameraAvailable = cameraAvailable,
                snackbarHostState = snackbarHostState,
                onPickPhoto = {
                    pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onTakePhoto = {
                    val uri = repository.createCaptureUri()
                    pendingCapture = uri
                    takePhoto.launch(uri)
                },
                onCreateCollage = {
                    pickCollage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        }
        val enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f)
        val exit = fadeOut(motion.defaultEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.9f)
        transition.AnimatedVisibility(visible = { it == Screen.EDITOR }, enter = enter, exit = exit) {
            EditorScreen(
                state = shownEditor,
                snackbarHostState = snackbarHostState,
                onEvent = editorViewModel::onEvent,
                onBack = requestClose,
            )
        }
        transition.AnimatedVisibility(visible = { it == Screen.COLLAGE }, enter = enter, exit = exit) {
            CollageScreen(
                state = shownCollage,
                snackbarHostState = snackbarHostState,
                onEvent = collageViewModel::onEvent,
                onBack = requestClose,
                onChangePhotos = {
                    pickCollage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onReplacePhoto = { index ->
                    pendingReplace = index
                    pickReplacement.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        }
    }
}

private enum class Screen { START, EDITOR, COLLAGE }

@Composable
private fun CloseUnsavedDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.close_unsaved_title)) },
        text = { Text(stringResource(R.string.close_unsaved_text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_close)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Merkt sich den letzten Wert, für den [update] mit `isOpen = true` aufgerufen wurde. */
private class LastOpen<T>(private var value: T) {
    fun update(current: T, isOpen: Boolean): T {
        if (isOpen) value = current
        return value
    }
}

private fun SaveFailure.textRes(): Int = when (this) {
    SaveFailure.NO_SPACE -> R.string.save_failed_no_space
    SaveFailure.RENDER -> R.string.save_failed_render
    SaveFailure.OTHER -> R.string.save_failed
}
