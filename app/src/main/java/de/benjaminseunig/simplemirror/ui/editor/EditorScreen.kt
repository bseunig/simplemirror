package de.benjaminseunig.simplemirror.ui.editor

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.ui.components.AppBarInsets
import de.benjaminseunig.simplemirror.ui.components.SidePanelWidth
import de.benjaminseunig.simplemirror.ui.components.isWideWindow

/** Zurück wird zentral in SimpleMirrorApp behandelt (Predictive Back mit Vorschau des Start-Screens). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (EditorEvent) -> Unit,
    onBack: () -> Unit,
) {
    val settings = state.settings

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(settings.type.labelRes())) },
                windowInsets = AppBarInsets,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onEvent(EditorEvent.Reset) },
                        enabled = settings.resetCurrent() != settings,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_restart_alt),
                            contentDescription = stringResource(R.string.action_reset),
                        )
                    }
                    TextButton(
                        onClick = { onEvent(EditorEvent.Save) },
                        enabled = state.preview != null && !state.isExporting,
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (isWideWindow()) {
            Row(Modifier.fillMaxSize().padding(innerPadding)) {
                PreviewArea(state, onEvent, Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier
                        .width(SidePanelWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Hint(state)
                    EffectBar(state.thumbnail, settings, onSelect = { onEvent(EditorEvent.SelectEffect(it)) })
                    EffectParameters(
                        settings = settings,
                        onEvent = onEvent,
                        modifier = Modifier
                            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                            .padding(16.dp),
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(innerPadding)) {
                PreviewArea(state, onEvent, Modifier.weight(1f).fillMaxWidth())
                Hint(state)
                EffectBar(state.thumbnail, settings, onSelect = { onEvent(EditorEvent.SelectEffect(it)) })
                EffectParameters(
                    settings = settings,
                    onEvent = onEvent,
                    modifier = Modifier
                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun PreviewArea(state: EditorUiState, onEvent: (EditorEvent) -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center,
    ) {
        val preview = state.preview
        if (preview == null) {
            CircularProgressIndicator()
        } else {
            MirrorPreview(
                bitmap = preview,
                settings = state.settings,
                contentDescription = stringResource(R.string.editor_preview),
                onPositionChange = { x, y -> onEvent(EditorEvent.DragTo(x, y)) },
                modifier = Modifier.fillMaxSize(),
            )
        }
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
    }
}

@Composable
private fun Hint(state: EditorUiState) {
    Text(
        text = stringResource(if (state.settings.isDraggable) R.string.editor_hint_drag else R.string.editor_hint_compare),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
