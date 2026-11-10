package de.benjaminseunig.simplemirror.collage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CollageGeometryTest {

    private val noSpacing = CollageDesign(innerSpacing = 0f, outerMargin = 0f)

    private fun assertRect(expected: CellRect, actual: CellRect, delta: Float = 1e-3f) {
        assertEquals("left", expected.left, actual.left, delta)
        assertEquals("top", expected.top, actual.top, delta)
        assertEquals("right", expected.right, actual.right, delta)
        assertEquals("bottom", expected.bottom, actual.bottom, delta)
    }

    @Test
    fun defaultDesignMatchesSpec() {
        val design = CollageDesign()
        assertEquals(AspectRatio.R1_1, design.aspect)
        assertEquals(0.015f, design.innerSpacing)
        assertEquals(0.015f, design.outerMargin)
        assertEquals(0f, design.cornerRadius)
        assertEquals(0xFFFFFFFF.toInt(), design.backgroundColor)
    }

    @Test
    fun withoutSpacingCellsAreTheScaledLayoutRects() {
        LayoutCatalog.all.forEach { layout ->
            val rects = layout.cellRects(1000f, 800f, noSpacing)
            rects.zip(layout.rects).forEach { (actual, normalized) ->
                assertRect(
                    CellRect(normalized.left * 1000, normalized.top * 800, normalized.right * 1000, normalized.bottom * 800),
                    actual,
                )
            }
        }
    }

    @Test
    fun spacingIsMeasuredOnTheShorterEdge() {
        // 2000 × 1000, Innenabstand 2 % und Außenrand 5 % der kürzeren Kante = 20 px bzw. 50 px.
        val design = CollageDesign(innerSpacing = 0.02f, outerMargin = 0.05f)
        val rects = LayoutCatalog.byId("2_side_by_side")!!.cellRects(2000f, 1000f, design)
        assertRect(CellRect(50f, 50f, 990f, 950f), rects[0])
        assertRect(CellRect(1010f, 50f, 1950f, 950f), rects[1])
    }

    @Test
    fun neighboursAreSeparatedByExactlyOneInnerSpacing() {
        val design = CollageDesign(innerSpacing = 0.03f, outerMargin = 0.01f)
        val gap = 0.03f * 900
        LayoutCatalog.all.forEach { layout ->
            val rects = layout.cellRects(1200f, 900f, design)
            for (i in rects.indices) for (j in rects.indices) {
                if (i == j) continue
                val a = layout.cells[i]
                val b = layout.cells[j]
                val overlapsVertically = a.y < b.y + b.height && b.y < a.y + a.height
                val overlapsHorizontally = a.x < b.x + b.width && b.x < a.x + a.width
                if (a.x + a.width == b.x && overlapsVertically) {
                    assertEquals("${layout.id} $i|$j", gap, rects[j].left - rects[i].right, 1e-2f)
                }
                if (a.y + a.height == b.y && overlapsHorizontally) {
                    assertEquals("${layout.id} $i/$j", gap, rects[j].top - rects[i].bottom, 1e-2f)
                }
            }
        }
    }

    @Test
    fun outerMarginSurroundsAllCells() {
        val design = CollageDesign(innerSpacing = 0.02f, outerMargin = 0.04f)
        val margin = 0.04f * 1080
        LayoutCatalog.all.forEach { layout ->
            val rects = layout.cellRects(1080f, 1920f, design)
            assertEquals(layout.id, margin, rects.minOf { it.left }, 1e-2f)
            assertEquals(layout.id, margin, rects.minOf { it.top }, 1e-2f)
            assertEquals(layout.id, 1080 - margin, rects.maxOf { it.right }, 1e-2f)
            assertEquals(layout.id, 1920 - margin, rects.maxOf { it.bottom }, 1e-2f)
        }
    }

    @Test
    fun aspectRatiosMatchSpecList() {
        assertEquals(
            listOf("1:1", "4:5", "3:4", "2:3", "9:16", "4:3", "16:9"),
            AspectRatio.entries.map { "${it.width}:${it.height}" },
        )
    }

    // --- Ausschnitt je Zelle -------------------------------------------------------------------

    @Test
    fun coverFillsWiderCellByCroppingTopAndBottom() {
        // Foto 4:3 in Zelle 2:1: volle Breite, Höhe (4/3) / 2 = 2/3, mittig.
        assertRect(CellRect(0f, 1f / 6, 1f, 5f / 6), CellCrop().visibleRect(cellAspect = 2f, photoAspect = 4f / 3))
    }

    @Test
    fun coverFillsTallerCellByCroppingLeftAndRight() {
        // Foto 4:3 in quadratischer Zelle: volle Höhe, Breite 1 / (4/3) = 3/4, mittig.
        assertRect(CellRect(0.125f, 0f, 0.875f, 1f), CellCrop().visibleRect(cellAspect = 1f, photoAspect = 4f / 3))
    }

    @Test
    fun visibleRectAlwaysFillsTheCellWithoutGaps() {
        // Ausschnitt liegt im Foto und hat in Pixeln genau das Seitenverhältnis der Zelle.
        val random = Random(7)
        repeat(2000) {
            val cellAspect = random.nextDouble(0.2, 5.0).toFloat()
            val photoAspect = random.nextDouble(0.2, 5.0).toFloat()
            val crop = CellCrop(random.nextFloat() * 3 - 1, random.nextFloat() * 3 - 1, random.nextFloat() * 6)
            val r = crop.visibleRect(cellAspect, photoAspect)
            assertTrue("$crop $r", r.left >= -1e-5f && r.top >= -1e-5f && r.right <= 1 + 1e-5f && r.bottom <= 1 + 1e-5f)
            assertEquals("$crop", cellAspect, r.width * photoAspect / r.height, cellAspect * 1e-3f)
        }
    }

    @Test
    fun zoomIsLimitedToOneToFour() {
        val cell = 1f
        val photo = 1f
        assertRect(CellRect(0f, 0f, 1f, 1f), CellCrop(zoom = 0.3f).visibleRect(cell, photo))
        assertRect(CellRect(0.375f, 0.375f, 0.625f, 0.625f), CellCrop(zoom = 9f).visibleRect(cell, photo))
        assertEquals(1f, CellCrop().zoomed(0.1f, 0.5f, 0.5f, cell, photo).zoom)
        assertEquals(4f, CellCrop().zoomed(100f, 0.5f, 0.5f, cell, photo).zoom)
    }

    @Test
    fun panFollowsTheFingerAndStopsAtTheEdge() {
        val crop = CellCrop(zoom = 2f)
        // Sichtbar ist die Hälfte des Fotos; Finger um eine halbe Zellbreite nach rechts → Ausschnitt ein Viertel nach links.
        val moved = crop.panned(dx = 0.5f, dy = 0f, cellAspect = 1f, photoAspect = 1f)
        assertEquals(0.25f, moved.centerX, 1e-5f)
        assertEquals(0.5f, moved.centerY, 1e-5f)
        // Weiter nach rechts geht es nicht: linker Rand des Fotos ist erreicht.
        val atEdge = moved.panned(dx = 3f, dy = 0f, cellAspect = 1f, photoAspect = 1f)
        assertEquals(0.25f, atEdge.centerX, 1e-5f)
    }

    @Test
    fun panAtCoverZoomOnlyMovesAlongTheCroppedAxis() {
        // Foto 4:3 in quadratischer Zelle: waagerecht ist Spielraum, senkrecht nicht.
        val moved = CellCrop().panned(dx = -0.1f, dy = 0.4f, cellAspect = 1f, photoAspect = 4f / 3)
        assertEquals(0.5f + 0.1f * 0.75f, moved.centerX, 1e-5f)
        assertEquals(0.5f, moved.centerY, 1e-5f)
    }

    @Test
    fun zoomKeepsThePointUnderTheFingersInPlace() {
        val before = CellCrop(zoom = 1.5f)
        val focusX = 0.3f
        val focusY = 0.6f
        val rectBefore = before.visibleRect(1f, 1f)
        val photoPoint = rectBefore.left + focusX * rectBefore.width to rectBefore.top + focusY * rectBefore.height
        val after = before.zoomed(1.6f, focusX, focusY, 1f, 1f)
        val rectAfter = after.visibleRect(1f, 1f)
        assertEquals(2.4f, after.zoom, 1e-5f)
        assertEquals(photoPoint.first, rectAfter.left + focusX * rectAfter.width, 1e-5f)
        assertEquals(photoPoint.second, rectAfter.top + focusY * rectAfter.height, 1e-5f)
    }

    @Test
    fun clampedRemovesOutOfRangeWishes() {
        assertEquals(CellCrop(0.5f, 0.5f, 1f), CellCrop(0.9f, 0.1f, 0.5f).clamped(1f, 1f))
        assertEquals(CellCrop(0.875f, 0.125f, 4f), CellCrop(2f, -1f, 8f).clamped(1f, 1f))
    }
}
