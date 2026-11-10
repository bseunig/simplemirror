package de.benjaminseunig.simplemirror.render

import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.Side

/** Werte für die Uniforms von [MirrorShader]; reine Daten, damit die Zuordnung testbar ist. */
data class ShaderUniforms(
    val mode: Int,
    val axisX: Float = 0.5f,
    val axisY: Float = 0.5f,
    val sideX: Float = -1f,
    val sideY: Float = -1f,
)

private fun Side.sign() = if (this == Side.START) -1f else 1f

fun EffectSettings.toShaderUniforms(): ShaderUniforms = when (type) {
    EffectType.ORIGINAL -> ShaderUniforms(MirrorShader.MODE_ORIGINAL)
    EffectType.MIRROR_H -> ShaderUniforms(
        mode = MirrorShader.MODE_MIRROR_H,
        axisX = mirrorH.position,
        sideX = mirrorH.template.sign(),
    )
    EffectType.MIRROR_V -> ShaderUniforms(
        mode = MirrorShader.MODE_MIRROR_V,
        axisY = mirrorV.position,
        sideY = mirrorV.template.sign(),
    )
    EffectType.MIRROR_QUAD -> ShaderUniforms(
        mode = MirrorShader.MODE_MIRROR_QUAD,
        axisX = quad.centerX,
        axisY = quad.centerY,
        sideX = quad.templateX.sign(),
        sideY = quad.templateY.sign(),
    )
}
