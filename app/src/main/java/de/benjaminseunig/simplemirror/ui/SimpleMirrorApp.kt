package de.benjaminseunig.simplemirror.ui

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.benjaminseunig.simplemirror.R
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
import de.benjaminseunig.simplemirror.ui.editor.SaveFailure
import de.benjaminseunig.simplemirror.ui.start.StartScreen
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
        CollageViewModel(repository, createSavedStateHandle())
    }
    val collageState by collageViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val resources = LocalResources.current
    LaunchedEffect(editorViewModel) {
        editorViewModel.messages.collect { message ->
            val text = when (message) {
                EditorMessage.DecodeFailed -> resources.getString(R.string.error_decode)
                is EditorMessage.Saved -> message.reducedTo?.let {
                    resources.getString(R.string.saved_reduced, it.width, it.height)
                } ?: resources.getString(R.string.saved)
                is EditorMessage.SaveFailed -> resources.getString(
                    when (message.reason) {
                        SaveFailure.NO_SPACE -> R.string.save_failed_no_space
                        SaveFailure.RENDER -> R.string.save_failed_render
                        SaveFailure.OTHER -> R.string.save_failed
                    },
                )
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
        if (saved && uri != null) editorViewModel.onEvent(EditorEvent.OpenImage(uri))
    }
    // Collage: 2–9 Fotos; bei nur einem Foto Hinweis und Auswahl erneut anbieten (SPEC 9).
    val scope = rememberCoroutineScope()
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
            else -> collageViewModel.onEvent(CollageEvent.OpenPhotos(uris))
        }
    }

    val cameraAvailable = remember {
        Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(context.packageManager) != null
    }

    if (editorState.isOpen) {
        EditorScreen(state = editorState, snackbarHostState = snackbarHostState, onEvent = editorViewModel::onEvent)
    } else if (collageState.isOpen) {
        CollageScreen(state = collageState, snackbarHostState = snackbarHostState, onEvent = collageViewModel::onEvent)
    } else {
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
}
