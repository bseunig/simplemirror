package de.benjaminseunig.simplemirror.image

import kotlin.math.max
import kotlin.math.roundToInt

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
}
