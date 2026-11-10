package de.benjaminseunig.simplemirror.ui.collage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.collage.CollageDesign
import de.benjaminseunig.simplemirror.collage.CollageLayout
import de.benjaminseunig.simplemirror.collage.cellRects

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollageScreen(
    state: CollageUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (CollageEvent) -> Unit,
) {
    BackHandler { onEvent(CollageEvent.Close) }
    val layout = state.layout

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.collage_title)) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(CollageEvent.Close) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
            ) {
                if (layout == null || state.photos.isEmpty()) {
                    CircularProgressIndicator()
                } else {
                    val count = state.photos.size
                    val descriptions = (1..count).map { stringResource(R.string.collage_cell, it, count) }
                    CollagePreview(
                        layout = layout,
                        design = state.settings.design,
                        photos = state.photos,
                        crops = state.settings.photos.map { it.crop },
                        selectedCell = state.selectedCell,
                        cellDescriptions = descriptions,
                        onSelectCell = { onEvent(CollageEvent.SelectCell(it)) },
                        onCropChange = { index, crop -> onEvent(CollageEvent.UpdateCellTransform(index, crop)) },
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                    )
                }
            }
            Text(
                text = stringResource(R.string.collage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.collage_layout),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            LayoutBar(
                layouts = state.availableLayouts,
                selected = layout,
                design = state.settings.design,
                onSelect = { onEvent(CollageEvent.SelectLayout(it.id)) },
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

/** Horizontale Liste schematischer Layout-Vorschauen, passend zur Fotozahl. */
@Composable
private fun LayoutBar(
    layouts: List<CollageLayout>,
    selected: CollageLayout?,
    design: CollageDesign,
    onSelect: (CollageLayout) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(layouts, key = { it.id }) { layout ->
            val isSelected = layout == selected
            val label = stringResource(layout.label)
            val fill = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            val container = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(container)
                    .selectable(selected = isSelected, onClick = { onSelect(layout) }, role = Role.RadioButton)
                    .semantics { contentDescription = label }
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.aspectRatio(design.aspect.value)) {
                    // Schema mit festen, gut sichtbaren Abständen statt der echten Gestaltung.
                    val schema = CollageDesign(innerSpacing = 0.08f, outerMargin = 0f)
                    layout.cellRects(size.width, size.height, schema).forEach { r ->
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(r.left, r.top),
                            size = Size(r.width, r.height),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}
