package de.benjaminseunig.simplemirror.ui.components

import android.graphics.Color as AndroidColor
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import kotlin.math.roundToInt

private fun hsv(hue: Float, saturation: Float, value: Float) = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)))

/** Einfacher HSV-Farbwähler: Farbton, Sättigung und Helligkeit als Slider mit Verlaufsanzeige. */
@Composable
fun HsvColorDialog(
    initialColor: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val initial = remember(initialColor) { FloatArray(3).also { AndroidColor.colorToHSV(initialColor, it) } }
    var hue by rememberSaveable { mutableFloatStateOf(initial[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(initial[1]) }
    var value by rememberSaveable { mutableFloatStateOf(initial[2]) }
    val color = hsv(hue, saturation, value)
    val preview = stringResource(R.string.hsv_preview)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.color_custom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .semantics { contentDescription = preview },
                )
                GradientSlider(
                    label = R.string.hsv_hue,
                    valueText = stringResource(R.string.value_degrees, hue.roundToInt()),
                    value = hue,
                    range = 0f..360f,
                    brush = Brush.horizontalGradient((0..6).map { hsv(it * 60f, 1f, 1f) }),
                ) { hue = it }
                GradientSlider(
                    label = R.string.hsv_saturation,
                    valueText = stringResource(R.string.value_percent, (saturation * 100).roundToInt()),
                    value = saturation,
                    range = 0f..1f,
                    brush = Brush.horizontalGradient(listOf(hsv(hue, 0f, value), hsv(hue, 1f, value))),
                ) { saturation = it }
                GradientSlider(
                    label = R.string.hsv_value,
                    valueText = stringResource(R.string.value_percent, (value * 100).roundToInt()),
                    value = value,
                    range = 0f..1f,
                    brush = Brush.horizontalGradient(listOf(Color.Black, hsv(hue, saturation, 1f))),
                ) { value = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))) }) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun GradientSlider(
    @StringRes label: Int,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    brush: Brush,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(brush),
        )
        val state = remember(range) { SliderState(value, trackRange = range) }
        state.value = value
        Slider(state = state, onValueChange = onChange)
    }
}
