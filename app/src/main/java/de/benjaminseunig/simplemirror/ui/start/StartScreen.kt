package de.benjaminseunig.simplemirror.ui.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.benjaminseunig.simplemirror.R
import de.benjaminseunig.simplemirror.ui.components.isWideWindow
import de.benjaminseunig.simplemirror.ui.theme.SimpleMirrorTheme

@Composable
fun StartScreen(
    isLoading: Boolean,
    cameraAvailable: Boolean,
    snackbarHostState: SnackbarHostState,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onCreateCollage: () -> Unit,
) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.start_subtitle),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))

            if (isWideWindow()) {
                // Nebeneinander, gleich hoch; passt so auch im Querformat ohne Scrollen.
                Row(
                    modifier = Modifier.widthIn(max = 960.dp).height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MirrorCard(isLoading, cameraAvailable, onPickPhoto, onTakePhoto, Modifier.weight(1f).fillMaxHeight())
                    CollageCard(isLoading, onCreateCollage, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                MirrorCard(isLoading, cameraAvailable, onPickPhoto, onTakePhoto, Modifier.widthIn(max = 480.dp).fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                CollageCard(isLoading, onCreateCollage, Modifier.widthIn(max = 480.dp).fillMaxWidth())
            }

            if (isLoading) {
                Spacer(Modifier.height(24.dp))
                CircularProgressIndicator()
            }

            Spacer(Modifier.height(24.dp))
            TextButton(onClick = { showAbout = true }) { Text(stringResource(R.string.about_title)) }
        }
    }
}

@Composable
private fun MirrorCard(
    isLoading: Boolean,
    cameraAvailable: Boolean,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    modifier: Modifier,
) {
    Card(modifier) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.start_section_mirror),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Button(
                onClick = onPickPhoto,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ButtonIcon(R.drawable.ic_photo_library)
                Text(stringResource(R.string.start_pick_photo))
            }
            if (cameraAvailable) {
                FilledTonalButton(
                    onClick = onTakePhoto,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ButtonIcon(R.drawable.ic_photo_camera)
                    Text(stringResource(R.string.start_take_photo))
                }
            }
        }
    }
}

@Composable
private fun CollageCard(isLoading: Boolean, onCreateCollage: () -> Unit, modifier: Modifier) {
    Card(modifier) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.start_section_collage),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.start_collage_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onCreateCollage,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ButtonIcon(R.drawable.ic_grid_view)
                Text(stringResource(R.string.start_create_collage))
            }
        }
    }
}

@Composable
private fun ButtonIcon(iconRes: Int) {
    // Dekorativ: Der Button-Text beschreibt die Aktion bereits.
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        modifier = Modifier.size(ButtonDefaults.IconSize),
    )
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
}

@Preview(showBackground = true)
@Composable
private fun StartScreenPreview() {
    SimpleMirrorTheme(dynamicColor = false) {
        StartScreen(
            isLoading = false,
            cameraAvailable = true,
            snackbarHostState = SnackbarHostState(),
            onPickPhoto = {},
            onTakePhoto = {},
            onCreateCollage = {},
        )
    }
}
