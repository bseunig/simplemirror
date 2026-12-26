package de.benjaminseunig.simplemirror.ui.collage

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.collage.CellCrop
import de.benjaminseunig.simplemirror.collage.CollageDesign
import de.benjaminseunig.simplemirror.collage.CollageLayout
import de.benjaminseunig.simplemirror.collage.cellRects
import kotlin.math.abs
import kotlin.math.roundToInt

/** Laufendes Tauschen: Zelle [from] wird gezogen, [position] in Pixeln relativ zur Collage. */
private data class SwapDrag(val from: Int, val position: Offset)

private enum class Gesture { TAP, TRANSFORM, CANCEL }

/**
 * Collage im gewählten Seitenverhältnis, vollständig sichtbar. Jede Zelle ist direkt bedienbar:
 * Antippen wählt sie aus, Ziehen verschiebt und Pinch zoomt den Ausschnitt, langes Drücken und
 * Ziehen auf eine andere Zelle tauscht die Fotos.
 */
@Composable
fun CollagePreview(
    layout: CollageLayout,
    design: CollageDesign,
    photos: List<Bitmap>,
    crops: List<CellCrop>,
    selectedCell: Int?,
    cellDescriptions: List<String>,
    onSelectCell: (Int?) -> Unit,
    onCropChange: (Int, CellCrop) -> Unit,
    onSwap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val images = remember(photos) { photos.map { it.asImageBitmap() } }
    // Tauschen per langem Drücken und Ziehen ist mit TalkBack nicht möglich, daher zusätzlich als Aktionen.
    val swapPrevious = stringResource(R.string.collage_swap_previous)
    val swapNext = stringResource(R.string.collage_swap_next)
    Box(modifier, contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .aspectRatio(design.aspect.value)
                .background(Color(design.backgroundColor)),
        ) {
            val width = constraints.maxWidth.toFloat()
            val height = constraints.maxHeight.toFloat()
            // Dieselbe Geometrie wie der Export; Kanten einzeln runden, damit keine 1-px-Lücken entstehen.
            val bounds = layout.cellRects(width, height, design).map {
                IntRect(it.left.roundToInt(), it.top.roundToInt(), it.right.roundToInt(), it.bottom.roundToInt())
            }
            val radius = design.cornerRadiusPx(width, height)
            var swap by remember { mutableStateOf<SwapDrag?>(null) }
            fun targetOf(drag: SwapDrag?): Int? = drag?.let { d ->
                bounds.indexOfFirst { it.contains(d.position.round()) }.takeIf { it >= 0 && it != d.from }
            }
            val target = targetOf(swap)

            bounds.forEachIndexed { index, rect ->
                CollageCell(
                    image = images[index],
                    crop = crops[index],
                    cornerRadius = radius,
                    selected = index == selectedCell,
                    lifted = swap?.from == index,
                    swapTarget = target == index,
                    description = cellDescriptions[index],
                    swapActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction(swapPrevious) { onSwap(index, index - 1); true })
                        if (index < bounds.lastIndex) add(CustomAccessibilityAction(swapNext) { onSwap(index, index + 1); true })
                    },
                    onTap = { onSelectCell(if (index == selectedCell) null else index) },
                    onCropChange = { onCropChange(index, it) },
                    onSwapMove = { local -> swap = SwapDrag(index, Offset(rect.left + local.x, rect.top + local.y)) },
                    onSwapEnd = {
                        val to = targetOf(swap)
                        swap = null
                        if (to != null) onSwap(index, to)
                    },
                    onSwapCancel = { swap = null },
                    modifier = Modifier.exactBounds(rect),
                )
            }

            swap?.let { drag ->
                val size = 88.dp
                Image(
                    bitmap = images[drag.from],
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .offset { (drag.position - Offset(size.toPx() / 2, size.toPx() / 2)).round() }
                        .size(size)
                        .graphicsLayer {
                            alpha = 0.9f
                            shadowElevation = 8.dp.toPx()
                        }
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        }
    }
}

/** Platziert ein Kind pixelgenau auf [rect] innerhalb des übergeordneten Containers. */
private fun Modifier.exactBounds(rect: IntRect): Modifier = offset { IntOffset(rect.left, rect.top) }
    .layout { measurable, _ ->
        val placeable = measurable.measure(Constraints.fixed(rect.width, rect.height))
        layout(rect.width, rect.height) { placeable.place(0, 0) }
    }

