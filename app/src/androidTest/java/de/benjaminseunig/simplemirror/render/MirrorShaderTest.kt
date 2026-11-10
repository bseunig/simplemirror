package de.benjaminseunig.simplemirror.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Picture
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.max

@RunWith(AndroidJUnit4::class)
class MirrorShaderTest {

    // Jede Spalte und Zeile hat eine eindeutige Farbe: Rot = Spalte, Grün = Zeile.
    private fun testImage(width: Int, height: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until width) for (y in 0 until height) {
                setPixel(x, y, Color.rgb(x * 255 / (width - 1), y * 255 / (height - 1), 128))
            }
        }

    private fun render(uniforms: ShaderUniforms, width: Int = 64, height: Int = 32): Pair<Bitmap, Bitmap> {
        val source = testImage(width, height)
        val shader = createMirrorShader(mirrorTiledShader(source, linear = false))
        shader.setUniforms(uniforms, width.toFloat(), height.toFloat(), width.toFloat(), height.toFloat())
        return source to renderOnGpu(Paint().apply { this.shader = shader }, width, height)
    }

    // RuntimeShader läuft nur auf der GPU: Ein Picture mit GPU-Features rendert Android als HARDWARE-Bitmap.
    private fun renderOnGpu(paint: Paint, width: Int, height: Int): Bitmap {
        val picture = Picture()
        picture.beginRecording(width, height).drawPaint(paint)
        picture.endRecording()
        val hardware = Bitmap.createBitmap(picture, width, height, Bitmap.Config.HARDWARE)
        return hardware.copy(Bitmap.Config.ARGB_8888, false).also { hardware.recycle() }
    }

    private fun colorDistance(a: Int, b: Int) = max(
        abs(Color.red(a) - Color.red(b)),
        max(abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))),
    )

    /** Nächster-Nachbar-Abtastung kann an Texelgrenzen durch Rundung um ein Texel springen. */
    private fun assertNear(message: String, expected: Int, actual: Int, tolerance: Int = 12) {
        val detail = "${Integer.toHexString(expected)} vs ${Integer.toHexString(actual)}"
        assertTrue("$message: $detail", colorDistance(expected, actual) <= tolerance)
    }

    @Test
    fun originalIsIdentity() {
        val (source, out) = render(ShaderUniforms(MirrorShader.MODE_ORIGINAL))
        for (x in 0 until out.width) for (y in 0 until out.height) {
            assertEquals("($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
        }
    }

    @Test
    fun mirrorHorizontalLeftTemplate() {
        val (source, out) = render(ShaderUniforms(MirrorShader.MODE_MIRROR_H))
        for (x in 0 until out.width / 2) for (y in 0 until out.height) {
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            assertEquals("Spiegel ($x,$y)", out.getPixel(x, y), out.getPixel(out.width - 1 - x, y))
        }
    }

    @Test
    fun mirrorHorizontalRightTemplate() {
        val (source, out) = render(ShaderUniforms(MirrorShader.MODE_MIRROR_H, sideX = 1f))
        for (x in out.width / 2 until out.width) for (y in 0 until out.height) {
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            assertEquals("Spiegel ($x,$y)", out.getPixel(x, y), out.getPixel(out.width - 1 - x, y))
        }
    }

    @Test
    fun mirrorVerticalTopTemplate() {
        val (source, out) = render(ShaderUniforms(MirrorShader.MODE_MIRROR_V))
        for (x in 0 until out.width) for (y in 0 until out.height / 2) {
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            assertEquals("Spiegel ($x,$y)", out.getPixel(x, y), out.getPixel(x, out.height - 1 - y))
        }
    }

    @Test
    fun mirrorQuadBottomRightTemplate() {
        val (source, out) = render(ShaderUniforms(MirrorShader.MODE_MIRROR_QUAD, sideX = 1f, sideY = 1f))
        val w = out.width
        val h = out.height
        for (x in w / 2 until w) for (y in h / 2 until h) {
            val px = out.getPixel(x, y)
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), px)
            assertEquals(px, out.getPixel(w - 1 - x, y))
            assertEquals(px, out.getPixel(x, h - 1 - y))
            assertEquals(px, out.getPixel(w - 1 - x, h - 1 - y))
        }
    }

    @Test
    fun offCenterAxisNeverProducesEmptyPixels() {
        val uniforms = ShaderUniforms(MirrorShader.MODE_MIRROR_QUAD, axisX = 0.1f, axisY = 0.9f, sideX = -1f, sideY = 1f)
        val (_, out) = render(uniforms)
        for (x in 0 until out.width) for (y in 0 until out.height) {
            assertNotEquals("($x,$y)", 0, Color.alpha(out.getPixel(x, y)))
        }
    }

    @Test
    fun stripesAlternateAndJoinSeamlessly() {
        // 60 px Breite, 3 Streifen à 20 px: Streifen 1 ist das Spiegelbild von 0 und 2.
        val (_, out) = render(ShaderUniforms(MirrorShader.MODE_STRIPES_H, count = 3, offsetX = 0.3f), width = 60)
        for (k in 0 until 20) for (y in 0 until out.height) {
            assertEquals("Naht 0|1 bei $k", out.getPixel(19 - k, y), out.getPixel(20 + k, y))
            assertEquals("Naht 1|2 bei $k", out.getPixel(39 - k, y), out.getPixel(40 + k, y))
            assertEquals("Streifen 0 = 2 bei $k", out.getPixel(k, y), out.getPixel(40 + k, y))
        }
    }

    @Test
    fun gridIsMirroredInBothDirections() {
        val (_, out) = render(ShaderUniforms(MirrorShader.MODE_GRID, count = 2, offsetX = 0.7f, offsetY = 0.2f))
        val w = out.width
        val h = out.height
        for (x in 0 until w / 2) for (y in 0 until h / 2) {
            val px = out.getPixel(x, y)
            assertEquals(px, out.getPixel(w - 1 - x, y))
            assertEquals(px, out.getPixel(x, h - 1 - y))
        }
    }

    @Test
    fun kaleidoscopeIsMirrorSymmetricAtSegmentBoundary() {
        // Ohne Drehung liegt eine Segmentgrenze auf der waagerechten Linie durch das Zentrum.
        for (segments in listOf(6, 12)) {
            val (_, out) = render(ShaderUniforms(MirrorShader.MODE_KALEIDOSCOPE, count = segments), 64, 64)
            for (x in 0 until 64) for (y in 0 until 32) {
                assertNear("N=$segments ($x,$y)", out.getPixel(x, y), out.getPixel(x, 63 - y))
            }
        }
    }

    @Test
    fun kaleidoscopeWithFourSegmentsIsRotationSymmetric() {
        // Bei N = 4 bildet eine Drehung um 90° Pixelmitten exakt auf Pixelmitten ab.
        val (_, out) = render(ShaderUniforms(MirrorShader.MODE_KALEIDOSCOPE, count = 4, rotationRadians = 0.3f), 64, 64)
        for (x in 0 until 64) for (y in 0 until 64) {
            assertNear("($x,$y)", out.getPixel(x, y), out.getPixel(63 - y, x))
        }
    }

    @Test
    fun rotationWithFourSegmentsIsRotationSymmetric() {
        val (_, out) = render(ShaderUniforms(MirrorShader.MODE_ROTATION, count = 4, zoom = 1.5f), 64, 64)
        for (x in 0 until 64) for (y in 0 until 64) {
            assertNear("($x,$y)", out.getPixel(x, y), out.getPixel(63 - y, x))
        }
    }

    @Test
    fun radialModesNeverProduceEmptyPixels() {
        for (mode in listOf(MirrorShader.MODE_KALEIDOSCOPE, MirrorShader.MODE_ROTATION)) {
            val uniforms = ShaderUniforms(mode, axisX = 0f, axisY = 1f, count = 16, sourceX = 1f, sourceY = 0f, zoom = 2f)
            val (_, out) = render(uniforms)
            for (x in 0 until out.width) for (y in 0 until out.height) {
                assertNotEquals("mode=$mode ($x,$y)", 0, Color.alpha(out.getPixel(x, y)))
            }
        }
    }
}
