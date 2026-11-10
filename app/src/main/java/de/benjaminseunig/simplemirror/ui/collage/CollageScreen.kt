package de.benjaminseunig.simplemirror.ui.collage

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import de.benjaminseunig.simplemirror.ui.components.ConnectedChoice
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

private enum class CollageTab(@param:StringRes val label: Int) {
    LAYOUT(R.string.collage_tab_layout),
    DESIGN(R.string.collage_tab_design),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollageScreen(
    state: CollageUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (CollageEvent) -> Unit,
    onChangePhotos: () -> Unit,
    onReplacePhoto: (Int) -> Unit,
) {
    BackHandler { onEvent(CollageEvent.Close) }
    val layout = state.layout
    var tab by rememberSaveable { mutableStateOf(CollageTab.LAYOUT) }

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
                actions = {
                    TextButton(onClick = onChangePhotos, enabled = !state.isLoading) {
                        Text(stringResource(R.string.collage_change_photos))
                    }
                    TextButton(
                        onClick = { onEvent(CollageEvent.Save) },
                        enabled = layout != null && !state.isLoading && !state.isExporting,
                    ) {
                        Text(stringResource(R.string.action_save))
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
                if (layout != null && state.photos.size == layout.photoCount) {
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
                        onSwap = { from, to -> onEvent(CollageEvent.SwapCells(from, to)) },
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                    )
                }
                if (state.isLoading || layout == null) CircularProgressIndicator()

                val exportProgress = state.exportProgress
                if (exportProgress != null) {
                    val progress by animateFloatAsState(exportProgress, label = "export")
                    val description = stringResource(R.string.saving)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .semantics { contentDescription = description },
                    )
                }

                // Werkzeugleiste für die gewählte Zelle (SPEC 5.1). Sie erscheint auf der Seite, die die
                // gewählte Zelle nicht verdeckt: bei Zellen in der unteren Hälfte oben, sonst unten.
                val selected = state.selectedCell
                val cell = selected?.let { layout?.rects?.getOrNull(it) }
                var toolbarOnTop by remember { mutableStateOf(false) }
                if (cell != null) toolbarOnTop = (cell.top + cell.bottom) / 2 > 0.5f
                // Voll qualifiziert: In der umgebenden Column wäre sonst die ColumnScope-Variante gemeint.
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected != null,
                    enter = fadeIn() + slideInVertically { if (toolbarOnTop) -it else it },
                    exit = fadeOut() + slideOutVertically { if (toolbarOnTop) -it else it },
                    modifier = Modifier
                        .align(if (toolbarOnTop) Alignment.TopCenter else Alignment.BottomCenter)
                        .padding(vertical = 12.dp),
                ) {
                    // Beim Ausblenden bleibt der letzte Index sichtbar, bis die Animation fertig ist.
                    var lastSelected by remember { mutableIntStateOf(0) }
                    if (selected != null) lastSelected = selected
                    HorizontalFloatingToolbar(expanded = true) {
                        TextButton(onClick = { onReplacePhoto(lastSelected) }) {
                            ButtonIcon(R.drawable.ic_add_photo_alternate)
                            Text(stringResource(R.string.collage_replace))
                        }
                        TextButton(onClick = { onEvent(CollageEvent.ResetCrop(lastSelected)) }) {
                            ButtonIcon(R.drawable.ic_crop_free)
                            Text(stringResource(R.string.collage_reset_crop))
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.collage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ConnectedChoice(
                options = CollageTab.entries,
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text(stringResource(it.label)) }
            when (tab) {
                CollageTab.LAYOUT -> LayoutBar(
                    layouts = state.availableLayouts,
                    selected = layout,
                    design = state.settings.design,
                    onSelect = { onEvent(CollageEvent.SelectLayout(it.id)) },
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                CollageTab.DESIGN -> CollageDesignControls(
                    design = state.settings.design,
                    onChange = { onEvent(CollageEvent.UpdateDesign(it)) },
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ButtonIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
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
