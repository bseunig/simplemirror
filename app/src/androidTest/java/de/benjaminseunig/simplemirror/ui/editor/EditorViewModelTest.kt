package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.render.MirrorExporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Aufräumen der Foto-Kopie des EditorViewModel mit echten Dateien im App-Cache. */
@RunWith(AndroidJUnit4::class)
class EditorViewModelTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = ImageRepository(context)
    private val sourceDir = File(context.cacheDir, "source")
    private val picked = File(context.cacheDir, "test_picked.png")

    @Before
    @After
    fun clearFiles() {
        sourceDir.listFiles()?.forEach { it.delete() }
        picked.delete()
    }

    private fun writePhoto(file: File) {
        file.parentFile?.mkdirs()
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun createViewModel(): EditorViewModel {
        lateinit var viewModel: EditorViewModel
        instrumentation.runOnMainSync {
            viewModel = EditorViewModel(repository, MirrorExporter(repository), SavedStateHandle())
        }
        return viewModel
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
}
