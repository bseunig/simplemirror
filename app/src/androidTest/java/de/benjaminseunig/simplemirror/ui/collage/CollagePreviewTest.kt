package de.benjaminseunig.simplemirror.ui.collage

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.benjaminseunig.simplemirror.collage.CellCrop
import de.benjaminseunig.simplemirror.collage.CollageDesign
import de.benjaminseunig.simplemirror.collage.LayoutCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Gesten auf den Collage-Zellen: Pinch zoomt, Ziehen verschiebt, Antippen wählt aus. */
@RunWith(AndroidJUnit4::class)
class CollagePreviewTest {

    @get:Rule
    val compose = createComposeRule()

    private var crops by mutableStateOf(List(2) { CellCrop() })
    private var selected by mutableStateOf<Int?>(null)
    private val swaps = mutableListOf<Pair<Int, Int>>()

    private fun showCollage() {
        // Fotos 4:3 in hochkant-schmalen Zellen: waagerecht ist Spielraum zum Verschieben.
        val photos = List(2) { Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) } }
        compose.setContent {
            CollagePreview(
                layout = LayoutCatalog.byId("2_side_by_side")!!,
                design = CollageDesign(),
                photos = photos,
                crops = crops,
                selectedCell = selected,
                cellDescriptions = listOf("Foto 1", "Foto 2"),
                onSelectCell = { selected = it },
                onCropChange = { index, crop -> crops = crops.toMutableList().also { it[index] = crop } },
                onSwap = { from, to -> swaps += from to to },
                modifier = Modifier.size(400.dp),
            )
        }
    }

    @Test
    fun pinchZoomsOnlyTheTouchedCell() {
        showCollage()
        compose.onNodeWithContentDescription("Foto 1").performTouchInput {
            pinch(
                start0 = center - Offset(15f, 0f), end0 = center - Offset(70f, 0f),
                start1 = center + Offset(15f, 0f), end1 = center + Offset(70f, 0f),
            )
        }
        compose.waitForIdle()
        assertTrue("Zoom nach Pinch: ${crops[0].zoom}", crops[0].zoom > 2f)
        assertTrue(crops[0].zoom <= CellCrop.MAX_ZOOM)
        assertEquals(CellCrop(), crops[1])
        assertEquals(null, selected)
    }

    @Test
    fun dragMovesTheVisibleSectionWithTheFinger() {
        showCollage()
        compose.onNodeWithContentDescription("Foto 2").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        // Finger nach links → Foto folgt nach links → Ausschnitt wandert nach rechts.
        assertTrue("centerX nach Ziehen: ${crops[1].centerX}", crops[1].centerX > 0.5f)
        assertEquals(0.5f, crops[1].centerY, 1e-4f)
        assertEquals(CellCrop(), crops[0])
        assertEquals(null, selected)
    }

    @Test
    fun tapSelectsAndSecondTapDeselects() {
        showCollage()
        compose.onNodeWithContentDescription("Foto 2").performTouchInput { down(center); up() }
        compose.waitForIdle()
        assertEquals(1, selected)
        compose.onNodeWithContentDescription("Foto 2").performTouchInput { down(center); up() }
        compose.waitForIdle()
        assertEquals(null, selected)
        assertEquals(List(2) { CellCrop() }, crops)
    }

    @Test
    fun longPressAndDragOntoAnotherCellSwaps() {
        showCollage()
        compose.onNodeWithContentDescription("Foto 1").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            // Zelle 2 liegt rechts daneben: um eine Zellbreite nach rechts ziehen.
            moveBy(Offset(width / 2f, 0f))
            moveBy(Offset(width / 2f, 0f))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf(0 to 1), swaps)
        assertEquals(List(2) { CellCrop() }, crops)
        assertEquals(null, selected)
    }

    @Test
    fun longPressReleasedOnTheSameCellDoesNotSwap() {
        showCollage()
        compose.onNodeWithContentDescription("Foto 1").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(5f, 5f))
            up()
        }
        compose.waitForIdle()
        assertEquals(emptyList<Pair<Int, Int>>(), swaps)
    }

    @Test
    fun accessibilityActionSwapsWithNextCell() {
        showCollage()
        performAction("Foto 1", "Mit nächstem Foto tauschen")
        performAction("Foto 2", "Mit vorherigem Foto tauschen")
        assertEquals(listOf(0 to 1, 1 to 0), swaps)
    }

    private fun performAction(cell: String, label: String) {
        val actions = compose.onNodeWithContentDescription(cell).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.single { it.label == label }.action() }
    }
}
