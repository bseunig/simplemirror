package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.benjaminseunig.simplemirror.effect.EffectSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MirrorPreviewTest {

    @get:Rule
    val rule = createComposeRule()

    /** Der Export füllt transparente Stellen weiß; die Vorschau muss dasselbe zeigen, auch im Dark Mode. */
    @Test
    fun transparentPhotoIsShownOnWhiteLikeInTheExport() {
        val transparent = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        rule.setContent {
            Box(Modifier.background(Color.Black)) {
                MirrorPreview(transparent, EffectSettings(), "Vorschau", { _, _ -> }, Modifier.size(100.dp))
            }
        }
        val image = rule.onNodeWithContentDescription("Vorschau").captureToImage().asAndroidBitmap()
        assertEquals(android.graphics.Color.WHITE, image.getPixel(image.width / 2, image.height / 2))
    }
}
