package de.benjaminseunig.simplemirror.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Picture
import android.net.Uri
import androidx.core.graphics.get
import de.benjaminseunig.simplemirror.image.BitmapMemory
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.image.PixelSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ExportRenderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Rendert den Spiegel-Shader offscreen auf der GPU und liefert eine Software-Bitmap (ARGB_8888, sRGB).
 * Ein Picture mit RuntimeShader rendert Android als HARDWARE-Bitmap über die GPU; der Weg über
 * HardwareRenderer + ImageReader lieferte im Emulator nur leere Pixel.
 */
fun renderMirror(
    source: Bitmap,
    uniforms: ShaderUniforms,
    width: Int,
    height: Int,
    linear: Boolean = true,
): Bitmap {
    val shader = createMirrorShader(mirrorTiledShader(source, linear))
    shader.setUniforms(uniforms, source.width.toFloat(), source.height.toFloat(), width.toFloat(), height.toFloat())
    val picture = Picture()
    picture.beginRecording(width, height).apply {
        drawColor(Color.WHITE) // JPEG kennt keine Transparenz.
        drawPaint(Paint().apply { this.shader = shader })
    }
    picture.endRecording()

    val hardware = Bitmap.createBitmap(picture, width, height, Bitmap.Config.HARDWARE)
    try {
        val result = hardware.copy(Bitmap.Config.ARGB_8888, false)
            ?: throw ExportRenderException("Kopie aus dem Grafikspeicher fehlgeschlagen")
        // Schlägt die GPU still fehl, ist alles transparent – trotz weißem Hintergrund.
        if (result.isTransparent()) {
            result.recycle()
            throw ExportRenderException("GPU lieferte ein leeres Bild ($width × $height)")
        }
        return result
    } finally {
        hardware.recycle()
    }
}

private fun Bitmap.isTransparent(): Boolean {
    for (ix in 0..4) for (iy in 0..4) {
        val x = (width - 1) * ix / 4
        val y = (height - 1) * iy / 4
        if (Color.alpha(this[x, y]) != 0) return false
    }
    return true
}

/** Export in voller Auflösung: neu dekodieren, auf der GPU rendern, als JPEG speichern. */
class MirrorExporter(private val repository: ImageRepository) {

    data class Result(val uri: Uri, val size: PixelSize, val reduced: Boolean)

    /** [onProgress] erhält Werte von 0 bis 1. */
    suspend fun export(
        source: File,
        uniforms: ShaderUniforms,
        fileName: String,
        onProgress: (Float) -> Unit,
    ): Result {
        var factor = 1.0
        var lastError: Throwable? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            onProgress(0.05f)
            val rendered = try {
                render(source, uniforms, factor, onProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                lastError = e
                null
            } catch (e: ExportRenderException) {
                lastError = e
                null
            } catch (e: RuntimeException) {
                lastError = e
                null
            }
            if (rendered != null) {
                try {
                    onProgress(0.75f)
                    val uri = repository.saveJpeg(rendered, fileName)
                    onProgress(1f)
                    return Result(uri, PixelSize(rendered.width, rendered.height), reduced = attempt > 0)
                } finally {
                    rendered.recycle()
                }
            }
            // GPU-Export fehlgeschlagen: mit kleinerer Auflösung erneut versuchen (SPEC 7.3).
            factor *= RETRY_FACTOR
        }
        throw ExportRenderException("Export nach $MAX_ATTEMPTS Versuchen fehlgeschlagen", lastError)
    }

    private suspend fun render(source: File, uniforms: ShaderUniforms, factor: Double, onProgress: (Float) -> Unit): Bitmap {
        val image = repository.decode(source, BitmapMemory.HARDWARE) { exportSize(it).scaledBy(factor) }
        try {
            onProgress(0.35f)
            return withContext(Dispatchers.Default) { renderMirror(image, uniforms, image.width, image.height) }
        } finally {
            image.recycle()
        }
    }

    companion object {
        const val MAX_PIXELS = 24_000_000L
        const val MAX_EDGE = 8192
        const val MAX_ATTEMPTS = 3
        const val RETRY_FACTOR = 0.7

        /** Originalauflösung, gedeckelt auf 24 MP und 8192 px Kantenlänge (SPEC 4.6). */
        fun exportSize(original: PixelSize) = original.limitTo(MAX_PIXELS, MAX_EDGE)
    }
}
