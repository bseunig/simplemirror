package de.benjaminseunig.simplemirror.render

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.benjaminseunig.simplemirror.image.ImageRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/** Instrumentierte Tests des Export-Renderers (SPEC 11). */
@RunWith(AndroidJUnit4::class)
class ExportRendererTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val createdUris = mutableListOf<Uri>()

    @After
    fun deleteExports() {
        createdUris.forEach { context.contentResolver.delete(it, null, null) }
    }

    /** Weicher Farbverlauf, damit lineare Filterung und Drehungen gut vergleichbar sind. */
    private fun gradient(width: Int, height: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until width) for (y in 0 until height) {
                setPixel(x, y, Color.rgb(x * 255 / (width - 1), y * 255 / (height - 1), (x + y) * 255 / (width + height - 2)))
            }
        }

    private fun distance(a: Int, b: Int) = max(
        abs(Color.red(a) - Color.red(b)),
        max(abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))),
    )

    /** Bilinear interpolierte Farbe an einer beliebigen Position (Pixelmitten liegen bei i + 0,5). */
    private fun Bitmap.sample(x: Double, y: Double): FloatArray {
        val fx = x - 0.5
        val fy = y - 0.5
        val x0 = floor(fx).toInt().coerceIn(0, width - 2)
        val y0 = floor(fy).toInt().coerceIn(0, height - 2)
        val tx = (fx - x0).coerceIn(0.0, 1.0).toFloat()
        val ty = (fy - y0).coerceIn(0.0, 1.0).toFloat()
        val result = FloatArray(3)
        for ((dx, dy, weight) in listOf(Triple(0, 0, (1 - tx) * (1 - ty)), Triple(1, 0, tx * (1 - ty)), Triple(0, 1, (1 - tx) * ty), Triple(1, 1, tx * ty))) {
            val c = getPixel(x0 + dx, y0 + dy)
            result[0] += weight * Color.red(c)
            result[1] += weight * Color.green(c)
            result[2] += weight * Color.blue(c)
        }
        return result
    }

    @Test
    fun mirrorHorizontalProducesMirroredPixelPairs() {
        val source = gradient(120, 80)
        val out = renderMirror(source, ShaderUniforms(MirrorShader.MODE_MIRROR_H, axisX = 0.5f), 120, 80)
        assertEquals(Bitmap.Config.ARGB_8888, out.config)
        var worst = 0
        for (x in 0 until 60) for (y in 0 until 80) {
            worst = max(worst, distance(out.getPixel(x, y), out.getPixel(119 - x, y)))
        }
        assertTrue("größte Abweichung eines Spiegelpaars: $worst", worst <= 2)
    }

    @Test
    fun kaleidoscopeIsRotationSymmetric() {
        val size = 200
        val source = gradient(size, size)
        for (segments in listOf(5, 6, 12)) {
            val out = renderMirror(source, ShaderUniforms(MirrorShader.MODE_KALEIDOSCOPE, count = segments, rotationRadians = 0.4f), size, size)
            val step = 2 * PI / segments
            var worst = 0f
            var sum = 0f
            var samples = 0
            for (r in 10..90 step 8) for (deg in 0 until 360 step 7) {
                val a = deg * PI / 180
                val x1 = size / 2 + r * cos(a)
                val y1 = size / 2 + r * sin(a)
                val x2 = size / 2 + r * cos(a + step)
                val y2 = size / 2 + r * sin(a + step)
                val c1 = out.sample(x1, y1)
                val c2 = out.sample(x2, y2)
                val d = (0..2).maxOf { abs(c1[it] - c2[it]) }
                worst = max(worst, d)
                sum += d
                samples++
            }
            assertTrue("N=$segments: mittlere Abweichung ${sum / samples}", sum / samples <= 2f)
            assertTrue("N=$segments: größte Abweichung $worst", worst <= 12f)
        }
    }

    @Test
    fun exportAppliesOrientationDropsMetadataAndUsesSpecLocation() = runBlocking {
        // 120 × 80, links rot, rechts blau; EXIF: um 90° gedreht und mit GPS-Position.
        val file = File(context.cacheDir, "export_test.jpg")
        val original = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until 120) for (y in 0 until 80) setPixel(x, y, if (x < 60) Color.RED else Color.BLUE)
        }
        file.outputStream().use { original.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "10/1,0/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "20/1,0/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
            saveAttributes()
        }

        val exporter = MirrorExporter(ImageRepository(context))
        val progress = mutableListOf<Float>()
        val result = exporter.export(file, ShaderUniforms(MirrorShader.MODE_ORIGINAL), "SimpleMirror_Test.jpg") { progress += it }
        createdUris += result.uri
        file.delete()

        assertFalse(result.reduced)
        assertEquals(1f, progress.last())

        // Drehung ist ins Pixelbild übernommen: hochkant, Rot (vorher links) jetzt oben.
        val saved = context.contentResolver.openInputStream(result.uri)!!.use { BitmapFactory.decodeStream(it) }
        assertEquals(80, saved.width)
        assertEquals(120, saved.height)
        assertTrue(distance(Color.RED, saved.getPixel(40, 20)) < 40)
        assertTrue(distance(Color.BLUE, saved.getPixel(40, 100)) < 40)

        // Keine Metadaten des Originals, insbesondere kein GPS und keine Orientierung.
        val exif = context.contentResolver.openInputStream(result.uri)!!.use { ExifInterface(it) }
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
        assertTrue(orientation == ExifInterface.ORIENTATION_UNDEFINED || orientation == ExifInterface.ORIENTATION_NORMAL)

        // Ablage in Bilder/SimpleMirror, fertig geschrieben (nicht mehr IS_PENDING).
        val projection = arrayOf(
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.IS_PENDING,
            MediaStore.Images.Media.MIME_TYPE,
        )
        context.contentResolver.query(result.uri, projection, null, null, null)!!.use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("SimpleMirror_Test.jpg", cursor.getString(0))
            assertEquals("Pictures/SimpleMirror/", cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
            assertEquals("image/jpeg", cursor.getString(3))
        }
        assertTrue(ContentUris.parseId(result.uri) > 0)
    }

    @Test
    fun missingSourceFailsWithoutLeavingAnEntry() = runBlocking {
        val before = countExports()
        val exporter = MirrorExporter(ImageRepository(context))
        val failure = runCatching {
            exporter.export(File(context.cacheDir, "gibt_es_nicht.jpg"), ShaderUniforms(MirrorShader.MODE_ORIGINAL), "SimpleMirror_Fehler.jpg") {}
        }.exceptionOrNull()
        assertTrue("erwartete Exception", failure != null)
        assertEquals(before, countExports())
    }

    private fun countExports(): Int {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} = ?"
        return context.contentResolver.query(collection, arrayOf(MediaStore.Images.Media._ID), selection, arrayOf("Pictures/SimpleMirror/"), null)!!
            .use { it.count }
    }
}
