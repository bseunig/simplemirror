package de.benjaminseunig.simplemirror.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** Ab dieser Fensterbreite beginnt die Window-Size-Klasse „Medium“ (Material-Breakpoints). */
private val MEDIUM_WIDTH = 600.dp

/** Breite der Seitenleiste mit Bedienelementen bei Medium/Expanded-Breite. */
val SidePanelWidth = 360.dp

/**
 * true bei Medium- oder Expanded-Breite (Querformat, Tablet, aufgeklapptes Foldable): Vorschau links,
 * Bedienelemente als Seitenleiste rechts (SPEC 5.3). Entscheidend ist das Fenster, nicht der Gerätetyp.
 */
@Composable
fun isWideWindow(): Boolean {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return width >= MEDIUM_WIDTH
}

/** Insets für die obere App-Leiste: Statusleiste und seitliche Kamera-Aussparung im Querformat. */
val AppBarInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
