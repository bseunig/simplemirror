package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.GridParams
import de.benjaminseunig.simplemirror.effect.POSITION_MAX
import de.benjaminseunig.simplemirror.effect.POSITION_MIN
import de.benjaminseunig.simplemirror.effect.Param
import de.benjaminseunig.simplemirror.effect.RadialParams
import de.benjaminseunig.simplemirror.effect.Side
import de.benjaminseunig.simplemirror.effect.StripesParams
import de.benjaminseunig.simplemirror.effect.TunnelParam
import de.benjaminseunig.simplemirror.effect.TunnelParams
import de.benjaminseunig.simplemirror.render.createMirrorShader
import de.benjaminseunig.simplemirror.render.mirrorTiledShader
import de.benjaminseunig.simplemirror.render.toShaderUniforms
import de.benjaminseunig.simplemirror.ui.components.ConnectedChoice
import de.benjaminseunig.simplemirror.ui.components.LabeledSlider
import kotlin.math.roundToInt

@StringRes
fun EffectType.labelRes(): Int = when (this) {
    EffectType.ORIGINAL -> R.string.effect_original
    EffectType.MIRROR_H -> R.string.effect_mirror_h
    EffectType.MIRROR_V -> R.string.effect_mirror_v
    EffectType.MIRROR_QUAD -> R.string.effect_mirror_quad
    EffectType.STRIPES_H -> R.string.effect_stripes_h
    EffectType.STRIPES_V -> R.string.effect_stripes_v
    EffectType.GRID -> R.string.effect_grid
    EffectType.KALEIDOSCOPE -> R.string.effect_kaleidoscope
    EffectType.ROTATION -> R.string.effect_rotation
}

/** Musterleiste mit Live-Thumbnails: das aktuelle Foto in klein mit dem jeweiligen Muster. */
@Composable
fun EffectBar(
    thumbnail: Bitmap?,
    settings: EffectSettings,
    onSelect: (EffectType) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(EffectType.entries) { type ->
            EffectThumbnail(
                type = type,
                thumbnail = thumbnail,
                settings = settings,
                selected = type == settings.type,
                onClick = { onSelect(type) },
            )
        }
    }
}

