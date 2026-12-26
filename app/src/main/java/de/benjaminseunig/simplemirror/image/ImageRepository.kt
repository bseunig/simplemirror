package de.benjaminseunig.simplemirror.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

enum class BitmapMemory { DEFAULT, HARDWARE, SOFTWARE }

/** Laden, Zwischenspeichern und Dekodieren von Fotos – gemeinsam für Spiegel- und Collage-Modus. */
class ImageRepository(context: Context) {

    private val appContext = context.applicationContext
    private val sourceDir = File(appContext.cacheDir, "source")
    private val capturesDir = File(appContext.cacheDir, "captures")
    private val collageDir = File(appContext.cacheDir, "collage")

    /** Ziel-URI für die Kamera-App (`TakePicture`). Reste früherer, abgebrochener Aufnahmen werden gelöscht. */
    fun createCaptureUri(): Uri {
        capturesDir.mkdirs()
        capturesDir.listFiles()?.forEach { it.delete() }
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

    /** Löscht abgebrochene Aufnahmen. Nur aufrufen, wenn die Kamera-App fertig ist. */
    suspend fun clearCaptures() = withContext(Dispatchers.IO) {
        capturesDir.listFiles()?.forEach { it.delete() }
    }

    /** Löscht die Kopie im Cache. Aufnahmen bleiben: Die Kamera-App schreibt vielleicht gerade eine. */
    suspend fun clearSource() = withContext(Dispatchers.IO) {
        sourceDir.listFiles()?.forEach { it.delete() }
    }

    /**
     * Kopiert Fotos einer Collage nach `cacheDir/collage/`. Nicht lesbare Fotos werden übersprungen;
     * die Reihenfolge der übrigen bleibt erhalten. Alte Fotos bleiben liegen, bis [retainCollage]
     * aufgeräumt hat – so übersteht eine fehlgeschlagene neue Auswahl die bisherige Collage.
     */
    suspend fun importCollage(uris: List<Uri>): List<File> = withContext(Dispatchers.IO) {
        collageDir.mkdirs()
        val stamp = System.currentTimeMillis()
        uris.mapIndexedNotNull { index, uri ->
            val target = File(collageDir, "photo_${stamp}_$index")
            runCatching {
                val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Quelle nicht lesbar: $uri")
                input.use { source -> target.outputStream().use { source.copyTo(it) } }
                target
            }.onFailure { target.delete() }.getOrNull()
        }
    }

    /** Löscht alle Collage-Fotos im Cache außer [keep]. */
    suspend fun retainCollage(keep: Collection<String>) = withContext(Dispatchers.IO) {
        collageDir.listFiles()?.filter { it.path !in keep }?.forEach { it.delete() }
    }

    /** Dekodiert [file] mit höchstens [maxEdge] px Kantenlänge in sRGB; EXIF-Ausrichtung ist angewendet. */
    suspend fun decodeScaled(file: File, maxEdge: Int): Bitmap = decode(file) { it.fitInto(maxEdge) }

    /**
     * Dekodiert [file] in sRGB mit der Größe, die [targetSize] aus der Originalgröße berechnet.
     * Die Originalgröße berücksichtigt bereits die EXIF-Ausrichtung. [memory] wählt, wo die Pixel liegen:
     * HARDWARE nur im Grafikspeicher (GPU-Rendern), SOFTWARE im Arbeitsspeicher (Software-Canvas).
     */
    suspend fun decode(
        file: File,
        memory: BitmapMemory = BitmapMemory.DEFAULT,
        targetSize: (PixelSize) -> PixelSize,
    ): Bitmap = withContext(Dispatchers.IO) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val target = targetSize(PixelSize(info.size.width, info.size.height))
            decoder.setTargetSize(target.width, target.height)
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.allocator = when (memory) {
                BitmapMemory.DEFAULT -> ImageDecoder.ALLOCATOR_DEFAULT
                BitmapMemory.HARDWARE -> ImageDecoder.ALLOCATOR_HARDWARE
                BitmapMemory.SOFTWARE -> ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
    }

    /**
     * Speichert [bitmap] als JPEG in `Pictures/SimpleMirror/`. Der Eintrag bleibt bis zum Ende
     * unsichtbar (`IS_PENDING`) und wird bei einem Fehler wieder gelöscht. JPEG-Kodierung schreibt
     * keine EXIF-Daten, Metadaten des Originals gelangen also nicht in den Export.
     */
    suspend fun saveJpeg(bitmap: Bitmap, displayName: String): Uri = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, EXPORT_DIRECTORY)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore-Eintrag nicht angelegt")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Ziel nicht beschreibbar: $uri")
            output.use {
                bitmap.writeJpeg(it)
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    companion object {
        const val PREVIEW_MAX_EDGE = 2048
        const val THUMBNAIL_MAX_EDGE = 256
        const val COLLAGE_PREVIEW_MAX_EDGE = 1024
        const val JPEG_QUALITY = 95
        val EXPORT_DIRECTORY = "${Environment.DIRECTORY_PICTURES}/SimpleMirror"
    }
}

/**
 * `Bitmap.compress` verschluckt Schreibfehler und meldet nur `false`. Der ursprüngliche Fehler bleibt
 * hier als Ursache erhalten, damit etwa „Speicher voll“ erkannt wird.
 */
internal fun Bitmap.writeJpeg(output: OutputStream) {
    var writeError: IOException? = null
    val recording = object : OutputStream() {
        override fun write(b: Int) = record { output.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) = record { output.write(b, off, len) }
        override fun flush() = record { output.flush() }

        private inline fun record(block: () -> Unit) = try {
            block()
        } catch (e: IOException) {
            writeError = writeError ?: e
            throw e
        }
    }
    val success = compress(Bitmap.CompressFormat.JPEG, ImageRepository.JPEG_QUALITY, recording)
    if (!success || writeError != null) throw IOException("JPEG-Kodierung fehlgeschlagen", writeError)
}
