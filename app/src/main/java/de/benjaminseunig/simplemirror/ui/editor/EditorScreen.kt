package de.benjaminseunig.simplemirror.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (EditorEvent) -> Unit,
) {
    BackHandler { onEvent(EditorEvent.Close) }
    val settings = state.settings

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(settings.type.labelRes())) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(EditorEvent.Close) }) {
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
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center,
            ) {
                val preview = state.preview
                if (preview == null) {
                    CircularProgressIndicator()
                } else {
                    MirrorPreview(
                        bitmap = preview,
                        settings = settings,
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
            Text(
                text = stringResource(if (settings.isDraggable) R.string.editor_hint_drag else R.string.editor_hint_compare),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            EffectBar(
                thumbnail = state.thumbnail,
                settings = settings,
                onSelect = { onEvent(EditorEvent.SelectEffect(it)) },
            )
            EffectParameters(
                settings = settings,
                onEvent = onEvent,
                modifier = Modifier
                    .animateContentSize()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            )
        }
    }
}
