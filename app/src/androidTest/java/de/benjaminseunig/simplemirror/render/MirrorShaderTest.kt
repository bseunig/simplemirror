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
import kotlin.math.cos
import kotlin.math.sin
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

    @Test
    fun tunnelPlacesHalfSizeCopyInTheCenter() {
        // s = 0,5, eine Ebene: Das mittlere Viertel zeigt das ganze Bild verkleinert, außen bleibt das Original.
        val uniforms = ShaderUniforms(MirrorShader.MODE_ORIGINAL, tunnelLevels = 1, tunnelScale = 0.5f)
        val (source, out) = render(uniforms, 64, 64)
        for (x in 0 until 64) for (y in 0 until 64) {
            val inner = x in 16 until 48 && y in 16 until 48
            if (inner) {
                // q = c + (p − c) / s, also Quellpixel 2x − 32 (± 1 durch Abtastung an der Texelgrenze).
                val sx = (2 * x - 32).coerceIn(0, 63)
                val sy = (2 * y - 32).coerceIn(0, 63)
                assertNear("innen ($x,$y)", source.getPixel(sx, sy), out.getPixel(x, y))
            } else {
                assertEquals("außen ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            }
        }
    }

    @Test
    fun tunnelWithRotationRotatesInnerCopy() {
        // φ = 90°: Die innere Kopie ist um 90° gedreht, die äußere Ebene bleibt unverändert.
        val uniforms = ShaderUniforms(MirrorShader.MODE_ORIGINAL, tunnelLevels = 1, tunnelScale = 0.5f, tunnelRotationRadians = (Math.PI / 2).toFloat())
        val (source, out) = render(uniforms, 64, 64)
        // Ausgabepunkt (40, 24) liegt rechts oben in der inneren Kopie; d = (8,5; −7,5) → R(−90°)·d/s = (−15; −17).
        assertNear("gedreht", source.getPixel(32 - 15, 32 - 17), out.getPixel(40, 24), tolerance = 16)
        assertEquals(source.getPixel(2, 2), out.getPixel(2, 2))
    }

    @Test
    fun tunnelWithTwentyLevelsAndKaleidoscopeIsComplete() {
        val uniforms = ShaderUniforms(
            MirrorShader.MODE_KALEIDOSCOPE, count = 12, zoom = 1.3f,
            tunnelLevels = 20, tunnelScale = 0.95f, tunnelRotationRadians = 0.2f, tunnelX = 0.3f, tunnelY = 0.6f,
        )
        val (_, out) = render(uniforms, 64, 64)
        for (x in 0 until 64) for (y in 0 until 64) {
            assertNotEquals("($x,$y)", 0, Color.alpha(out.getPixel(x, y)))
        }
    }

    /** CPU-Referenz des Tunnel-Algorithmus aus SPEC 4.3, ohne Optimierung: alle Ebenen von L bis 0. */
    private fun referenceTunnel(px: Float, py: Float, w: Int, h: Int, u: ShaderUniforms): Pair<Float, Float> {
        val m = minOf(w, h).toFloat()
        val kx = w / m
        val ky = h / m
        for (i in u.tunnelLevels downTo 0) {
            val angle = -i * u.tunnelRotationRadians
            val dx = (px - u.tunnelX) * kx
            val dy = (py - u.tunnelY) * ky
            val scale = Math.pow(u.tunnelScale.toDouble(), i.toDouble()).toFloat()
            val vx = (cos(angle) * dx - sin(angle) * dy) / scale
            val vy = (sin(angle) * dx + cos(angle) * dy) / scale
            val qx = u.tunnelX + vx / kx
            val qy = u.tunnelY + vy / ky
            if (qx in 0f..1f && qy in 0f..1f) return qx to qy
        }
        return px to py
    }

    @Test
    fun optimizedTunnelMatchesReferenceAlgorithm() {
        val configs = listOf(
            ShaderUniforms(MirrorShader.MODE_ORIGINAL, tunnelLevels = 20, tunnelScale = 0.5f, tunnelRotationRadians = (Math.PI / 4).toFloat(), tunnelX = 0.3f, tunnelY = 0.6f),
            ShaderUniforms(MirrorShader.MODE_ORIGINAL, tunnelLevels = 20, tunnelScale = 0.95f, tunnelRotationRadians = (-Math.PI / 6).toFloat()),
            ShaderUniforms(MirrorShader.MODE_ORIGINAL, tunnelLevels = 7, tunnelScale = 0.75f, tunnelRotationRadians = 0.17f, tunnelX = 0.9f, tunnelY = 0.1f),
        )
        val w = 64
        val h = 48
        for (u in configs) {
            val (source, out) = render(u, w, h)
            var mismatches = 0
            for (x in 0 until w) for (y in 0 until h) {
                val (qx, qy) = referenceTunnel((x + 0.5f) / w, (y + 0.5f) / h, w, h, u)
                val expected = source.getPixel((qx * w).toInt().coerceIn(0, w - 1), (qy * h).toInt().coerceIn(0, h - 1))
                if (colorDistance(expected, out.getPixel(x, y)) > 16) mismatches++
            }
            // Pixel genau auf einer Ebenengrenze können durch Rundung zur Nachbarebene kippen.
            assertTrue("$u: $mismatches von ${w * h} Pixeln weichen ab", mismatches <= w * h / 100)
        }
    }
}
