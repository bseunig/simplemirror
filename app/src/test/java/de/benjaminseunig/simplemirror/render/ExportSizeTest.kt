package de.benjaminseunig.simplemirror.render

import de.benjaminseunig.simplemirror.image.PixelSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ExportSizeTest {

    private fun exportSize(width: Int, height: Int) = MirrorExporter.exportSize(PixelSize(width, height))

    @Test
    fun smallImageKeepsOriginalResolution() {
        assertEquals(PixelSize(4000, 3000), exportSize(4000, 3000))
    }

    @Test
    fun exactly24MegapixelsIsUnchanged() {
        assertEquals(PixelSize(6000, 4000), exportSize(6000, 4000))
    }

    @Test
    fun fiftyMegapixelPhotoIsCappedAt24Megapixels() {
        val size = exportSize(8160, 6144)
        assertEquals(PixelSize(5645, 4250), size)
        assertTrue(size.pixels <= 24_000_000)
    }

    @Test
    fun widePanoramaIsLimitedByEdgeLength() {
        assertEquals(PixelSize(8192, 819), exportSize(20000, 2000))
    }

    @Test
    fun tallImageIsLimitedByEdgeLength() {
        assertEquals(PixelSize(2048, 8192), exportSize(3000, 12000))
    }

    @Test
    fun limitsAndAspectRatioHoldForRandomSizes() {
        val random = Random(42)
        repeat(2000) {
            val original = PixelSize(random.nextInt(1, 30_000), random.nextInt(1, 30_000))
            val size = MirrorExporter.exportSize(original)
            assertTrue("$original → $size", size.pixels <= MirrorExporter.MAX_PIXELS)
            assertTrue("$original → $size", size.width <= MirrorExporter.MAX_EDGE && size.height <= MirrorExporter.MAX_EDGE)
            assertTrue("$original → $size", size.width <= original.width && size.height <= original.height)
            // Durch Abrunden weicht jede Kante um höchstens 1 px vom exakten Verhältnis ab.
            val expectedHeight = size.width.toDouble() * original.height / original.width
            assertTrue("$original → $size", abs(size.height - expectedHeight) <= 1.0 + original.height.toDouble() / original.width)
        }
    }

    @Test
    fun retryFactorShrinksBothEdges() {
        assertEquals(PixelSize(3951, 2975), PixelSize(5645, 4250).scaledBy(MirrorExporter.RETRY_FACTOR))
    }
}
