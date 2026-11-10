package de.benjaminseunig.simplemirror.effect

enum class EffectType {
    ORIGINAL,
    MIRROR_H,
    MIRROR_V,
    MIRROR_QUAD,
}

/** Welche Seite einer Achse als Vorlage dient: START = links bzw. oben, END = rechts bzw. unten. */
enum class Side { START, END }

const val POSITION_MIN = 0.1f
const val POSITION_MAX = 0.9f
const val POSITION_DEFAULT = 0.5f

private fun Float.toPosition() = coerceIn(POSITION_MIN, POSITION_MAX)

/** Eine Spiegelachse: senkrecht bei MIRROR_H (Position = x), waagerecht bei MIRROR_V (Position = y). */
data class AxisParams(
    val position: Float = POSITION_DEFAULT,
    val template: Side = Side.START,
) {
    fun withPosition(value: Float) = copy(position = value.toPosition())
}

/** Zwei Achsen durch ein Zentrum; der Vorlage-Quadrant ergibt sich aus den beiden Seiten. */
data class QuadParams(
    val centerX: Float = POSITION_DEFAULT,
    val centerY: Float = POSITION_DEFAULT,
    val templateX: Side = Side.START,
    val templateY: Side = Side.START,
) {
    fun withCenter(x: Float = centerX, y: Float = centerY) =
        copy(centerX = x.toPosition(), centerY = y.toPosition())
}

/** Gewähltes Muster und die Parameter aller Muster – sie bleiben beim Wechsel erhalten. */
data class EffectSettings(
    val type: EffectType = EffectType.MIRROR_H,
    val mirrorH: AxisParams = AxisParams(),
    val mirrorV: AxisParams = AxisParams(),
    val quad: QuadParams = QuadParams(),
) {
    val hasPosition: Boolean get() = type != EffectType.ORIGINAL

    /** Setzt die Position (Achse bzw. Zentrum); jedes Muster nimmt die passende Koordinate, null = unverändert. */
    fun withPosition(x: Float?, y: Float?): EffectSettings = when (type) {
        EffectType.ORIGINAL -> this
        EffectType.MIRROR_H -> if (x == null) this else copy(mirrorH = mirrorH.withPosition(x))
        EffectType.MIRROR_V -> if (y == null) this else copy(mirrorV = mirrorV.withPosition(y))
        EffectType.MIRROR_QUAD -> copy(quad = quad.withCenter(x ?: quad.centerX, y ?: quad.centerY))
    }

    /** Setzt die Vorlage-Seite je Achse, analog zu [withPosition]. */
    fun withTemplate(x: Side?, y: Side?): EffectSettings = when (type) {
        EffectType.ORIGINAL -> this
        EffectType.MIRROR_H -> if (x == null) this else copy(mirrorH = mirrorH.copy(template = x))
        EffectType.MIRROR_V -> if (y == null) this else copy(mirrorV = mirrorV.copy(template = y))
        EffectType.MIRROR_QUAD -> copy(quad = quad.copy(templateX = x ?: quad.templateX, templateY = y ?: quad.templateY))
    }

    fun resetCurrent(): EffectSettings = when (type) {
        EffectType.ORIGINAL -> this
        EffectType.MIRROR_H -> copy(mirrorH = AxisParams())
        EffectType.MIRROR_V -> copy(mirrorV = AxisParams())
        EffectType.MIRROR_QUAD -> copy(quad = QuadParams())
    }
}
