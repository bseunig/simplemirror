package de.benjaminseunig.simplemirror.collage

import de.benjaminseunig.simplemirror.R

/**
 * Alle Collage-Vorlagen (SPEC 4.7). Neue Vorlagen werden nur hier ergänzt; die Tests prüfen
 * automatisch, dass jede die Fläche lückenlos und ohne Überlappung abdeckt.
 */
object LayoutCatalog {

    val all: List<CollageLayout> = listOf(
        // 2 Fotos
        gridLayout("2_side_by_side", R.string.layout_2_side_by_side, columns = 2, rows = 1),
        gridLayout("2_stacked", R.string.layout_2_stacked, columns = 1, rows = 2),
        CollageLayout(
            "2_two_thirds", R.string.layout_2_two_thirds, columns = 3, rows = 1,
            listOf(GridCell(0, 0, 2, 1), GridCell(2, 0)),
        ),

        // 3 Fotos
        gridLayout("3_columns", R.string.layout_3_columns, columns = 3, rows = 1),
        gridLayout("3_rows", R.string.layout_3_rows, columns = 1, rows = 3),
        CollageLayout(
            "3_big_left", R.string.layout_3_big_left, columns = 2, rows = 2,
            listOf(GridCell(0, 0, 1, 2), GridCell(1, 0), GridCell(1, 1)),
        ),
        CollageLayout(
            "3_big_top", R.string.layout_3_big_top, columns = 2, rows = 2,
            listOf(GridCell(0, 0, 2, 1), GridCell(0, 1), GridCell(1, 1)),
        ),

        // 4 Fotos
        gridLayout("4_grid", R.string.layout_4_grid, columns = 2, rows = 2),
        gridLayout("4_columns", R.string.layout_4_columns, columns = 4, rows = 1),
        CollageLayout(
            "4_big_top", R.string.layout_4_big_top, columns = 3, rows = 3,
            listOf(GridCell(0, 0, 3, 2), GridCell(0, 2), GridCell(1, 2), GridCell(2, 2)),
        ),
        CollageLayout(
            "4_big_left", R.string.layout_4_big_left, columns = 3, rows = 3,
            listOf(GridCell(0, 0, 2, 3), GridCell(2, 0), GridCell(2, 1), GridCell(2, 2)),
        ),

        // 5 Fotos
        rowsLayout("5_rows_2_3", R.string.layout_5_rows_2_3, 2, 3),
        CollageLayout(
            "5_big_center", R.string.layout_5_big_center, columns = 4, rows = 2,
            listOf(GridCell(0, 0), GridCell(1, 0, 2, 2), GridCell(3, 0), GridCell(0, 1), GridCell(3, 1)),
        ),
        CollageLayout(
            "5_big_left", R.string.layout_5_big_left, columns = 4, rows = 2,
            listOf(GridCell(0, 0, 2, 2), GridCell(2, 0), GridCell(3, 0), GridCell(2, 1), GridCell(3, 1)),
        ),

        // 6 Fotos
        gridLayout("6_grid_2x3", R.string.layout_6_grid_2x3, columns = 2, rows = 3),
        gridLayout("6_grid_3x2", R.string.layout_6_grid_3x2, columns = 3, rows = 2),
        CollageLayout(
            "6_l_shape", R.string.layout_6_l_shape, columns = 3, rows = 3,
            listOf(
                GridCell(0, 0, 2, 2), GridCell(2, 0),
                GridCell(2, 1),
                GridCell(0, 2), GridCell(1, 2), GridCell(2, 2),
            ),
        ),

        // 7 Fotos
        rowsLayout("7_rows_3_1_3", R.string.layout_7_rows_3_1_3, 3, 1, 3),
        CollageLayout(
            "7_big_left", R.string.layout_7_big_left, columns = 4, rows = 3,
            listOf(
                GridCell(0, 0, 2, 3), GridCell(2, 0), GridCell(3, 0),
                GridCell(2, 1), GridCell(3, 1),
                GridCell(2, 2), GridCell(3, 2),
            ),
        ),

        // 8 Fotos
        gridLayout("8_grid_4x2", R.string.layout_8_grid_4x2, columns = 4, rows = 2),
        gridLayout("8_grid_2x4", R.string.layout_8_grid_2x4, columns = 2, rows = 4),
        rowsLayout("8_rows_3_2_3", R.string.layout_8_rows_3_2_3, 3, 2, 3),

        // 9 Fotos
        gridLayout("9_grid", R.string.layout_9_grid, columns = 3, rows = 3),
        rowsLayout("9_rows_2_3_4", R.string.layout_9_rows_2_3_4, 2, 3, 4),
        rowsLayout("9_rows_4_1_4", R.string.layout_9_rows_4_1_4, 4, 1, 4),
    )

    /** Nur Layouts, deren Zellanzahl der Zahl der Fotos entspricht – in Katalogreihenfolge. */
    fun forPhotoCount(count: Int): List<CollageLayout> = all.filter { it.photoCount == count }

    fun byId(id: String): CollageLayout? = all.firstOrNull { it.id == id }

    const val MIN_PHOTOS = 2
    const val MAX_PHOTOS = 9
}