@Composable
private fun EffectThumbnail(
    type: EffectType,
    thumbnail: Bitmap?,
    settings: EffectSettings,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 3.dp else 1.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "borderWidth",
    )
    Column(
        modifier = Modifier
            .width(88.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var box = Modifier
            .size(72.dp)
            .clip(shape)
            .border(borderWidth, borderColor, shape)
        if (thumbnail != null) {
            val shader = remember(thumbnail) { createMirrorShader(mirrorTiledShader(thumbnail)) }
            // Nur bei Muster- oder Bildwechsel aktualisieren, nicht bei jeder Slider-Bewegung; ohne Tunnel.
            val uniforms = remember(thumbnail, settings.type) {
                settings.copy(type = type, tunnel = TunnelParams()).toShaderUniforms()
            }
            box = box.drawMirror(shader, thumbnail, uniforms = { uniforms }, cover = true)
        }
        Box(box)
        Text(
            text = stringResource(type.labelRes()),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/** Zeigt nur die Parameter des aktuellen Musters. */
@Composable
fun EffectParameters(
    settings: EffectSettings,
    onEvent: (EditorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position = { x: Float?, y: Float? -> onEvent(EditorEvent.UpdatePosition(x, y)) }
    val param = { p: Param, value: Float -> onEvent(EditorEvent.UpdateParam(p, value)) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (settings.type) {
            EffectType.ORIGINAL -> Text(
                text = stringResource(R.string.param_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EffectType.MIRROR_H -> {
                PercentSlider(R.string.param_axis, settings.mirrorH.position, POSITION_MIN..POSITION_MAX) { position(it, null) }
                SideChoice(settings.mirrorH.template, R.string.side_left, R.string.side_right) {
                    onEvent(EditorEvent.UpdateTemplate(x = it))
                }
            }
            EffectType.MIRROR_V -> {
                PercentSlider(R.string.param_axis, settings.mirrorV.position, POSITION_MIN..POSITION_MAX) { position(null, it) }
                SideChoice(settings.mirrorV.template, R.string.side_top, R.string.side_bottom) {
                    onEvent(EditorEvent.UpdateTemplate(y = it))
                }
            }
            EffectType.MIRROR_QUAD -> {
                PercentSlider(R.string.param_center_x, settings.quad.centerX, POSITION_MIN..POSITION_MAX) { position(it, null) }
                PercentSlider(R.string.param_center_y, settings.quad.centerY, POSITION_MIN..POSITION_MAX) { position(null, it) }
                QuadrantChoice(settings) { x, y -> onEvent(EditorEvent.UpdateTemplate(x, y)) }
            }
            EffectType.STRIPES_H -> StripesControls(settings.stripesH, param)
            EffectType.STRIPES_V -> StripesControls(settings.stripesV, param)
            EffectType.GRID -> {
                LabeledChoice(R.string.param_tiles) {
                    ConnectedChoice(GridParams.COUNTS.toList(), settings.grid.count, { param(Param.COUNT, it.toFloat()) }) {
                        Text(stringResource(R.string.value_grid, it))
                    }
                }
                PercentSlider(R.string.param_offset_x, settings.grid.offsetX, 0f..1f) { param(Param.OFFSET_X, it) }
                PercentSlider(R.string.param_offset_y, settings.grid.offsetY, 0f..1f) { param(Param.OFFSET_Y, it) }
            }
            EffectType.KALEIDOSCOPE -> RadialControls(settings.kaleidoscope, position, param)
            EffectType.ROTATION -> RadialControls(settings.rotation, position, param)
        }
        HorizontalDivider()
        TunnelControls(settings.tunnel, onEvent)
    }
}

@Composable
private fun TunnelControls(tunnel: TunnelParams, onEvent: (EditorEvent) -> Unit) {
    val update = { p: TunnelParam, value: Float -> onEvent(EditorEvent.UpdateTunnel(p, value)) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = tunnel.enabled,
                role = Role.Switch,
                onValueChange = { onEvent(EditorEvent.ToggleTunnel(it)) },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.tunnel),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = tunnel.enabled, onCheckedChange = null)
    }
    AnimatedVisibility(
        visible = tunnel.enabled,
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LabeledSlider(
                label = R.string.tunnel_levels,
                valueText = tunnel.levels.toString(),
                value = tunnel.levels.toFloat(),
                range = TunnelParams.LEVELS.first.toFloat()..TunnelParams.LEVELS.last.toFloat(),
                steps = TunnelParams.LEVELS.last - TunnelParams.LEVELS.first - 1,
            ) { update(TunnelParam.LEVELS, it) }
            PercentSlider(R.string.tunnel_scale, tunnel.scale, TunnelParams.SCALE_MIN..TunnelParams.SCALE_MAX) {
                update(TunnelParam.SCALE, it)
            }
            LabeledSlider(
                label = R.string.tunnel_rotation,
                valueText = stringResource(R.string.value_degrees, tunnel.rotation.roundToInt()),
                value = tunnel.rotation,
                range = -TunnelParams.ROTATION_MAX..TunnelParams.ROTATION_MAX,
            ) { update(TunnelParam.ROTATION, it) }
            PercentSlider(R.string.param_center_x, tunnel.centerX, 0f..1f) { update(TunnelParam.CENTER_X, it) }
            PercentSlider(R.string.param_center_y, tunnel.centerY, 0f..1f) { update(TunnelParam.CENTER_Y, it) }
        }
    }
}

@Composable
private fun StripesControls(params: StripesParams, param: (Param, Float) -> Unit) {
    LabeledChoice(R.string.param_count) {
        ConnectedChoice(StripesParams.COUNTS.toList(), params.count, { param(Param.COUNT, it.toFloat()) }) {
            Text(it.toString())
        }
    }
    PercentSlider(R.string.param_offset, params.offset, 0f..1f) { param(Param.OFFSET, it) }
}

@Composable
private fun RadialControls(
    params: RadialParams,
    position: (Float?, Float?) -> Unit,
    param: (Param, Float) -> Unit,
) {
    // 14 mögliche Werte passen nicht in eine Button-Gruppe, daher ein Slider mit Rasterung.
    LabeledSlider(
        label = R.string.param_segments,
        valueText = params.segments.toString(),
        value = params.segments.toFloat(),
        range = RadialParams.SEGMENTS.first.toFloat()..RadialParams.SEGMENTS.last.toFloat(),
        steps = RadialParams.SEGMENTS.last - RadialParams.SEGMENTS.first - 1,
    ) { param(Param.COUNT, it) }
    LabeledSlider(
        label = R.string.param_rotation,
        valueText = stringResource(R.string.value_degrees, params.rotation.roundToInt()),
        value = params.rotation,
        range = 0f..RadialParams.ROTATION_MAX,
    ) { param(Param.ROTATION, it) }
    LabeledSlider(
        label = R.string.param_zoom,
        valueText = stringResource(R.string.value_zoom, params.zoom),
        value = params.zoom,
        range = RadialParams.ZOOM_MIN..RadialParams.ZOOM_MAX,
    ) { param(Param.ZOOM, it) }
    PercentSlider(R.string.param_center_x, params.centerX, 0f..1f) { position(it, null) }
    PercentSlider(R.string.param_center_y, params.centerY, 0f..1f) { position(null, it) }
    PercentSlider(R.string.param_source_x, params.sourceX, 0f..1f) { param(Param.SOURCE_X, it) }
    PercentSlider(R.string.param_source_y, params.sourceY, 0f..1f) { param(Param.SOURCE_Y, it) }
}

@Composable
private fun PercentSlider(
    @StringRes label: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    LabeledSlider(
        label = label,
        valueText = stringResource(R.string.value_percent, (value * 100).roundToInt()),
        value = value,
        range = range,
        onChange = onChange,
    )
}

@Composable
private fun LabeledChoice(@StringRes label: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        content()
    }
}

@Composable
private fun SideChoice(
    selected: Side,
    @StringRes startLabel: Int,
    @StringRes endLabel: Int,
    onSelect: (Side) -> Unit,
) {
    LabeledChoice(R.string.param_template) {
        ConnectedChoice(options = Side.entries, selected = selected, onSelect = onSelect) { side ->
            Text(stringResource(if (side == Side.START) startLabel else endLabel))
        }
    }
}

private enum class Quadrant(val x: Side, val y: Side, val icon: Int, val label: Int) {
    TOP_LEFT(Side.START, Side.START, R.drawable.ic_north_west, R.string.quadrant_top_left),
    TOP_RIGHT(Side.END, Side.START, R.drawable.ic_north_east, R.string.quadrant_top_right),
    BOTTOM_LEFT(Side.START, Side.END, R.drawable.ic_south_west, R.string.quadrant_bottom_left),
    BOTTOM_RIGHT(Side.END, Side.END, R.drawable.ic_south_east, R.string.quadrant_bottom_right),
}

@Composable
private fun QuadrantChoice(settings: EffectSettings, onSelect: (Side, Side) -> Unit) {
    val selected = Quadrant.entries.first { it.x == settings.quad.templateX && it.y == settings.quad.templateY }
    LabeledChoice(R.string.param_template) {
        ConnectedChoice(
            options = Quadrant.entries,
            selected = selected,
            onSelect = { onSelect(it.x, it.y) },
        ) { quadrant ->
            Icon(painterResource(quadrant.icon), contentDescription = stringResource(quadrant.label))
        }
    }
}
