package de.benjaminseunig.simplemirror.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader

/**
 * AGSL-Quelltext für alle Spiegeleffekte. Inverse Abbildung: Für jeden Ausgabepunkt
 * wird berechnet, welcher Punkt des Quellbilds gelesen wird.
 */
object MirrorShader {

    const val MODE_ORIGINAL = 0
    const val MODE_MIRROR_H = 1
    const val MODE_MIRROR_V = 2
    const val MODE_MIRROR_QUAD = 3

    const val UNIFORM_IMAGE = "image"

    const val SOURCE = """
        uniform shader image;   // Quellbild, als BitmapShader mit TileMode.MIRROR
        uniform float2 imageSize;   // Größe des Quellbilds in px
        uniform float2 outputSize;  // Größe der Zeichenfläche in px
        uniform int mode;
        uniform float2 axis;        // Achsposition bzw. Zentrum, normiert 0..1
        uniform float2 side;        // Vorlage je Achse: -1 = links/oben, +1 = rechts/unten

        // Faltet t an der Achse a: Die Vorlage-Seite bleibt, die andere wird ihr Spiegelbild.
        float fold(float t, float a, float s) {
            return a + s * abs(t - a);
        }

        half4 main(float2 fragCoord) {
            float2 p = fragCoord / outputSize;
            float2 q = p;

            if (mode == 1) {
                q.x = fold(p.x, axis.x, side.x);
            } else if (mode == 2) {
                q.y = fold(p.y, axis.y, side.y);
            } else if (mode == 3) {
                q = float2(fold(p.x, axis.x, side.x), fold(p.y, axis.y, side.y));
            }

            return image.eval(q * imageSize);
        }
    """
}

fun createMirrorShader(imageShader: BitmapShader): RuntimeShader =
    RuntimeShader(MirrorShader.SOURCE).apply {
        setInputShader(MirrorShader.UNIFORM_IMAGE, imageShader)
    }

/** Quellbild als Shader; Zugriffe außerhalb des Bildes werden gespiegelt wiederholt. */
fun mirrorTiledShader(bitmap: Bitmap, linear: Boolean = true): BitmapShader =
    BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
        filterMode = if (linear) BitmapShader.FILTER_MODE_LINEAR else BitmapShader.FILTER_MODE_NEAREST
    }

fun RuntimeShader.setUniforms(
    uniforms: ShaderUniforms,
    imageWidth: Float,
    imageHeight: Float,
    outputWidth: Float,
    outputHeight: Float,
) {
    setFloatUniform("imageSize", imageWidth, imageHeight)
    setFloatUniform("outputSize", outputWidth, outputHeight)
    setIntUniform("mode", uniforms.mode)
    setFloatUniform("axis", uniforms.axisX, uniforms.axisY)
    setFloatUniform("side", uniforms.sideX, uniforms.sideY)
}
