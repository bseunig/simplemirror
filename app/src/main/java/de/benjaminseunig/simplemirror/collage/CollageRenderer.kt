package de.benjaminseunig.simplemirror.collage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import de.benjaminseunig.simplemirror.image.BitmapMemory
import de.benjaminseunig.simplemirror.image.ImageRepository
import de.benjaminseunig.simplemirror.image.PixelSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Rendert eine Collage per Canvas auf ein Software-Bitmap (SPEC 4.7). [loadPhoto] liefert das Foto
 * einer Zelle in der Größe, die die übergebene Funktion aus der Originalgröße berechnet; jedes Foto
 * wird direkt nach dem Zeichnen freigegeben, sodass immer nur eines im Speicher liegt.
 */
suspend fun renderCollage(
    layout: CollageLayout,
    design: CollageDesign,
    size: PixelSize,
    crops: List<CellCrop>,
    loadPhoto: suspend (index: Int, targetSize: (PixelSize) -> PixelSize) -> Bitmap,
    onProgress: (Float) -> Unit = {},
): Bitmap {
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    val output = createBitmap(size.width, size.height)
    try {
        val canvas = Canvas(output)
        canvas.drawColor(design.backgroundColor)
        val radius = design.cornerRadiusPx(width, height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val rects = layout.cellRects(width, height, design)

        rects.forEachIndexed { index, cell ->
            val crop = crops[index]
            val photo = loadPhoto(index) { original -> crop.requiredDecodeSize(original, cell.width, cell.height) }
            try {
                withContext(Dispatchers.Default) {
                    val visible = crop.visibleRect(cell.width / cell.height, photo.width.toFloat() / photo.height)
                    val src = Rect(
                        (visible.left * photo.width).roundToInt(),
                        (visible.top * photo.height).roundToInt(),
                        (visible.right * photo.width).roundToInt(),
                        (visible.bottom * photo.height).roundToInt(),
                    )
                    val dst = RectF(cell.left, cell.top, cell.right, cell.bottom)
                    canvas.withSave {
                        if (radius > 0f) {
                            clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
                        } else {
                            clipRect(dst)
                        }
                        drawBitmap(photo, src, dst, paint)
                    }
                }
            } finally {
                photo.recycle()
            }
            onProgress((index + 1f) / rects.size)
        }
        return output
    } catch (e: Throwable) {
        output.recycle()
        throw e
    }
}

/** Export der Collage: rendern und als JPEG in Pictures/SimpleMirror speichern. */
class CollageExporter(private val repository: ImageRepository) {

    /** [onProgress] erhält Werte von 0 bis 1; Rendern bis 0,85, danach Speichern. */
    suspend fun export(settings: CollageSettings, fileName: String, onProgress: (Float) -> Unit): Uri {
        val layout = settings.layout ?: throw IllegalStateException("Kein Layout für ${settings.photos.size} Fotos")
        val image = renderCollage(
            layout = layout,
            design = settings.design,
            size = settings.design.aspect.exportSize(),
            crops = settings.photos.map { it.crop },
            loadPhoto = { index, targetSize ->
                repository.decode(File(settings.photos[index].path), BitmapMemory.SOFTWARE, targetSize)
            },
            onProgress = { onProgress(it * 0.85f) },
        )
        try {
            val uri = repository.saveJpeg(image, fileName)
            onProgress(1f)
            return uri
        } finally {
            image.recycle()
        }
    }
}
