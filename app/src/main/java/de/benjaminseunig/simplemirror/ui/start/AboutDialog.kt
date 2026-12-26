package de.benjaminseunig.simplemirror.ui.start

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.benjaminseunig.simplemirror.R

private enum class License(@param:StringRes val label: Int, @param:RawRes val text: Int) {
    MPL(R.string.license_mpl, R.raw.license_mpl_2_0),
    APACHE(R.string.license_apache, R.raw.license_apache_2_0),
}

/** Version, Herkunft und Lizenztexte. Der Link öffnet den Browser; die App selbst hat keinen Netzzugriff. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    var license by rememberSaveable { mutableStateOf<License?>(null) }
    val shown = license
    if (shown == null) {
        AboutOverview(onShowLicense = { license = it }, onDismiss = onDismiss)
    } else {
        LicenseText(shown, onBack = { license = null })
    }
}

@Composable
private fun AboutOverview(onShowLicense: (License) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val sourceUrl = stringResource(R.string.about_source_url)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.about_version, version))
                Text(stringResource(R.string.about_origin))
                Text(stringResource(R.string.about_license))
                Text(sourceUrl, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, sourceUrl.toUri()))
                    } catch (_: ActivityNotFoundException) {
                        // Ohne Browser bleibt die Adresse zum Abtippen sichtbar.
                    }
                }) { Text(stringResource(R.string.about_open_source)) }
                License.entries.forEach { license ->
                    TextButton(onClick = { onShowLicense(license) }) { Text(stringResource(license.label)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun LicenseText(license: License, onBack: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(license) { resources.openRawResource(license.text).bufferedReader().use { it.readText() } }
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(stringResource(license.label)) },
        text = {
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = { TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) } },
    )
}
