package de.benjaminseunig.simplemirror.effect

import kotlin.math.roundToInt

enum class EffectType {
    ORIGINAL,
    MIRROR_H,
    MIRROR_V,
    MIRROR_QUAD,
    STRIPES_H,
    STRIPES_V,
    GRID,
    KALEIDOSCOPE,
    ROTATION,
}

/** Welche Seite einer Achse als Vorlage dient: START = links bzw. oben, END = rechts bzw. unten. */
enum class Side { START, END }

/** Parameter, die per Slider bzw. Auswahl geändert werden; Achse und Zentrum laufen über withPosition. */
enum class Param { COUNT, OFFSET, OFFSET_X, OFFSET_Y, ROTATION, ZOOM, SOURCE_X, SOURCE_Y }

const val POSITION_MIN = 0.1f
const val POSITION_MAX = 0.9f
const val POSITION_DEFAULT = 0.5f

private fun Float.toPosition() = coerceIn(POSITION_MIN, POSITION_MAX)
private fun Float.toUnit() = coerceIn(0f, 1f)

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

/** N Streifen, abwechselnd gespiegelt; offset wählt den Bildstreifen, der als Vorlage dient. */
data class StripesParams(
    val count: Int = 3,
    val offset: Float = 0.5f,
) {
    fun normalized() = copy(count = count.coerceIn(COUNTS), offset = offset.toUnit())

    fun with(param: Param, value: Float) = when (param) {
        Param.COUNT -> copy(count = value.roundToInt())
        Param.OFFSET -> copy(offset = value)
        else -> this
    }.normalized()

    companion object {
        val COUNTS = 2..6
    }
}

/** N × N Kacheln, abwechselnd horizontal und vertikal gespiegelt. */
data class GridParams(
    val count: Int = 2,
    val offsetX: Float = 0.5f,
    val offsetY: Float = 0.5f,
) {
    fun normalized() = copy(count = count.coerceIn(COUNTS), offsetX = offsetX.toUnit(), offsetY = offsetY.toUnit())

    fun with(param: Param, value: Float) = when (param) {
        Param.COUNT -> copy(count = value.roundToInt())
        Param.OFFSET_X -> copy(offsetX = value)
        Param.OFFSET_Y -> copy(offsetY = value)
        else -> this
    }.normalized()

    companion object {
        val COUNTS = 2..4
    }
}

/** Kaleidoskop und Rotation: Segmente um ein Zentrum der Ausgabe, gelesen um ein Quellzentrum. */
data class RadialParams(
    val segments: Int = 6,
    val rotation: Float = 0f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val sourceX: Float = 0.5f,
    val sourceY: Float = 0.5f,
    val zoom: Float = 1f,
) {
    fun normalized() = copy(
        segments = segments.coerceIn(SEGMENTS),
        rotation = rotation.coerceIn(0f, ROTATION_MAX),
        centerX = centerX.toUnit(),
        centerY = centerY.toUnit(),
        sourceX = sourceX.toUnit(),
        sourceY = sourceY.toUnit(),
        zoom = zoom.coerceIn(ZOOM_MIN, ZOOM_MAX),
    )

    fun withCenter(x: Float = centerX, y: Float = centerY) = copy(centerX = x, centerY = y).normalized()

    fun with(param: Param, value: Float) = when (param) {
        Param.COUNT -> copy(segments = value.roundToInt())
        Param.ROTATION -> copy(rotation = value)
        Param.ZOOM -> copy(zoom = value)
        Param.SOURCE_X -> copy(sourceX = value)
        Param.SOURCE_Y -> copy(sourceY = value)
        else -> this
    }.normalized()

    companion object {
        val SEGMENTS = 3..16
        const val ROTATION_MAX = 360f
        const val ZOOM_MIN = 0.5f
        const val ZOOM_MAX = 2f
    }
}

/** Gewähltes Muster und die Parameter aller Muster – sie bleiben beim Wechsel erhalten. */
data class EffectSettings(
    val type: EffectType = EffectType.MIRROR_H,
    val mirrorH: AxisParams = AxisParams(),
    val mirrorV: AxisParams = AxisParams(),
    val quad: QuadParams = QuadParams(),
    val stripesH: StripesParams = StripesParams(),
    val stripesV: StripesParams = StripesParams(),
    val grid: GridParams = GridParams(),
    val kaleidoscope: RadialParams = RadialParams(),
    val rotation: RadialParams = RadialParams(),
) {
    /** Ob das Muster eine Achse oder ein Zentrum hat, das auf der Vorschau gezogen werden kann. */
    val hasPosition: Boolean
        get() = type in setOf(
            EffectType.MIRROR_H, EffectType.MIRROR_V, EffectType.MIRROR_QUAD,
            EffectType.KALEIDOSCOPE, EffectType.ROTATION,
        )

    /** Setzt die Position (Achse bzw. Zentrum); jedes Muster nimmt die passende Koordinate, null = unverändert. */
    fun withPosition(x: Float?, y: Float?): EffectSettings = when (type) {
        EffectType.MIRROR_H -> if (x == null) this else copy(mirrorH = mirrorH.withPosition(x))
        EffectType.MIRROR_V -> if (y == null) this else copy(mirrorV = mirrorV.withPosition(y))
        EffectType.MIRROR_QUAD -> copy(quad = quad.withCenter(x ?: quad.centerX, y ?: quad.centerY))
        EffectType.KALEIDOSCOPE -> copy(kaleidoscope = kaleidoscope.withCenter(x ?: kaleidoscope.centerX, y ?: kaleidoscope.centerY))
        EffectType.ROTATION -> copy(rotation = rotation.withCenter(x ?: rotation.centerX, y ?: rotation.centerY))
        else -> this
    }

    /** Setzt die Vorlage-Seite je Achse, analog zu [withPosition]. */
    fun withTemplate(x: Side?, y: Side?): EffectSettings = when (type) {
        EffectType.MIRROR_H -> if (x == null) this else copy(mirrorH = mirrorH.copy(template = x))
        EffectType.MIRROR_V -> if (y == null) this else copy(mirrorV = mirrorV.copy(template = y))
        EffectType.MIRROR_QUAD -> copy(quad = quad.copy(templateX = x ?: quad.templateX, templateY = y ?: quad.templateY))
        else -> this
    }

    fun withParam(param: Param, value: Float): EffectSettings = when (type) {
        EffectType.STRIPES_H -> copy(stripesH = stripesH.with(param, value))
        EffectType.STRIPES_V -> copy(stripesV = stripesV.with(param, value))
        EffectType.GRID -> copy(grid = grid.with(param, value))
        EffectType.KALEIDOSCOPE -> copy(kaleidoscope = kaleidoscope.with(param, value))
        EffectType.ROTATION -> copy(rotation = rotation.with(param, value))
        else -> this
    }

    fun resetCurrent(): EffectSettings = when (type) {
        EffectType.ORIGINAL -> this
        EffectType.MIRROR_H -> copy(mirrorH = AxisParams())
        EffectType.MIRROR_V -> copy(mirrorV = AxisParams())
        EffectType.MIRROR_QUAD -> copy(quad = QuadParams())
        EffectType.STRIPES_H -> copy(stripesH = StripesParams())
        EffectType.STRIPES_V -> copy(stripesV = StripesParams())
        EffectType.GRID -> copy(grid = GridParams())
        EffectType.KALEIDOSCOPE -> copy(kaleidoscope = RadialParams())
        EffectType.ROTATION -> copy(rotation = RadialParams())
    }
}
