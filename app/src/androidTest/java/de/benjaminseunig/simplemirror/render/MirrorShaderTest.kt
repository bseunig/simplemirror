package de.benjaminseunig.simplemirror.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Picture
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MirrorShaderTest {

    private val width = 64
    private val height = 32

    // Jede Spalte und Zeile hat eine eindeutige Farbe: Rot = Spalte, Grün = Zeile.
    private val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until width) for (y in 0 until height) {
            setPixel(x, y, Color.rgb(x * 4, y * 8, 128))
        }
    }

    private fun render(mode: Int, axisX: Float = 0.5f, axisY: Float = 0.5f, sideX: Float = -1f, sideY: Float = -1f): Bitmap {
        val shader = createMirrorShader(mirrorTiledShader(source, linear = false))
        shader.setUniforms(
            ShaderUniforms(mode, axisX, axisY, sideX, sideY),
            width.toFloat(), height.toFloat(), width.toFloat(), height.toFloat(),
        )
        return renderOnGpu(Paint().apply { this.shader = shader })
    }

    // RuntimeShader läuft nur auf der GPU: Ein Picture mit GPU-Features rendert Android als HARDWARE-Bitmap.
    private fun renderOnGpu(paint: Paint): Bitmap {
        val picture = Picture()
        picture.beginRecording(width, height).drawPaint(paint)
        picture.endRecording()
        val hardware = Bitmap.createBitmap(picture, width, height, Bitmap.Config.HARDWARE)
        return hardware.copy(Bitmap.Config.ARGB_8888, false).also { hardware.recycle() }
    }

    @Test
    fun originalIsIdentity() {
        val out = render(MirrorShader.MODE_ORIGINAL)
        for (x in 0 until width) for (y in 0 until height) {
            assertEquals("($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
        }
    }

    @Test
    fun mirrorHorizontalLeftTemplate() {
        val out = render(MirrorShader.MODE_MIRROR_H)
        for (x in 0 until width / 2) for (y in 0 until height) {
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            assertEquals("Spiegel ($x,$y)", out.getPixel(x, y), out.getPixel(width - 1 - x, y))
        }
    }

    @Test
    fun mirrorHorizontalRightTemplate() {
        val out = render(MirrorShader.MODE_MIRROR_H, sideX = 1f)
        for (x in width / 2 until width) for (y in 0 until height) {
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            assertEquals("Spiegel ($x,$y)", out.getPixel(x, y), out.getPixel(width - 1 - x, y))
        }
    }

    @Test
    fun mirrorVerticalTopTemplate() {
        val out = render(MirrorShader.MODE_MIRROR_V)
        for (x in 0 until width) for (y in 0 until height / 2) {
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), out.getPixel(x, y))
            assertEquals("Spiegel ($x,$y)", out.getPixel(x, y), out.getPixel(x, height - 1 - y))
        }
    }

    @Test
    fun mirrorQuadBottomRightTemplate() {
        val out = render(MirrorShader.MODE_MIRROR_QUAD, sideX = 1f, sideY = 1f)
        for (x in width / 2 until width) for (y in height / 2 until height) {
            val px = out.getPixel(x, y)
            assertEquals("Vorlage ($x,$y)", source.getPixel(x, y), px)
            assertEquals(px, out.getPixel(width - 1 - x, y))
            assertEquals(px, out.getPixel(x, height - 1 - y))
            assertEquals(px, out.getPixel(width - 1 - x, height - 1 - y))
        }
    }

    @Test
    fun offCenterAxisNeverProducesEmptyPixels() {
        val out = render(MirrorShader.MODE_MIRROR_QUAD, axisX = 0.1f, axisY = 0.9f, sideX = -1f, sideY = 1f)
        for (x in 0 until width) for (y in 0 until height) {
            assertNotEquals("($x,$y)", 0, Color.alpha(out.getPixel(x, y)))
        }
    }
}
