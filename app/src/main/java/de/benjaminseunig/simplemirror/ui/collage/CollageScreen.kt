package de.benjaminseunig.simplemirror.ui.collage

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import de.benjaminseunig.simplemirror.ui.components.AppBarInsets
import de.benjaminseunig.simplemirror.ui.components.ConnectedChoice
import de.benjaminseunig.simplemirror.ui.components.HsvColorDialog
import de.benjaminseunig.simplemirror.ui.components.SidePanelWidth
import de.benjaminseunig.simplemirror.ui.components.isWideWindow

private enum class CollageTab(@param:StringRes val label: Int) {
    LAYOUT(R.string.collage_tab_layout),
    DESIGN(R.string.collage_tab_design),
}

/** Zurück wird zentral in SimpleMirrorApp behandelt (Predictive Back mit Vorschau des Start-Screens). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollageScreen(
    state: CollageUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (CollageEvent) -> Unit,
    onChangePhotos: () -> Unit,
    onReplacePhoto: (Int) -> Unit,
) {
    val layout = state.layout
    // Hier statt in Controls: Hoch- und Querformat rufen Controls an verschiedenen Stellen auf,
    // dort gemerkter Zustand ginge beim Drehen verloren.
    var tab by rememberSaveable { mutableStateOf(CollageTab.LAYOUT) }
    var showColorPicker by rememberSaveable { mutableStateOf(false) }
    if (showColorPicker) {
        HsvColorDialog(
            initialColor = state.settings.design.backgroundColor,
            onDismiss = { showColorPicker = false },
            onConfirm = { color ->
                showColorPicker = false
                onEvent(CollageEvent.UpdateDesign(state.settings.design.copy(backgroundColor = color)))
            },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.collage_title)) },
                windowInsets = AppBarInsets,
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
        if (isWideWindow()) {
            Row(Modifier.fillMaxSize().padding(innerPadding)) {
                PreviewArea(state, onEvent, onReplacePhoto, Modifier.weight(1f).fillMaxHeight())
                Controls(
                    state = state,
                    tab = tab,
                    onSelectTab = { tab = it },
                    onEvent = onEvent,
                    onPickCustomColor = { showColorPicker = true },
                    scrollDesign = false,
                    modifier = Modifier
                        .width(SidePanelWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                )
            }
        } else {
            Column(Modifier.fillMaxSize().padding(innerPadding)) {
                PreviewArea(state, onEvent, onReplacePhoto, Modifier.weight(1f).fillMaxWidth())
                Controls(state, tab, { tab = it }, onEvent, { showColorPicker = true }, scrollDesign = true)
            }
        }
    }
}

@Composable
private fun PreviewArea(
    state: CollageUiState,
    onEvent: (CollageEvent) -> Unit,
    onReplacePhoto: (Int) -> Unit,
    modifier: Modifier,
) {
    val layout = state.layout
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest),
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
        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            visible = selected != null,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                slideInVertically(motion.defaultSpatialSpec()) { if (toolbarOnTop) -it else it },
            exit = fadeOut(motion.fastEffectsSpec()) +
                slideOutVertically(motion.fastSpatialSpec()) { if (toolbarOnTop) -it else it },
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
}

/**
 * Hinweis, Reiter und deren Inhalt. Im Hochformat scrollt nur die Gestaltung in begrenzter Höhe
 * ([scrollDesign]); in der Seitenleiste scrollt der ganze Bereich.
 */
@Composable
private fun Controls(
    state: CollageUiState,
    tab: CollageTab,
    onSelectTab: (CollageTab) -> Unit,
    onEvent: (CollageEvent) -> Unit,
    onPickCustomColor: () -> Unit,
    scrollDesign: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    Column(modifier) {
        Text(
            text = stringResource(R.string.collage_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        ConnectedChoice(
            options = CollageTab.entries,
            selected = tab,
            onSelect = onSelectTab,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) { Text(stringResource(it.label)) }
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using
                    SizeTransform(sizeAnimationSpec = { _, _ -> motion.defaultSpatialSpec() })
            },
            label = "tab",
        ) { shown ->
            when (shown) {
                CollageTab.LAYOUT -> LayoutBar(
                    layouts = state.availableLayouts,
                    selected = state.layout,
                    design = state.settings.design,
                    onSelect = { onEvent(CollageEvent.SelectLayout(it.id)) },
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                CollageTab.DESIGN -> CollageDesignControls(
                    design = state.settings.design,
                    onChange = { onEvent(CollageEvent.UpdateDesign(it)) },
                    onPickCustomColor = onPickCustomColor,
                    modifier = if (scrollDesign) {
                        Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(16.dp)
                    } else {
                        Modifier.padding(16.dp)
                    },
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
