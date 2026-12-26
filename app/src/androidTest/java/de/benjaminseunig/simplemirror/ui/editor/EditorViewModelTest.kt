package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.render.MirrorExporter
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

/** Aufräumen der Foto-Kopie und Zustandsänderungen des EditorViewModel mit echten Dateien im App-Cache. */
@RunWith(AndroidJUnit4::class)
class EditorViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = ImageRepository(context)
    private val sourceDir = File(context.cacheDir, "source")
    private val picked = File(context.cacheDir, "test_picked.png")
    private val exportsBefore = exportIds()

    @Before
    @After
    fun clearFiles() {
        sourceDir.listFiles()?.forEach { it.delete() }
        picked.delete()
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

    private fun createViewModel(savedState: SavedStateHandle = SavedStateHandle()): EditorViewModel {
        lateinit var viewModel: EditorViewModel
        instrumentation.runOnMainSync {
            viewModel = EditorViewModel(repository, MirrorExporter(repository), savedState)
        }
        return viewModel
    }

    private fun EditorViewModel.awaitState(predicate: (EditorUiState) -> Boolean) =
        runBlocking { withTimeout(10_000) { state.first(predicate) } }

    private fun EditorViewModel.openPhoto(): EditorUiState {
        writePhoto(picked)
        instrumentation.runOnMainSync { onEvent(EditorEvent.OpenImage(Uri.fromFile(picked))) }
        return awaitState { it.preview != null }
    }

    private fun awaitCachedFileCount(expected: Int) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline && cachedFileCount() != expected) Thread.sleep(50)
        assertEquals(expected, cachedFileCount())
    }

    private fun cachedFileCount() = sourceDir.listFiles().orEmpty().size

    @Test
    fun closeDeletesTheCachedPhoto() {
        writePhoto(picked)
        val viewModel = createViewModel()
        instrumentation.runOnMainSync { viewModel.onEvent(EditorEvent.OpenImage(Uri.fromFile(picked))) }
        runBlocking { withTimeout(10_000) { viewModel.state.first { it.preview != null } } }
        assertEquals(1, cachedFileCount())

        instrumentation.runOnMainSync { viewModel.onEvent(EditorEvent.Close) }
        awaitCachedFileCount(0)
    }

    @Test
    fun startWithoutPhotoDeletesLeftoverCopy() {
        writePhoto(File(sourceDir, "source_test"))
        createViewModel()
        awaitCachedFileCount(0)
    }

    @Test
    fun unreadablePhotoLeavesNoCopy() {
        picked.writeText("kein Bild")
        val viewModel = createViewModel()
        instrumentation.runOnMainSync { viewModel.onEvent(EditorEvent.OpenImage(Uri.fromFile(picked))) }
        runBlocking { withTimeout(10_000) { assertEquals(EditorMessage.DecodeFailed, viewModel.messages.first()) } }
        assertFalse(viewModel.state.value.isOpen)
        assertEquals(0, cachedFileCount())
    }

    @Test
    fun openRightAfterCloseKeepsTheNewPhoto() {
        writePhoto(picked)
        val viewModel = createViewModel()
        instrumentation.runOnMainSync {
            viewModel.onEvent(EditorEvent.OpenImage(Uri.fromFile(picked)))
            viewModel.onEvent(EditorEvent.Close)
            viewModel.onEvent(EditorEvent.OpenImage(Uri.fromFile(picked)))
        }
        runBlocking { withTimeout(10_000) { viewModel.state.first { it.preview != null } } }
        assertEquals(1, cachedFileCount())
    }

    @Test
    fun changesAreUnsavedUntilThePhotoIsSaved() {
        val viewModel = createViewModel()
        assertFalse(viewModel.openPhoto().hasUnsavedChanges)

        instrumentation.runOnMainSync { viewModel.onEvent(EditorEvent.SelectEffect(EffectType.KALEIDOSCOPE)) }
        assertTrue(viewModel.state.value.hasUnsavedChanges)

        instrumentation.runOnMainSync { viewModel.onEvent(EditorEvent.Save) }
        viewModel.awaitState { !it.isExporting && !it.hasUnsavedChanges }
        assertEquals(1, (exportIds() - exportsBefore).size)
    }

    @Test
    fun unsavedChangesSurviveProcessDeath() {
        val savedState = SavedStateHandle()
        val first = createViewModel(savedState)
        first.openPhoto()
        instrumentation.runOnMainSync { first.onEvent(EditorEvent.SelectEffect(EffectType.GRID)) }

        // Derselbe gesicherte Zustand, aber ein neues ViewModel – wie nach einem Prozess-Neustart.
        val restored = createViewModel(savedState).awaitState { it.preview != null }
        assertEquals(EffectType.GRID, restored.settings.type)
        assertTrue(restored.hasUnsavedChanges)
    }

    @Test
    fun settingsStayForTheNextPhotoWithoutCountingAsUnsaved() {
        val viewModel = createViewModel()
        viewModel.openPhoto()
        instrumentation.runOnMainSync {
            viewModel.onEvent(EditorEvent.SelectEffect(EffectType.ROTATION))
            viewModel.onEvent(EditorEvent.Close)
        }
        assertFalse(viewModel.state.value.hasUnsavedChanges)

        val reopened = viewModel.openPhoto()
        assertEquals(EffectType.ROTATION, reopened.settings.type)
        assertFalse(reopened.hasUnsavedChanges)
    }
}
