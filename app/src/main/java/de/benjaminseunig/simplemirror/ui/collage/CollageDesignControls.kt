package de.benjaminseunig.simplemirror.ui.collage

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.collage.AspectRatio
import de.benjaminseunig.simplemirror.collage.CollageDesign
import de.benjaminseunig.simplemirror.ui.components.ConnectedChoice
import de.benjaminseunig.simplemirror.ui.components.HsvColorDialog

private data class ColorPreset(@param:StringRes val label: Int, val color: Color)

/** Seitenverhältnis, Abstände, Eckenradius und Hintergrundfarbe (SPEC 4.7 „Gestaltung“). */
@Composable
fun CollageDesignControls(
    design: CollageDesign,
    onChange: (CollageDesign) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.design_aspect), style = MaterialTheme.typography.labelLarge)
            // Sieben Optionen in einer Reihe: wenig Innenabstand, damit auch „16:9“ auf schmale Geräte passt.
            ConnectedChoice(
                options = AspectRatio.entries,
                selected = design.aspect,
                onSelect = { onChange(design.copy(aspect = it)) },
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                Text(stringResource(R.string.value_aspect, it.width, it.height), maxLines = 1, softWrap = false)
            }
        }
        PercentSlider(R.string.design_inner_spacing, design.innerSpacing, CollageDesign.MAX_SPACING) {
            onChange(design.copy(innerSpacing = it))
        }
        PercentSlider(R.string.design_outer_margin, design.outerMargin, CollageDesign.MAX_SPACING) {
            onChange(design.copy(outerMargin = it))
        }
        PercentSlider(R.string.design_corner_radius, design.cornerRadius, CollageDesign.MAX_CORNER_RADIUS) {
            onChange(design.copy(cornerRadius = it))
        }
        BackgroundColorChoice(design.backgroundColor) { onChange(design.copy(backgroundColor = it)) }
    }
}

@Composable
private fun PercentSlider(@StringRes label: Int, value: Float, max: Float, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.value_percent_decimal, value * 100),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val state = remember(max) { SliderState(value, trackRange = 0f..max) }
        state.value = value
        Slider(state = state, onValueChange = onChange)
    }
}

@Composable
private fun BackgroundColorChoice(selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val presets = listOf(
        ColorPreset(R.string.color_white, Color.White),
        ColorPreset(R.string.color_light_gray, Color(0xFFE0E0E0)),
        ColorPreset(R.string.color_gray, Color(0xFF9E9E9E)),
        ColorPreset(R.string.color_dark_gray, Color(0xFF424242)),
        ColorPreset(R.string.color_black, Color.Black),
        ColorPreset(R.string.color_primary, scheme.primary),
        ColorPreset(R.string.color_secondary, scheme.secondary),
        ColorPreset(R.string.color_tertiary, scheme.tertiary),
        ColorPreset(R.string.color_primary_container, scheme.primaryContainer),
        ColorPreset(R.string.color_secondary_container, scheme.secondaryContainer),
        ColorPreset(R.string.color_tertiary_container, scheme.tertiaryContainer),
    )
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val isCustom = presets.none { it.color.toArgb() == selected }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.design_background), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { preset ->
                Swatch(
                    color = preset.color,
                    label = stringResource(preset.label),
                    selected = preset.color.toArgb() == selected,
                    onClick = { onSelect(preset.color.toArgb()) },
                )
            }
            Swatch(
                color = if (isCustom) Color(selected) else scheme.surfaceContainerHighest,
                label = stringResource(R.string.color_custom),
                selected = isCustom,
                onClick = { showPicker = true },
                icon = R.drawable.ic_palette,
            )
        }
    }
    if (showPicker) {
        HsvColorDialog(
            initialColor = selected,
            onDismiss = { showPicker = false },
            onConfirm = {
                showPicker = false
                onSelect(it)
            },
        )
    }
}

@Composable
private fun Swatch(color: Color, label: String, selected: Boolean, onClick: () -> Unit, icon: Int? = null) {
    val contentColor = if (color.luminance() > 0.5f) Color.Black else Color.White
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = contentColor)
        } else if (selected) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = contentColor)
        }
    }
}
