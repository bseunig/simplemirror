package de.benjaminseunig.simplemirror.ui.collage

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.benjaminseunig.simplemirror.collage.CollageExporter
import de.benjaminseunig.simplemirror.collage.CollageSettings
import de.benjaminseunig.simplemirror.collage.toBundle
import de.benjaminseunig.simplemirror.image.ImageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Ladevorgänge und Zustandsänderungen des CollageViewModel mit echten Dateien im App-Cache. */
@RunWith(AndroidJUnit4::class)
class CollageViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = ImageRepository(context)
    private val collageDir = File(context.cacheDir, "collage")
    private val pickedDir = File(context.cacheDir, "test_picked")
    private val exportsBefore = exportIds()

    @Before
    @After
    fun clearFiles() {
        collageDir.listFiles()?.forEach { it.delete() }
        pickedDir.deleteRecursively()
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        (exportIds() - exportsBefore).forEach {
            context.contentResolver.delete(Uri.withAppendedPath(collection, it.toString()), null, null)
        }
    }

    /** IDs der Bilder in `Bilder/SimpleMirror`, um Exporte eines Tests wieder zu löschen. */
    private fun exportIds(): Set<Long> {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} = ?"
        return context.contentResolver
            .query(collection, arrayOf(MediaStore.Images.Media._ID), selection, arrayOf("Pictures/SimpleMirror/"), null)!!
            .use { cursor -> generateSequence { if (cursor.moveToNext()) cursor.getLong(0) else null }.toSet() }
    }

    private fun writePhoto(file: File) {
        file.parentFile?.mkdirs()
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun cachedPhotos(count: Int) = List(count) { File(collageDir, "photo_test_$it").also(::writePhoto) }

    /** Fotos außerhalb des Collage-Cache, wie sie der Photo-Picker liefert. */
    private fun pickedPhotos(count: Int) = List(count) { Uri.fromFile(File(pickedDir, "$it.png").also(::writePhoto)) }

    /** Zustand wie nach einem Prozess-Neustart: Einstellungen gesichert, Fotos nur noch im Cache. */
    private fun restoredState(files: List<File>) =
        SavedStateHandle(mapOf("collage_settings" to CollageSettings().withPhotos(files.map { it.path }).toBundle()))

    private fun createViewModel(savedState: SavedStateHandle, afterCreate: (CollageViewModel) -> Unit = {}): CollageViewModel {
        lateinit var viewModel: CollageViewModel
        instrumentation.runOnMainSync {
            viewModel = CollageViewModel(repository, CollageExporter(repository), savedState)
            afterCreate(viewModel)
        }
        return viewModel
    }

    private fun CollageViewModel.awaitState(predicate: (CollageUiState) -> Boolean) =
        runBlocking { withTimeout(10_000) { state.first(predicate) } }

    private fun awaitCachedFiles(expected: Set<String>) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline && cachedFiles() != expected) Thread.sleep(50)
        assertEquals(expected, cachedFiles())
    }

    private fun cachedFiles() = collageDir.listFiles().orEmpty().map { it.path }.toSet()

    @Test
    fun replaceDuringRestoreKeepsTheOtherPhotos() {
        val files = cachedPhotos(3)
        val picked = pickedPhotos(1).single()
        // Das Ergebnis des Photo-Pickers trifft ein, während die Wiederherstellung noch läuft.
        val viewModel = createViewModel(restoredState(files)) {
            it.onEvent(CollageEvent.ReplacePhoto(1, picked))
        }
        val state = viewModel.awaitState { !it.isLoading && it.settings.photos.getOrNull(1)?.path != files[1].path }

        assertEquals(3, state.photos.size)
        assertEquals(files[0].path, state.settings.photos[0].path)
        assertEquals(files[2].path, state.settings.photos[2].path)
        assertTrue(state.isOpen)
        awaitCachedFiles(state.settings.photos.map { it.path }.toSet())
    }

    @Test
    fun swapWhileReplacingDoesNotReplaceTheWrongPhoto() {
        val files = cachedPhotos(3)
        val viewModel = createViewModel(restoredState(files))
        viewModel.awaitState { it.photos.size == 3 }

        instrumentation.runOnMainSync {
            viewModel.onEvent(CollageEvent.ReplacePhoto(0, pickedPhotos(1).single()))
            viewModel.onEvent(CollageEvent.SwapCells(0, 1))
        }
        val paths = viewModel.awaitState { !it.isLoading }.settings.photos.map { it.path }
        assertFalse("das zum Ersetzen gewählte Foto ist noch da", files[0].path in paths)
        assertTrue("ein anderes Foto wurde ersetzt", files[1].path in paths)
    }

    @Test
    fun designChangedWhileNewPhotosLoadIsKept() {
        val viewModel = createViewModel(restoredState(cachedPhotos(2)))
        val design = viewModel.awaitState { !it.isLoading }.settings.design.copy(cornerRadius = 0.1f)
        val picked = pickedPhotos(3)
        instrumentation.runOnMainSync {
            viewModel.onEvent(CollageEvent.ChangePhotos(picked))
            viewModel.onEvent(CollageEvent.UpdateDesign(design))
        }
        val state = viewModel.awaitState { !it.isLoading && it.photos.size == 3 }

        assertEquals(design, state.settings.design)
    }

    @Test
    fun closeDeletesTheCachedPhotos() {
        val viewModel = createViewModel(restoredState(cachedPhotos(2)))
        viewModel.awaitState { !it.isLoading }
        instrumentation.runOnMainSync { viewModel.onEvent(CollageEvent.Close) }
        awaitCachedFiles(emptySet())
    }

    @Test
    fun startWithoutCollageDeletesLeftoverPhotos() {
        cachedPhotos(2)
        createViewModel(SavedStateHandle())
        awaitCachedFiles(emptySet())
    }

    @Test
    fun changesAreUnsavedUntilTheCollageIsSaved() {
        val viewModel = createViewModel(restoredState(cachedPhotos(2)))
        val opened = viewModel.awaitState { !it.isLoading }
        assertFalse(opened.hasUnsavedChanges)

        val design = opened.settings.design.copy(cornerRadius = 0.1f)
        instrumentation.runOnMainSync { viewModel.onEvent(CollageEvent.UpdateDesign(design)) }
        assertTrue(viewModel.state.value.hasUnsavedChanges)

        instrumentation.runOnMainSync { viewModel.onEvent(CollageEvent.Save) }
        viewModel.awaitState { !it.isExporting && !it.hasUnsavedChanges }
        assertEquals(1, (exportIds() - exportsBefore).size)
    }

    @Test
    fun undoneChangeIsNotUnsaved() {
        val viewModel = createViewModel(restoredState(cachedPhotos(2)))
        val original = viewModel.awaitState { !it.isLoading }.settings.design
        instrumentation.runOnMainSync {
            viewModel.onEvent(CollageEvent.UpdateDesign(original.copy(cornerRadius = 0.1f)))
            viewModel.onEvent(CollageEvent.UpdateDesign(original))
        }
        assertFalse(viewModel.state.value.hasUnsavedChanges)
    }

    @Test
    fun unsavedChangesSurviveProcessDeath() {
        val savedState = restoredState(cachedPhotos(2))
        val first = createViewModel(savedState)
        val design = first.awaitState { !it.isLoading }.settings.design.copy(cornerRadius = 0.1f)
        instrumentation.runOnMainSync { first.onEvent(CollageEvent.UpdateDesign(design)) }

        // Derselbe gesicherte Zustand, aber ein neues ViewModel – wie nach einem Prozess-Neustart.
        val second = createViewModel(savedState)
        val restored = second.awaitState { !it.isLoading }
        assertEquals(design, restored.settings.design)
        assertTrue(restored.hasUnsavedChanges)
    }

    @Test
    fun newCollageStartsWithoutUnsavedChangesAndClosingResetsThem() {
        val viewModel = createViewModel(SavedStateHandle())
        val picked = pickedPhotos(2)
        instrumentation.runOnMainSync { viewModel.onEvent(CollageEvent.OpenPhotos(picked)) }
        val opened = viewModel.awaitState { it.isOpen && !it.isLoading }
        assertFalse(opened.hasUnsavedChanges)

        instrumentation.runOnMainSync {
            viewModel.onEvent(CollageEvent.SwapCells(0, 1))
            assertTrue(viewModel.state.value.hasUnsavedChanges)
            viewModel.onEvent(CollageEvent.Close)
        }
        assertFalse(viewModel.state.value.hasUnsavedChanges)
        assertFalse(viewModel.state.value.isOpen)
    }
}
