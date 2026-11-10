package de.benjaminseunig.simplemirror.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Laden, Zwischenspeichern und Dekodieren von Fotos – gemeinsam für Spiegel- und Collage-Modus. */
class ImageRepository(context: Context) {

    private val appContext = context.applicationContext
    private val sourceDir = File(appContext.cacheDir, "source")
    private val capturesDir = File(appContext.cacheDir, "captures")

    /** Ziel-URI für die Kamera-App (`TakePicture`). */
    fun createCaptureUri(): Uri {
        capturesDir.mkdirs()
        val file = File(capturesDir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
    }

    /** Kopiert das gewählte Foto in den App-Cache, damit es einen Prozessneustart übersteht. */
    suspend fun importSource(uri: Uri): File = withContext(Dispatchers.IO) {
        sourceDir.mkdirs()
        val target = File(sourceDir, "source_${System.currentTimeMillis()}")
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw IOException("Quelle nicht lesbar: $uri")
        input.use { source -> target.outputStream().use { source.copyTo(it) } }
        sourceDir.listFiles()?.filter { it != target }?.forEach { it.delete() }
        capturesDir.listFiles()?.forEach { it.delete() }
        target
    }

    /** Dekodiert [file] mit höchstens [maxEdge] px Kantenlänge in sRGB; EXIF-Ausrichtung ist angewendet. */
    suspend fun decodeScaled(file: File, maxEdge: Int): Bitmap = withContext(Dispatchers.IO) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val target = PixelSize(info.size.width, info.size.height).fitInto(maxEdge)
            decoder.setTargetSize(target.width, target.height)
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        }
    }

    companion object {
        const val PREVIEW_MAX_EDGE = 2048
        const val THUMBNAIL_MAX_EDGE = 256
    }
}
