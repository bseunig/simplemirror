package de.benjaminseunig.simplemirror.ui.editor

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import de.benjaminseunig.simplemirror.render.ShaderUniforms
import de.benjaminseunig.simplemirror.render.setUniforms
import kotlin.math.max

/**
 * Zeichnet [bitmap] mit dem Spiegel-Shader. [uniforms] wird erst beim Zeichnen gelesen, damit
 * Parameteränderungen nur neu zeichnen, statt neu aufzubauen. Mit [cover] füllt das Bild die
 * Fläche und wird mittig zugeschnitten (für Thumbnails).
 */
fun Modifier.drawMirror(
    shader: RuntimeShader,
    bitmap: Bitmap,
    uniforms: () -> ShaderUniforms,
    cover: Boolean = false,
    overlay: DrawScope.() -> Unit = {},
): Modifier = drawWithCache {
    val brush = ShaderBrush(shader)
    val target = if (cover) {
        val scale = max(size.width / bitmap.width, size.height / bitmap.height)
        Size(bitmap.width * scale, bitmap.height * scale)
    } else {
        size
    }
    onDrawBehind {
        shader.setUniforms(uniforms(), bitmap.width.toFloat(), bitmap.height.toFloat(), target.width, target.height)
        clipRect {
            translate((size.width - target.width) / 2, (size.height - target.height) / 2) {
                drawRect(Color.White, size = target) // Wie im Export: transparente Stellen werden weiß.
                drawRect(brush, size = target)
            }
        }
        overlay()
    }
}
