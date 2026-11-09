package de.benjaminseunig.simplemirror.image

import org.junit.Assert.assertEquals
import org.junit.Test

class PixelSizeTest {

    @Test
    fun smallImageIsNotUpscaled() {
        assertEquals(PixelSize(800, 600), PixelSize(800, 600).fitInto(2048))
    }

    @Test
    fun exactFitIsUnchanged() {
        assertEquals(PixelSize(2048, 1024), PixelSize(2048, 1024).fitInto(2048))
    }

    @Test
    fun landscape50MpIsScaledToMaxEdge() {
        assertEquals(PixelSize(2048, 1542), PixelSize(8160, 6144).fitInto(2048))
    }

    @Test
    fun portraitIsScaledByHeight() {
        assertEquals(PixelSize(1542, 2048), PixelSize(6144, 8160).fitInto(2048))
    }

    @Test
    fun extremePanoramaKeepsAtLeastOnePixel() {
        assertEquals(PixelSize(256, 1), PixelSize(100_000, 10).fitInto(256))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroSizeIsRejected() {
        PixelSize(0, 100).fitInto(2048)
    }
}
