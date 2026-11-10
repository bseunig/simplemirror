package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.render.MirrorShader
import de.benjaminseunig.simplemirror.render.ShaderUniforms
import de.benjaminseunig.simplemirror.render.createMirrorShader
import de.benjaminseunig.simplemirror.render.mirrorTiledShader
import de.benjaminseunig.simplemirror.render.setUniforms
import de.benjaminseunig.simplemirror.render.toShaderUniforms
import kotlin.math.roundToInt

/**
 * Ergebnisbild, vollständig sichtbar. Ziehen verschiebt Achse bzw. Zentrum,
 * Gedrückthalten ohne Bewegung zeigt das Original.
 */
@Composable
fun MirrorPreview(
    bitmap: Bitmap,
    settings: EffectSettings,
    contentDescription: String,
    onPositionChange: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shader = remember(bitmap) { createMirrorShader(mirrorTiledShader(bitmap)) }
    val original = remember(bitmap) { bitmap.asImageBitmap() }
    val uniforms by rememberUpdatedState(settings.toShaderUniforms())
    val currentSettings by rememberUpdatedState(settings)
    val currentOnPositionChange by rememberUpdatedState(onPositionChange)

    var showOriginal by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val originalAlpha by animateFloatAsState(
        targetValue = if (showOriginal) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "original",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                .semantics { this.contentDescription = contentDescription }
                .pointerInput(Unit) {
                    fun report(change: PointerInputChange) {
                        currentOnPositionChange(
                            (change.position.x / size.width).coerceIn(0f, 1f),
                            (change.position.y / size.height).coerceIn(0f, 1f),
                        )
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var slopChange: PointerInputChange? = null
                        val decided = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            slopChange = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        } != null
                        val dragStart = slopChange
                        when {
                            !decided -> try {
                                // Long-Press ohne Bewegung: Original zeigen, bis losgelassen wird.
                                showOriginal = true
                                do {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                } while (event.changes.any { it.pressed })
                            } finally {
                                showOriginal = false
                            }
                            dragStart != null && currentSettings.hasPosition -> try {
                                dragging = true
                                report(dragStart)
                                drag(dragStart.id) { change ->
                                    report(change)
                                    change.consume()
                                }
                            } finally {
                                dragging = false
                            }
                        }
                    }
                }
                .drawWithCache {
                    val brush = ShaderBrush(shader)
                    val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    onDrawBehind {
                        shader.setUniforms(
                            uniforms,
                            bitmap.width.toFloat(), bitmap.height.toFloat(),
                            size.width, size.height,
                        )
                        drawRect(brush)
                        if (originalAlpha > 0f) drawImage(original, dstSize = dstSize, alpha = originalAlpha)
                        if (dragging) drawGuides(uniforms)
                    }
                },
        )
    }
}

private fun DrawScope.drawGuides(uniforms: ShaderUniforms) {
    val x = uniforms.axisX * size.width
    val y = uniforms.axisY * size.height
    val vertical = uniforms.mode == MirrorShader.MODE_MIRROR_H || uniforms.mode == MirrorShader.MODE_MIRROR_QUAD
    val horizontal = uniforms.mode == MirrorShader.MODE_MIRROR_V || uniforms.mode == MirrorShader.MODE_MIRROR_QUAD

    // Dunkler Rand unter heller Linie, damit sie auf hellen und dunklen Bildern sichtbar ist.
    for ((color, width) in listOf(Color.Black.copy(alpha = 0.4f) to 3.dp.toPx(), Color.White to 1.5.dp.toPx())) {
        if (vertical) drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
        if (horizontal) drawLine(color, Offset(0f, y), Offset(size.width, y), width)
    }
}
