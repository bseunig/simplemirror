package de.benjaminseunig.simplemirror.collage

import androidx.annotation.StringRes

/** Rechteck auf dem Raster eines Layouts, in ganzen Rastereinheiten. */
data class GridCell(val x: Int, val y: Int, val width: Int = 1, val height: Int = 1)

/** Zelle in normierten Koordinaten [0,1]², vor Abzug der Abstände. */
data class CellRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Raster-Vorlage für eine Collage. Die Zellen liegen auf einem Raster aus [columns] × [rows]
 * Einheiten; so sind Drittel und Viertel exakt und die Abdeckung lässt sich genau prüfen.
 * Die Reihenfolge der Zellen ist die Lesereihenfolge, in der die Fotos verteilt werden.
 */
data class CollageLayout(
    val id: String,
    @param:StringRes val label: Int,
    val columns: Int,
    val rows: Int,
    val cells: List<GridCell>,
) {
    val photoCount: Int get() = cells.size

    val rects: List<CellRect>
        get() = cells.map {
            CellRect(
                left = it.x.toFloat() / columns,
                top = it.y.toFloat() / rows,
                right = (it.x + it.width).toFloat() / columns,
                bottom = (it.y + it.height).toFloat() / rows,
            )
        }
}

/** Gleichmäßiges Raster mit [columns] Spalten und [rows] Zeilen. */
internal fun gridLayout(id: String, @StringRes label: Int, columns: Int, rows: Int) = CollageLayout(
    id = id,
    label = label,
    columns = columns,
    rows = rows,
    cells = (0 until rows).flatMap { y -> (0 until columns).map { x -> GridCell(x, y) } },
)

/** Gleich hohe Zeilen mit je [counts] gleich breiten Fotos, z. B. 3 + 2 + 3. */
internal fun rowsLayout(id: String, @StringRes label: Int, vararg counts: Int): CollageLayout {
    val columns = counts.fold(1) { acc, n -> lcm(acc, n) }
    return CollageLayout(
        id = id,
        label = label,
        columns = columns,
        rows = counts.size,
        cells = counts.withIndex().flatMap { (y, n) ->
            val width = columns / n
            (0 until n).map { i -> GridCell(i * width, y, width, 1) }
        },
    )
}

private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
private fun lcm(a: Int, b: Int): Int = a / gcd(a, b) * b
