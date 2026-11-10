package de.benjaminseunig.simplemirror.render

import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.RadialParams
import de.benjaminseunig.simplemirror.effect.Side
import kotlin.math.PI

/** Werte für die Uniforms von [MirrorShader]; reine Daten, damit die Zuordnung testbar ist. */
data class ShaderUniforms(
    val mode: Int,
    val axisX: Float = 0.5f,
    val axisY: Float = 0.5f,
    val sideX: Float = -1f,
    val sideY: Float = -1f,
    val count: Int = 1,
    val offsetX: Float = 0.5f,
    val offsetY: Float = 0.5f,
    val sourceX: Float = 0.5f,
    val sourceY: Float = 0.5f,
    val rotationRadians: Float = 0f,
    val zoom: Float = 1f,
    /** 0 = Tunnel aus. */
    val tunnelLevels: Int = 0,
    val tunnelScale: Float = 0.75f,
    val tunnelRotationRadians: Float = 0f,
    val tunnelX: Float = 0.5f,
    val tunnelY: Float = 0.5f,
)

private fun Side.sign() = if (this == Side.START) -1f else 1f

private fun Float.toRadians() = (this * PI / 180.0).toFloat()

fun EffectSettings.toShaderUniforms(): ShaderUniforms {
    val uniforms = patternUniforms()
    if (!tunnel.enabled) return uniforms
    return uniforms.copy(
        tunnelLevels = tunnel.levels,
        tunnelScale = tunnel.scale,
        tunnelRotationRadians = tunnel.rotation.toRadians(),
        tunnelX = tunnel.centerX,
        tunnelY = tunnel.centerY,
    )
}

private fun RadialParams.toUniforms(mode: Int) = ShaderUniforms(
    mode = mode,
    axisX = centerX,
    axisY = centerY,
    count = segments,
    sourceX = sourceX,
    sourceY = sourceY,
    rotationRadians = rotation.toRadians(),
    zoom = zoom,
)

private fun EffectSettings.patternUniforms(): ShaderUniforms = when (type) {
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
    EffectType.STRIPES_H -> ShaderUniforms(
        mode = MirrorShader.MODE_STRIPES_H,
        count = stripesH.count,
        offsetX = stripesH.offset,
    )
    EffectType.STRIPES_V -> ShaderUniforms(
        mode = MirrorShader.MODE_STRIPES_V,
        count = stripesV.count,
        offsetY = stripesV.offset,
    )
    EffectType.GRID -> ShaderUniforms(
        mode = MirrorShader.MODE_GRID,
        count = grid.count,
        offsetX = grid.offsetX,
        offsetY = grid.offsetY,
    )
    EffectType.KALEIDOSCOPE -> kaleidoscope.toUniforms(MirrorShader.MODE_KALEIDOSCOPE)
    EffectType.ROTATION -> rotation.toUniforms(MirrorShader.MODE_ROTATION)
}
