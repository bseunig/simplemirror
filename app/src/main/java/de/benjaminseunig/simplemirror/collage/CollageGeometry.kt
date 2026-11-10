package de.benjaminseunig.simplemirror.collage

import kotlin.math.min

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
)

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

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 4f
    }
}
