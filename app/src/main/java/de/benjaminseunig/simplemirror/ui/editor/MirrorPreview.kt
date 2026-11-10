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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.render.MirrorShader
import de.benjaminseunig.simplemirror.render.ShaderUniforms
import de.benjaminseunig.simplemirror.render.createMirrorShader
import de.benjaminseunig.simplemirror.render.mirrorTiledShader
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

    val originalShown = stringResource(R.string.editor_original_shown)
    val showOriginalLabel = stringResource(R.string.action_show_original)
    val showResultLabel = stringResource(R.string.action_show_result)

    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                .semantics {
                    this.contentDescription = contentDescription
                    // Gedrückthalten ist mit TalkBack kaum möglich: Vergleich zusätzlich als Aktion zum Umschalten.
                    if (showOriginal) stateDescription = originalShown
                    customActions = listOf(
                        CustomAccessibilityAction(if (showOriginal) showResultLabel else showOriginalLabel) {
                            showOriginal = !showOriginal
                            true
                        },
                    )
                }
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
                            dragStart != null && currentSettings.isDraggable -> try {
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
                .drawMirror(shader, bitmap, uniforms = { uniforms }) {
                    if (originalAlpha > 0f) {
                        val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                        drawImage(original, dstSize = dstSize, alpha = originalAlpha)
                    }
                    if (dragging) drawGuides(uniforms)
                },
        )
    }
}

private fun DrawScope.drawGuides(uniforms: ShaderUniforms) {
    val x = uniforms.axisX * size.width
    val y = uniforms.axisY * size.height
    val mode = uniforms.mode
    val vertical = mode == MirrorShader.MODE_MIRROR_H || mode == MirrorShader.MODE_MIRROR_QUAD
    val horizontal = mode == MirrorShader.MODE_MIRROR_V || mode == MirrorShader.MODE_MIRROR_QUAD
    val center = mode == MirrorShader.MODE_KALEIDOSCOPE || mode == MirrorShader.MODE_ROTATION
    // Muster ohne eigene Position: Ziehen verschiebt das Tunnelzentrum.
    val tunnel = !vertical && !horizontal && !center && uniforms.tunnelLevels > 0

    // Dunkler Rand unter heller Linie, damit sie auf hellen und dunklen Bildern sichtbar ist.
    for ((color, width) in listOf(Color.Black.copy(alpha = 0.4f) to 3.dp.toPx(), Color.White to 1.5.dp.toPx())) {
        if (vertical) drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
        if (horizontal) drawLine(color, Offset(0f, y), Offset(size.width, y), width)
        if (center) drawCircle(color, radius = 12.dp.toPx(), center = Offset(x, y), style = Stroke(width))
        if (tunnel) {
            val half = 10.dp.toPx()
            val c = Offset(uniforms.tunnelX * size.width, uniforms.tunnelY * size.height)
            drawRect(color, topLeft = c - Offset(half, half), size = Size(2 * half, 2 * half), style = Stroke(width))
        }
    }
}
