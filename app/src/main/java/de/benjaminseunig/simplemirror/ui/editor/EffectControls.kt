package de.benjaminseunig.simplemirror.ui.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.POSITION_MAX
import de.benjaminseunig.simplemirror.effect.POSITION_MIN
import de.benjaminseunig.simplemirror.effect.Side
import de.benjaminseunig.simplemirror.ui.components.ConnectedChoice
import kotlin.math.roundToInt

@StringRes
fun EffectType.labelRes(): Int = when (this) {
    EffectType.ORIGINAL -> R.string.effect_original
    EffectType.MIRROR_H -> R.string.effect_mirror_h
    EffectType.MIRROR_V -> R.string.effect_mirror_v
    EffectType.MIRROR_QUAD -> R.string.effect_mirror_quad
}

/** Musterleiste; Live-Thumbnails folgen in M3. */
@Composable
fun EffectBar(
    selected: EffectType,
    onSelect: (EffectType) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(EffectType.entries) { type ->
            FilterChip(
                selected = type == selected,
                onClick = { onSelect(type) },
                label = { Text(stringResource(type.labelRes())) },
            )
        }
    }
}

/** Zeigt nur die Parameter des aktuellen Musters. */
@Composable
fun EffectParameters(
    settings: EffectSettings,
    onEvent: (EditorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (settings.type) {
            EffectType.ORIGINAL -> Text(
                text = stringResource(R.string.param_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EffectType.MIRROR_H -> {
                PositionSlider(R.string.param_axis, settings.mirrorH.position) {
                    onEvent(EditorEvent.UpdatePosition(x = it))
                }
                SideChoice(
                    selected = settings.mirrorH.template,
                    startLabel = R.string.side_left,
                    endLabel = R.string.side_right,
                ) { onEvent(EditorEvent.UpdateTemplate(x = it)) }
            }
            EffectType.MIRROR_V -> {
                PositionSlider(R.string.param_axis, settings.mirrorV.position) {
                    onEvent(EditorEvent.UpdatePosition(y = it))
                }
                SideChoice(
                    selected = settings.mirrorV.template,
                    startLabel = R.string.side_top,
                    endLabel = R.string.side_bottom,
                ) { onEvent(EditorEvent.UpdateTemplate(y = it)) }
            }
            EffectType.MIRROR_QUAD -> {
                PositionSlider(R.string.param_center_x, settings.quad.centerX) {
                    onEvent(EditorEvent.UpdatePosition(x = it))
                }
                PositionSlider(R.string.param_center_y, settings.quad.centerY) {
                    onEvent(EditorEvent.UpdatePosition(y = it))
                }
                QuadrantChoice(settings) { x, y -> onEvent(EditorEvent.UpdateTemplate(x, y)) }
            }
        }
    }
}

@Composable
private fun PositionSlider(@StringRes label: Int, value: Float, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.value_percent, (value * 100).roundToInt()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val state = remember { SliderState(value, trackRange = POSITION_MIN..POSITION_MAX) }
        state.value = value
        Slider(state = state, onValueChange = onChange)
    }
}

@Composable
private fun SideChoice(
    selected: Side,
    @StringRes startLabel: Int,
    @StringRes endLabel: Int,
    onSelect: (Side) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.param_template), style = MaterialTheme.typography.labelLarge)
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.param_template), style = MaterialTheme.typography.labelLarge)
        ConnectedChoice(
            options = Quadrant.entries,
            selected = selected,
            onSelect = { onSelect(it.x, it.y) },
        ) { quadrant ->
            Icon(painterResource(quadrant.icon), contentDescription = stringResource(quadrant.label))
        }
    }
}
