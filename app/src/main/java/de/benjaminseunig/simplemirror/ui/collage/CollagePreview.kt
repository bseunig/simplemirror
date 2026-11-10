package de.benjaminseunig.simplemirror.ui.collage

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.collage.CellCrop
import de.benjaminseunig.simplemirror.collage.CollageDesign
import de.benjaminseunig.simplemirror.collage.CollageLayout
import de.benjaminseunig.simplemirror.collage.cellRects
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Collage im gewählten Seitenverhältnis, vollständig sichtbar. Jede Zelle ist direkt bedienbar:
 * antippen wählt sie aus, Ziehen verschiebt und Pinch zoomt den Ausschnitt.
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
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Layout(
            modifier = Modifier
                .aspectRatio(design.aspect.value)
                .background(Color(design.backgroundColor)),
            content = {
                photos.forEachIndexed { index, photo ->
                    CollageCell(
                        photo = photo,
                        crop = crops[index],
                        selected = index == selectedCell,
                        cornerRadiusFraction = design.cornerRadius,
                        description = cellDescriptions[index],
                        onTap = { onSelectCell(if (index == selectedCell) null else index) },
                        onCropChange = { onCropChange(index, it) },
                    )
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val rects = layout.cellRects(width.toFloat(), height.toFloat(), design)
            // Kanten einzeln runden, damit zwischen Nachbarn keine 1-px-Lücken oder -Überlappungen entstehen.
            val bounds = rects.map {
                val left = it.left.roundToInt()
                val top = it.top.roundToInt()
                IntOffset(left, top) to IntSize(it.right.roundToInt() - left, it.bottom.roundToInt() - top)
            }
            val placeables = measurables.mapIndexed { i, measurable ->
                measurable.measure(Constraints.fixed(bounds[i].second.width, bounds[i].second.height))
            }
            layout(width, height) {
                placeables.forEachIndexed { i, placeable -> placeable.place(bounds[i].first) }
            }
        }
    }
}

@Composable
private fun CollageCell(
    photo: Bitmap,
    crop: CellCrop,
    selected: Boolean,
    cornerRadiusFraction: Float,
    description: String,
    onTap: () -> Unit,
    onCropChange: (CellCrop) -> Unit,
) {
    val image = remember(photo) { photo.asImageBitmap() }
    val photoAspect = photo.width.toFloat() / photo.height
    val currentCrop by rememberUpdatedState(crop)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnCropChange by rememberUpdatedState(onCropChange)
    val selectionColor = MaterialTheme.colorScheme.primary

    Box(
        Modifier
            .fillMaxSize()
            .semantics {
                contentDescription = description
                role = Role.Button
                this.selected = selected
                onClick { currentOnTap(); true }
            }
            .pointerInput(photo) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    // Während einer Geste lokal weiterrechnen; der Zustand im ViewModel kommt erst einen Frame später an.
                    var working = currentCrop
                    var travelled = Offset.Zero
                    var zoomed = 1f
                    var transforming = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (!transforming) {
                            travelled += pan
                            zoomed *= zoom
                            transforming = travelled.getDistance() > viewConfiguration.touchSlop ||
                                abs(1f - zoomed) > 0.02f || event.changes.size > 1
                        }
                        if (transforming) {
                            val cellAspect = size.width.toFloat() / size.height
                            if (zoom != 1f) {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                working = working.zoomed(
                                    zoom, centroid.x / size.width, centroid.y / size.height, cellAspect, photoAspect,
                                )
                            }
                            if (pan != Offset.Zero) {
                                working = working.panned(pan.x / size.width, pan.y / size.height, cellAspect, photoAspect)
                            }
                            currentOnCropChange(working)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (!transforming) currentOnTap()
                }
            }
            .drawWithContent {
                val cellAspect = size.width / size.height
                val visible = crop.visibleRect(cellAspect, photoAspect)
                val radius = cornerRadiusFraction * min(size.width, size.height)
                val srcOffset = IntOffset((visible.left * photo.width).roundToInt(), (visible.top * photo.height).roundToInt())
                val srcSize = IntSize(
                    (visible.width * photo.width).roundToInt().coerceIn(1, photo.width - srcOffset.x),
                    (visible.height * photo.height).roundToInt().coerceIn(1, photo.height - srcOffset.y),
                )
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                if (radius > 0f) {
                    val path = Path().apply {
                        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
                    }
                    clipPath(path) {
                        drawImage(image, srcOffset, srcSize, dstSize = dstSize)
                    }
                } else {
                    drawImage(image, srcOffset, srcSize, dstSize = dstSize)
                }
                if (selected) {
                    val stroke = 3.dp.toPx()
                    drawRoundRect(
                        color = selectionColor,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(radius),
                        style = Stroke(stroke),
                    )
                }
            },
    )
}
