package de.benjaminseunig.simplemirror.collage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutCatalogTest {

    /**
     * Zählt für jede Rastereinheit, wie viele Zellen sie bedecken, und meldet alle Abweichungen
     * von genau 1: 0 = Lücke, ≥ 2 = Überlappung. Außerdem Zellen außerhalb des Rasters oder ohne Fläche.
     */
    private fun coverageProblems(layout: CollageLayout): List<String> {
        val problems = mutableListOf<String>()
        val hits = Array(layout.rows) { IntArray(layout.columns) }
        layout.cells.forEachIndexed { index, cell ->
            if (cell.width <= 0 || cell.height <= 0) problems += "Zelle $index hat keine Fläche"
            if (cell.x < 0 || cell.y < 0 || cell.x + cell.width > layout.columns || cell.y + cell.height > layout.rows) {
                problems += "Zelle $index liegt außerhalb des Rasters"
                return@forEachIndexed
            }
            for (y in cell.y until cell.y + cell.height) for (x in cell.x until cell.x + cell.width) hits[y][x]++
        }
        for (y in 0 until layout.rows) for (x in 0 until layout.columns) {
            when {
                hits[y][x] == 0 -> problems += "Lücke bei ($x, $y)"
                hits[y][x] > 1 -> problems += "Überlappung bei ($x, $y)"
            }
        }
        return problems
    }

    @Test
    fun catalogMatchesSpecTable() {
        // SPEC 4.7: Anzahl der Vorlagen je Fotozahl.
        val expected = mapOf(2 to 3, 3 to 4, 4 to 4, 5 to 3, 6 to 3, 7 to 2, 8 to 3, 9 to 3)
        val actual = LayoutCatalog.all.groupingBy { it.photoCount }.eachCount()
        assertEquals(expected, actual)
    }

    @Test
    fun everyLayoutHasAsManyCellsAsItsIdSays() {
        // Die ID beginnt mit der Fotozahl, z. B. "7_rows_3_1_3".
        LayoutCatalog.all.forEach { layout ->
            assertEquals(layout.id, layout.id.substringBefore('_').toInt(), layout.cells.size)
            assertEquals(layout.id, layout.cells.size, layout.rects.size)
        }
    }

    @Test
    fun everyLayoutCoversTheAreaExactlyOnce() {
        LayoutCatalog.all.forEach { layout ->
            assertEquals(layout.id, emptyList<String>(), coverageProblems(layout))
        }
    }

    @Test
    fun normalizedRectsTileTheUnitSquare() {
        LayoutCatalog.all.forEach { layout ->
            val rects = layout.rects
            rects.forEach { r ->
                assertTrue("${layout.id}: $r", r.left >= 0f && r.top >= 0f && r.right <= 1f && r.bottom <= 1f)
                assertTrue("${layout.id}: $r", r.width > 0f && r.height > 0f)
            }
            assertEquals(layout.id, 1.0, rects.sumOf { (it.width * it.height).toDouble() }, 1e-6)
            assertEquals(layout.id, 0f, rects.minOf { it.left })
            assertEquals(layout.id, 0f, rects.minOf { it.top })
            assertEquals(layout.id, 1f, rects.maxOf { it.right })
            assertEquals(layout.id, 1f, rects.maxOf { it.bottom })
        }
    }

    @Test
    fun cellsAreInReadingOrder() {
        // Fotos werden in Zellenreihenfolge verteilt: zeilenweise von oben, innerhalb einer Zeile von links.
        LayoutCatalog.all.forEach { layout ->
            val sorted = layout.cells.sortedWith(compareBy({ it.y }, { it.x }))
            assertEquals(layout.id, sorted, layout.cells)
        }
    }

    @Test
    fun idsAreUnique() {
        val ids = LayoutCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun forPhotoCountReturnsOnlyMatchingLayouts() {
        for (count in LayoutCatalog.MIN_PHOTOS..LayoutCatalog.MAX_PHOTOS) {
            val layouts = LayoutCatalog.forPhotoCount(count)
            assertTrue("keine Vorlage für $count Fotos", layouts.isNotEmpty())
            assertTrue(layouts.all { it.photoCount == count })
        }
        assertEquals(emptyList<CollageLayout>(), LayoutCatalog.forPhotoCount(1))
        assertEquals(emptyList<CollageLayout>(), LayoutCatalog.forPhotoCount(10))
    }

    @Test
    fun byIdFindsLayouts() {
        assertEquals("6_l_shape", LayoutCatalog.byId("6_l_shape")?.id)
        assertEquals(null, LayoutCatalog.byId("gibt_es_nicht"))
    }

    @Test
    fun proportionsOfSelectedLayouts() {
        fun rect(id: String, index: Int) = LayoutCatalog.byId(id)!!.rects[index]

        // 2/3 + 1/3 nebeneinander
        assertEquals(CellRect(0f, 0f, 2f / 3, 1f), rect("2_two_thirds", 0))
        // L-Form: großes Foto oben links über 2/3 × 2/3
        assertEquals(CellRect(0f, 0f, 2f / 3, 2f / 3), rect("6_l_shape", 0))
        // 1 groß Mitte, Ecken-Spalten je 1/4 breit
        assertEquals(CellRect(0.25f, 0f, 0.75f, 1f), rect("5_big_center", 1))
        // Zeilen 2 + 3 + 4: unterste Zeile in Vierteln, letztes Foto ganz rechts unten
        assertEquals(CellRect(0.75f, 2f / 3, 1f, 1f), rect("9_rows_2_3_4", 8))
        // Zeilen 4 + 1 + 4: mittleres Foto über die volle Breite
        assertEquals(CellRect(0f, 1f / 3, 1f, 2f / 3), rect("9_rows_4_1_4", 4))
    }

    @Test
    fun coverageCheckDetectsBrokenLayouts() {
        // Die Prüfung selbst muss Fehler finden, sonst wäre der Abdeckungstest wertlos.
        val gap = CollageLayout("gap", 0, 2, 1, listOf(GridCell(0, 0)))
        val overlap = CollageLayout("overlap", 0, 2, 1, listOf(GridCell(0, 0, 2, 1), GridCell(1, 0)))
        val outside = CollageLayout("outside", 0, 2, 1, listOf(GridCell(0, 0), GridCell(1, 0, 2, 1)))
        assertEquals(listOf("Lücke bei (1, 0)"), coverageProblems(gap))
        assertEquals(listOf("Überlappung bei (1, 0)"), coverageProblems(overlap))
        assertTrue(coverageProblems(outside).contains("Zelle 1 liegt außerhalb des Rasters"))
    }

    @Test
    fun rowsHelperBuildsEqualRowsOnCommonGrid() {
        val layout = rowsLayout("test", 0, 2, 3, 4)
        assertEquals(12, layout.columns)
        assertEquals(3, layout.rows)
        assertEquals(listOf(6, 6, 4, 4, 4, 3, 3, 3, 3), layout.cells.map { it.width })
    }
}
