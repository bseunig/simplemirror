package de.benjaminseunig.simplemirror.image

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PixelSize(val width: Int, val height: Int) {

    /** Proportional verkleinert, sodass die längere Kante höchstens [maxEdge] ist. Nie vergrößert. */
    fun fitInto(maxEdge: Int): PixelSize {
        require(width > 0 && height > 0) { "Ungültige Größe: $width × $height" }
        require(maxEdge > 0) { "maxEdge muss positiv sein" }
        val longest = max(width, height)
        if (longest <= maxEdge) return this
        val scale = maxEdge.toDouble() / longest
        return PixelSize(
            width = (width * scale).roundToInt().coerceIn(1, maxEdge),
            height = (height * scale).roundToInt().coerceIn(1, maxEdge),
        )
    }

    val pixels: Long get() = width.toLong() * height

    /**
     * Proportional verkleinert, bis höchstens [maxPixels] Pixel und [maxEdge] px Kantenlänge erreicht sind.
     * Abgerundet, damit beide Grenzen sicher eingehalten werden. Nie vergrößert.
     */
    fun limitTo(maxPixels: Long, maxEdge: Int): PixelSize {
        require(width > 0 && height > 0) { "Ungültige Größe: $width × $height" }
        val scale = minOf(
            1.0,
            sqrt(maxPixels.toDouble() / pixels),
            maxEdge.toDouble() / max(width, height),
        )
        if (scale >= 1.0) return this
        return PixelSize(
            width = floor(width * scale).toInt().coerceAtLeast(1),
            height = floor(height * scale).toInt().coerceAtLeast(1),
        )
    }

    /** Beide Kanten mit [factor] multipliziert und abgerundet, mindestens 1 px. */
    fun scaledBy(factor: Double) = PixelSize(
        width = floor(width * factor).toInt().coerceAtLeast(1),
        height = floor(height * factor).toInt().coerceAtLeast(1),
    )
}
