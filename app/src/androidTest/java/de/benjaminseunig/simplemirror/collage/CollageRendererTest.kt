package de.benjaminseunig.simplemirror.collage

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.benjaminseunig.simplemirror.image.PixelSize
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Collage-Renderer mit einfarbigen Testbildern (SPEC 11). */
@RunWith(AndroidJUnit4::class)
class CollageRendererTest {

    private val cellColors = listOf(
        Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN,
        Color.MAGENTA, Color.rgb(255, 128, 0), Color.rgb(128, 0, 255), Color.rgb(0, 128, 64),
    )
    private val background = Color.rgb(40, 40, 40)

    private fun distance(a: Int, b: Int) = max(
        abs(Color.red(a) - Color.red(b)),
        max(abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))),
    )

    private fun render(layout: CollageLayout, design: CollageDesign, size: PixelSize): Bitmap = runBlocking {
        renderCollage(
            layout = layout,
            design = design,
            size = size,
            crops = List(layout.photoCount) { CellCrop() },
            loadPhoto = { index, _ ->
                Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(cellColors[index]) }
            },
        )
    }

    @Test
    fun everyCellHasItsColorAndGapsHaveTheBackground() {
        val design = CollageDesign(innerSpacing = 0.04f, outerMargin = 0.06f, backgroundColor = background)
        val size = PixelSize(600, 750)
        LayoutCatalog.all.forEach { layout ->
            val out = render(layout, design, size)
            val rects = layout.cellRects(600f, 750f, design)
            rects.forEachIndexed { i, r ->
                val center = out.getPixel(((r.left + r.right) / 2).roundToInt(), ((r.top + r.bottom) / 2).roundToInt())
                assertTrue("${layout.id} Zelle $i", distance(cellColors[i], center) <= 2)
                // Ein Pixel innerhalb jeder Kante: noch Zellfarbe, also ist die Zelle vollständig gefüllt.
                val inside = listOf(
                    r.left + 2 to (r.top + r.bottom) / 2, r.right - 2 to (r.top + r.bottom) / 2,
                    (r.left + r.right) / 2 to r.top + 2, (r.left + r.right) / 2 to r.bottom - 2,
                )
                inside.forEach { (x, y) ->
                    assertTrue("${layout.id} Zelle $i Rand", distance(cellColors[i], out.getPixel(x.toInt(), y.toInt())) <= 2)
                }
            }
            // Außenrand und Abstände: Mitte jedes Spalts zwischen Nachbarn hat die Hintergrundfarbe.
            assertEquals("${layout.id} Rand", background, out.getPixel(10, 375))
            assertEquals("${layout.id} Rand", background, out.getPixel(300, 10))
            for (i in rects.indices) for (j in rects.indices) {
                val a = rects[i]
                val b = rects[j]
                if (abs(b.left - a.right - 0.04f * 600) < 1f && a.top < b.bottom && b.top < a.bottom) {
                    val y = (max(a.top, b.top) + minOf(a.bottom, b.bottom)) / 2
                    assertEquals("${layout.id} Spalt $i|$j", background, out.getPixel(((a.right + b.left) / 2).roundToInt(), y.roundToInt()))
                }
                if (abs(b.top - a.bottom - 0.04f * 600) < 1f && a.left < b.right && b.left < a.right) {
                    val x = (max(a.left, b.left) + minOf(a.right, b.right)) / 2
                    assertEquals("${layout.id} Spalt $i/$j", background, out.getPixel(x.roundToInt(), ((a.bottom + b.top) / 2).roundToInt()))
                }
            }
            out.recycle()
        }
    }

    @Test
    fun roundedCornersShowTheBackground() {
        // Radius 10 % von 1000 px = 100 px; die äußerste Ecke liegt außerhalb des Kreisbogens.
        val design = CollageDesign(innerSpacing = 0f, outerMargin = 0f, cornerRadius = 0.1f, backgroundColor = background)
        val out = render(LayoutCatalog.byId("4_grid")!!, design, PixelSize(1000, 1000))
        assertEquals(background, out.getPixel(3, 3))
        assertEquals(background, out.getPixel(496, 3))
        assertEquals(background, out.getPixel(996, 996))
        // 100 px vom Rand (Mittelpunkt des Bogens) und auf der Kante weit weg von Ecken: Zellfarbe.
        assertTrue(distance(cellColors[0], out.getPixel(100, 100)) <= 2)
        assertTrue(distance(cellColors[0], out.getPixel(250, 2)) <= 2)
        // Auf der Diagonalen: Bogen bei 100 − 100/√2 ≈ 29 px.
        assertEquals(background, out.getPixel(25, 25))
        assertTrue(distance(cellColors[0], out.getPixel(34, 34)) <= 2)
    }

    @Test
    fun cropSelectsTheVisibleSection() {
        // Foto links rot, rechts blau; Zoom 2 mit Ausschnitt ganz rechts zeigt nur Blau.
        val photo = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until 400) for (y in 0 until 400) setPixel(x, y, if (x < 200) Color.RED else Color.BLUE)
        }
        val layout = LayoutCatalog.byId("2_side_by_side")!!
        val design = CollageDesign(innerSpacing = 0f, outerMargin = 0f)
        val out = runBlocking {
            renderCollage(
                layout, design, PixelSize(800, 400),
                crops = listOf(CellCrop(centerX = 1f, zoom = 2f), CellCrop(centerX = 0f, zoom = 2f)),
                loadPhoto = { _, _ -> photo.copy(Bitmap.Config.ARGB_8888, false) },
            )
        }
        assertTrue(distance(Color.BLUE, out.getPixel(20, 200)) <= 2)
        assertTrue(distance(Color.BLUE, out.getPixel(380, 200)) <= 2)
        assertTrue(distance(Color.RED, out.getPixel(420, 200)) <= 2)
        assertTrue(distance(Color.RED, out.getPixel(780, 200)) <= 2)
    }

    @Test
    fun loaderReceivesTheSizeTheCellNeeds() {
        val requested = mutableListOf<PixelSize>()
        runBlocking {
            renderCollage(
                LayoutCatalog.byId("2_stacked")!!, CollageDesign(innerSpacing = 0f, outerMargin = 0f), PixelSize(1000, 1000),
                crops = listOf(CellCrop(), CellCrop(zoom = 2f)),
                loadPhoto = { index, targetSize ->
                    requested += targetSize(PixelSize(8000, 6000))
                    Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(cellColors[index]) }
                },
            )
        }
        // Zelle 1000 × 500 (2:1) aus 4:3: Cover braucht 1000 px Breite, bei Zoom 2 das Doppelte.
        assertEquals(PixelSize(1000, 750), requested[0])
        assertEquals(PixelSize(2000, 1500), requested[1])
    }
}
