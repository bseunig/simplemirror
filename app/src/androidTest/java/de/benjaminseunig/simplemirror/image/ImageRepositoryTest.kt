package de.benjaminseunig.simplemirror.image

import android.graphics.Bitmap
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.benjaminseunig.simplemirror.ui.SaveFailure
import de.benjaminseunig.simplemirror.ui.toSaveFailure
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.io.OutputStream

@RunWith(AndroidJUnit4::class)
class ImageRepositoryTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = ImageRepository(context)
    private val capturesDir = File(context.cacheDir, "captures")

    @Before
    @After
    fun clearCaptures() {
        capturesDir.listFiles()?.forEach { it.delete() }
    }

    @Test
    fun fullStorageIsReportedAsSuch() {
        val full = object : OutputStream() {
            override fun write(b: Int) = throw IOException("write failed", ErrnoException("write", OsConstants.ENOSPC))
        }
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val failure = runCatching { bitmap.writeJpeg(full) }.exceptionOrNull()
        assertEquals(SaveFailure.NO_SPACE, failure?.toSaveFailure())
    }

    @Test
    fun abandonedCapturesAreDeleted() = runBlocking {
        capturesDir.mkdirs()
        val abandoned = File(capturesDir, "capture_1.jpg").apply { writeText("alt") }
        repository.createCaptureUri()
        assertEquals(false, abandoned.exists())

        File(capturesDir, "capture_2.jpg").writeText("abgebrochen")
        repository.clearCaptures()
        assertEquals(0, capturesDir.listFiles().orEmpty().size)
    }
}
