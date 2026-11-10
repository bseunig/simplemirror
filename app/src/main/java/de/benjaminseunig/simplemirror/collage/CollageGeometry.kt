package de.benjaminseunig.simplemirror.collage

import de.benjaminseunig.simplemirror.image.PixelSize
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class AspectRatio(val width: Int, val height: Int) {
    R1_1(1, 1),
    R4_5(4, 5),
    R3_4(3, 4),
    R2_3(2, 3),
    R9_16(9, 16),
    R4_3(4, 3),
    R16_9(16, 9),
    ;

    val value: Float get() = width.toFloat() / height
}

/**
 * Gestaltung der Collage (SPEC 4.7). Abstände und Radius sind Anteile der kürzeren Kante,
 * damit Vorschau und Export bei jeder Auflösung gleich aussehen.
 */
data class CollageDesign(
    val aspect: AspectRatio = AspectRatio.R1_1,
    val innerSpacing: Float = 0.015f,
    val outerMargin: Float = 0.015f,
    val cornerRadius: Float = 0f,
    val backgroundColor: Int = 0xFFFFFFFF.toInt(),
) {
    fun normalized() = copy(
        innerSpacing = innerSpacing.coerceIn(0f, MAX_SPACING),
        outerMargin = outerMargin.coerceIn(0f, MAX_SPACING),
        cornerRadius = cornerRadius.coerceIn(0f, MAX_CORNER_RADIUS),
    )

    /** Eckenradius in Ausgabeeinheiten – wie die Abstände relativ zur kürzeren Kante der ganzen Collage. */
    fun cornerRadiusPx(width: Float, height: Float): Float = cornerRadius * min(width, height)

    companion object {
        const val MAX_SPACING = 0.10f
        const val MAX_CORNER_RADIUS = 0.15f
        const val EXPORT_LONG_EDGE = 4096
    }
}

/** Exportgröße: längere Kante 4096 px, kürzere aus dem Seitenverhältnis (SPEC 4.7). */
fun AspectRatio.exportSize(): PixelSize {
    val long = CollageDesign.EXPORT_LONG_EDGE
    return if (width >= height) {
        PixelSize(long, (long.toFloat() * height / width).roundToInt())
    } else {
        PixelSize((long.toFloat() * width / height).roundToInt(), long)
    }
}

/**
 * Zellrechtecke in Ausgabeeinheiten (z. B. Pixel) für eine Fläche von [width] × [height].
 * Außen bleibt [CollageDesign.outerMargin] frei; jede innere Kante wird um den halben
 * Innenabstand eingerückt, sodass zwischen benachbarten Zellen genau ein Innenabstand liegt.
 */
fun CollageLayout.cellRects(width: Float, height: Float, design: CollageDesign): List<CellRect> {
    val shorter = min(width, height)
    val margin = design.outerMargin * shorter
    val halfGap = design.innerSpacing * shorter / 2
    val areaWidth = width - 2 * margin
    val areaHeight = height - 2 * margin
    return cells.map { cell ->
        val left = margin + areaWidth * cell.x / columns
        val top = margin + areaHeight * cell.y / rows
        val right = margin + areaWidth * (cell.x + cell.width) / columns
        val bottom = margin + areaHeight * (cell.y + cell.height) / rows
        CellRect(
            left = if (cell.x > 0) left + halfGap else left,
            top = if (cell.y > 0) top + halfGap else top,
            right = if (cell.x + cell.width < columns) right - halfGap else right,
            bottom = if (cell.y + cell.height < rows) bottom - halfGap else bottom,
        )
    }
}

/**
 * Sichtbarer Ausschnitt eines Fotos in seiner Zelle: Mittelpunkt in normierten Fotokoordinaten
 * und Zoom relativ zur „Cover“-Füllung. Gespeichert wird der Wunsch; begrenzt wird beim Anwenden,
 * weil die Grenzen vom Seitenverhältnis der Zelle abhängen.
 */
