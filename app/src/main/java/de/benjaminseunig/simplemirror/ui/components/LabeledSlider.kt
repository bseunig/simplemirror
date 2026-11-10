package de.benjaminseunig.simplemirror.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * Slider mit Beschriftung und angezeigtem Wert. TalkBack liest Beschriftung und Wert so vor,
 * wie sie auf dem Bildschirm stehen (z. B. „Achse, 50 %“) statt eines Prozentwerts des Bereichs.
 * [decoration] erscheint zwischen Beschriftung und Slider, etwa ein Farbverlauf.
 */
@Composable
fun LabeledSlider(
    @StringRes label: Int,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    decoration: (@Composable () -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    val labelText = stringResource(label)
    Column {
        // Die Texte gehören zum Slider; einzeln vorgelesen wären sie doppelt.
        Row(Modifier.clearAndSetSemantics {}) {
            Text(labelText, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        decoration?.invoke()
        val state = remember(range, steps) { SliderState(value, steps, range) }
        state.value = value
        Slider(
            state = state,
            onValueChange = onChange,
            modifier = Modifier.semantics {
                contentDescription = labelText
                stateDescription = valueText
            },
        )
    }
}