@Composable
private fun CollageCell(
    image: ImageBitmap,
    crop: CellCrop,
    cornerRadius: Float,
    selected: Boolean,
    lifted: Boolean,
    swapTarget: Boolean,
    description: String,
    swapActions: List<CustomAccessibilityAction>,
    onTap: () -> Unit,
    onCropChange: (CellCrop) -> Unit,
    onSwapMove: (Offset) -> Unit,
    onSwapEnd: () -> Unit,
    onSwapCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val photoAspect = image.width.toFloat() / image.height
    val currentCrop by rememberUpdatedState(crop)
    val onTapState by rememberUpdatedState(onTap)
    val onCropChangeState by rememberUpdatedState(onCropChange)
    val onSwapMoveState by rememberUpdatedState(onSwapMove)
    val onSwapEndState by rememberUpdatedState(onSwapEnd)
    val onSwapCancelState by rememberUpdatedState(onSwapCancel)
    val haptics = LocalHapticFeedback.current
    val selectionColor = MaterialTheme.colorScheme.primary
    val targetColor = MaterialTheme.colorScheme.tertiary

    Box(
        modifier
            .semantics {
                contentDescription = description
                role = Role.Button
                this.selected = selected
                customActions = swapActions
                onClick {
                    onTapState()
                    true
                }
            }
            .pointerInput(image) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var working = currentCrop
                    var travelled = Offset.Zero
                    var zoomed = 1f

                    // Phase 1: Innerhalb der Long-Press-Zeit entscheiden, ob getippt oder transformiert wird.
                    val decision: Gesture? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var result: Gesture? = null
                        while (result == null) {
                            val event = awaitPointerEvent()
                            travelled += event.calculatePan()
                            zoomed *= event.calculateZoom()
                            result = when {
                                event.changes.any { it.isConsumed } -> Gesture.CANCEL
                                event.changes.none { it.pressed } -> Gesture.TAP
                                travelled.getDistance() > viewConfiguration.touchSlop ||
                                    abs(1f - zoomed) > 0.02f || event.changes.size > 1 -> Gesture.TRANSFORM
                                else -> null
                            }
                        }
                        result
                    }

                    when (decision) {
                        Gesture.TAP -> onTapState()
                        Gesture.CANCEL -> Unit
                        // Phase 2a: langes Drücken ohne Bewegung → Foto anheben und auf eine andere Zelle ziehen.
                        null -> {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            var released = false
                            // finally: Auch wenn die Geste abbricht, weil sich das Foto ändert, verschwindet das angehobene Bild.
                            try {
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.first()
                                    if (change.isConsumed) break
                                    onSwapMoveState(change.position)
                                    change.consume()
                                    if (!change.pressed) released = true
                                } while (event.changes.any { it.pressed })
                            } finally {
                                if (released) onSwapEndState() else onSwapCancelState()
                            }
                        }
                        // Phase 2b: verschieben und zoomen; lokal weiterrechnen, das ViewModel hinkt einen Frame hinterher.
                        Gesture.TRANSFORM -> do {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.isConsumed }) break
                            val cellAspect = size.width.toFloat() / size.height
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f) {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                working = working.zoomed(zoom, centroid.x / size.width, centroid.y / size.height, cellAspect, photoAspect)
                            }
                            if (pan != Offset.Zero) {
                                working = working.panned(pan.x / size.width, pan.y / size.height, cellAspect, photoAspect)
                            }
                            onCropChangeState(working)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
            }
            .graphicsLayer { alpha = if (lifted) 0.4f else 1f }
            .drawWithContent {
                val visible = crop.visibleRect(size.width / size.height, photoAspect)
                val srcOffset = IntOffset((visible.left * image.width).roundToInt(), (visible.top * image.height).roundToInt())
                val srcSize = IntSize(
                    (visible.width * image.width).roundToInt().coerceIn(1, image.width - srcOffset.x),
                    (visible.height * image.height).roundToInt().coerceIn(1, image.height - srcOffset.y),
                )
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                if (cornerRadius > 0f) {
                    val path = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(cornerRadius))) }
                    clipPath(path) { drawImage(image, srcOffset, srcSize, dstSize = dstSize) }
                } else {
                    drawImage(image, srcOffset, srcSize, dstSize = dstSize)
                }
                val outline = when {
                    swapTarget -> targetColor
                    selected -> selectionColor
                    else -> null
                }
                if (outline != null) {
                    val stroke = 3.dp.toPx()
                    drawRoundRect(
                        color = outline,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius((cornerRadius - stroke / 2).coerceAtLeast(0f)),
                        style = Stroke(stroke),
                    )
                }
            },
    )
}