data class CellCrop(
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val zoom: Float = 1f,
) {
    /**
     * Bildausschnitt in normierten Fotokoordinaten [0,1]², der die Zelle vollständig füllt.
     * Bei Zoom 1 ist das die größtmögliche Fläche mit dem Seitenverhältnis der Zelle.
     */
    fun visibleRect(cellAspect: Float, photoAspect: Float): CellRect {
        val z = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val coverWidth = if (cellAspect > photoAspect) 1f else cellAspect / photoAspect
        val coverHeight = if (cellAspect > photoAspect) photoAspect / cellAspect else 1f
        val w = coverWidth / z
        val h = coverHeight / z
        val cx = centerX.coerceIn(w / 2, 1 - w / 2)
        val cy = centerY.coerceIn(h / 2, 1 - h / 2)
        return CellRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
    }

    /** Auf die gültigen Grenzen gebracht, damit Gesten nicht über den Rand hinaus „Vorrat“ ansammeln. */
    fun clamped(cellAspect: Float, photoAspect: Float): CellCrop {
        val rect = visibleRect(cellAspect, photoAspect)
        return CellCrop((rect.left + rect.right) / 2, (rect.top + rect.bottom) / 2, zoom.coerceIn(MIN_ZOOM, MAX_ZOOM))
    }

    /** Verschiebt den Ausschnitt so, dass das Foto dem Finger folgt; [dx], [dy] als Anteil der Zellgröße. */
    fun panned(dx: Float, dy: Float, cellAspect: Float, photoAspect: Float): CellCrop {
        val rect = visibleRect(cellAspect, photoAspect)
        return CellCrop(
            centerX = (rect.left + rect.right) / 2 - dx * rect.width,
            centerY = (rect.top + rect.bottom) / 2 - dy * rect.height,
            zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM),
        ).clamped(cellAspect, photoAspect)
    }

    /**
     * Zoomt um [factor]; der Fotopunkt unter dem Pinch-Mittelpunkt ([focusX], [focusY] als Anteil
     * der Zelle) bleibt dort, solange der Ausschnitt nicht an den Rand stößt.
     */
    fun zoomed(factor: Float, focusX: Float, focusY: Float, cellAspect: Float, photoAspect: Float): CellCrop {
        val rect = visibleRect(cellAspect, photoAspect)
        val oldZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val newZoom = (oldZoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val focus = rect.left + focusX * rect.width to rect.top + focusY * rect.height
        val newWidth = rect.width * oldZoom / newZoom
        val newHeight = rect.height * oldZoom / newZoom
        return CellCrop(
            centerX = focus.first - focusX * newWidth + newWidth / 2,
            centerY = focus.second - focusY * newHeight + newHeight / 2,
            zoom = newZoom,
        ).clamped(cellAspect, photoAspect)
    }

    /**
     * Dekodiergröße, die ein Foto mit [original] Pixeln für eine Zelle von [cellWidth] × [cellHeight]
     * Ausgabepixeln braucht: Der sichtbare Ausschnitt soll mindestens so viele Pixel haben wie die Zelle.
     * Nie größer als das Original (SPEC 4.7: nur so groß wie nötig dekodieren).
     */
    fun requiredDecodeSize(original: PixelSize, cellWidth: Float, cellHeight: Float): PixelSize {
        val visible = visibleRect(cellWidth / cellHeight, original.width.toFloat() / original.height)
        val scale = max(cellWidth / (visible.width * original.width), cellHeight / (visible.height * original.height))
        if (scale >= 1f) return original
        return PixelSize(
            // Aufrunden, aber Float-Rundungsreste wie 1000,0001 nicht zu 1001 machen.
            width = ceil(original.width * scale - 1e-3f).toInt().coerceIn(1, original.width),
            height = ceil(original.height * scale - 1e-3f).toInt().coerceIn(1, original.height),
        )
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 4f
    }
}
