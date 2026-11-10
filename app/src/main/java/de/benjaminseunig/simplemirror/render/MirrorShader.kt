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
    const val MODE_STRIPES_H = 4
    const val MODE_STRIPES_V = 5
    const val MODE_GRID = 6
    const val MODE_KALEIDOSCOPE = 7
    const val MODE_ROTATION = 8

    const val UNIFORM_IMAGE = "image"

    const val SOURCE = """
        uniform shader image;       // Quellbild, als BitmapShader mit TileMode.MIRROR
        uniform float2 imageSize;   // Größe des Quellbilds in px
        uniform float2 outputSize;  // Größe der Zeichenfläche in px
        uniform int mode;
        uniform float2 axis;        // Achsposition bzw. Zentrum der Ausgabe, normiert 0..1
        uniform float2 side;        // Vorlage je Achse: -1 = links/oben, +1 = rechts/unten
        uniform int count;          // Streifen, Kacheln bzw. Segmente
        uniform float2 offset;      // Ausschnitt-Position bei Streifen und Raster, 0..1
        uniform float2 sourceCenter; // Quellzentrum bei Kaleidoskop und Rotation, normiert
        uniform float rotation;     // Drehung in Bogenmaß
        uniform float zoom;
        uniform int tunnelLevels;   // 0 = Tunnel aus
        uniform float tunnelScale;  // Skalierung s pro Ebene
        uniform float tunnelRotation; // Drehung φ pro Ebene in Bogenmaß
        uniform float2 tunnelCenter;

        const float PI = 3.14159265;

        // Faltet t an der Achse a: Die Vorlage-Seite bleibt, die andere wird ihr Spiegelbild.
        float fold(float t, float a, float s) {
            return a + s * abs(t - a);
        }

        // n Streifen auf [0,1], jeder zweite gespiegelt; alle zeigen denselben Bildstreifen der Breite 1/n.
        float stripe(float t, float n, float o) {
            float i = floor(t * n);
            float local = fract(t * n);
            if (mod(i, 2.0) == 1.0) {
                local = 1.0 - local;
            }
            return o * (1.0 - 1.0 / n) + local / n;
        }

        // Polarwinkel in ein Segment der Breite 2π/n falten; mit Spiegelung wird die zweite Hälfte umgeklappt.
        float2 radial(float2 p, float n, bool mirror) {
            // Seitenverhältnis-Korrektur: Einheiten so, dass Kreise rund bleiben.
            float2 k = outputSize / min(outputSize.x, outputSize.y);
            float2 d = (p - axis) * k;
            float r = length(d);
            float segment = 2.0 * PI / n;
            float a = mod(atan(d.y, d.x) - rotation, segment);
            if (mirror && a > 0.5 * segment) {
                a = segment - a;
            }
            return sourceCenter + r * zoom * float2(cos(a), sin(a)) / k;
        }

        float2 rotate(float2 v, float angle) {
            float c = cos(angle);
            float s = sin(angle);
            return float2(c * v.x - s * v.y, s * v.x + c * v.y);
        }

        // Tunnel: von der tiefsten Ebene abwärts die erste Ebene i suchen, deren Punkt im Bild liegt:
        // q = c + R(−i·φ) · (p − c) / s^i. Ebene i−1 entsteht aus Ebene i durch Multiplikation mit s·R(φ).
        float2 tunnel(float2 p) {
            float2 k = outputSize / min(outputSize.x, outputSize.y);
            float2 d = (p - tunnelCenter) * k;
            // Ebenen mit |d| / s^i > Abstand zur fernsten Bildecke liegen sicher außerhalb und werden übersprungen.
            float2 far = max(tunnelCenter, 1.0 - tunnelCenter) * k;
            float deepest = floor(log(length(far) / max(length(d), 1e-6)) / -log(tunnelScale) + 0.001);
            float start = clamp(deepest, 0.0, float(tunnelLevels));
            int levels = int(start);

            float2 v = rotate(d, -start * tunnelRotation) / pow(tunnelScale, start);
            float c = cos(tunnelRotation);
            float sn = sin(tunnelRotation);
            for (int i = 0; i < 20; i++) {
                if (i >= levels) {
                    break;
                }
                float2 q = tunnelCenter + v / k;
                if (q.x >= 0.0 && q.x <= 1.0 && q.y >= 0.0 && q.y <= 1.0) {
                    return q;
                }
                v = float2(c * v.x - sn * v.y, sn * v.x + c * v.y) * tunnelScale;
            }
            return p;
        }

        // Inverse Abbildung des Musters: welcher Quellpunkt (normiert) für den Punkt p gelesen wird.
        float2 pattern(float2 p) {
            float2 q = p;
            float n = float(count);

            if (mode == 1) {
                q.x = fold(p.x, axis.x, side.x);
            } else if (mode == 2) {
                q.y = fold(p.y, axis.y, side.y);
            } else if (mode == 3) {
                q = float2(fold(p.x, axis.x, side.x), fold(p.y, axis.y, side.y));
            } else if (mode == 4) {
                q.x = stripe(p.x, n, offset.x);
            } else if (mode == 5) {
                q.y = stripe(p.y, n, offset.y);
            } else if (mode == 6) {
                q = float2(stripe(p.x, n, offset.x), stripe(p.y, n, offset.y));
            } else if (mode == 7) {
                q = radial(p, n, true);
            } else if (mode == 8) {
                q = radial(p, n, false);
            }
            return q;
        }

        half4 main(float2 fragCoord) {
            float2 p = fragCoord / outputSize;
            if (tunnelLevels > 0) {
                p = tunnel(p);
            }
            return image.eval(pattern(p) * imageSize);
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
    setIntUniform("count", uniforms.count)
    setFloatUniform("offset", uniforms.offsetX, uniforms.offsetY)
    setFloatUniform("sourceCenter", uniforms.sourceX, uniforms.sourceY)
    setFloatUniform("rotation", uniforms.rotationRadians)
    setFloatUniform("zoom", uniforms.zoom)
    setIntUniform("tunnelLevels", uniforms.tunnelLevels)
    setFloatUniform("tunnelScale", uniforms.tunnelScale)
    setFloatUniform("tunnelRotation", uniforms.tunnelRotationRadians)
    setFloatUniform("tunnelCenter", uniforms.tunnelX, uniforms.tunnelY)
}
