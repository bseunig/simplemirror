package de.benjaminseunig.simplemirror.render

import de.benjaminseunig.simplemirror.effect.AxisParams
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.QuadParams
import de.benjaminseunig.simplemirror.effect.Side
import org.junit.Assert.assertEquals
import org.junit.Test

class ShaderUniformsTest {

    private val settings = EffectSettings(
        mirrorH = AxisParams(0.3f, Side.END),
        mirrorV = AxisParams(0.6f, Side.START),
        quad = QuadParams(0.2f, 0.8f, Side.END, Side.START),
    )

    @Test
    fun original() {
        assertEquals(MirrorShader.MODE_ORIGINAL, settings.copy(type = EffectType.ORIGINAL).toShaderUniforms().mode)
    }

    @Test
    fun mirrorHorizontalUsesXAxisOnly() {
        assertEquals(
            ShaderUniforms(MirrorShader.MODE_MIRROR_H, axisX = 0.3f, sideX = 1f),
            settings.copy(type = EffectType.MIRROR_H).toShaderUniforms(),
        )
    }

    @Test
    fun mirrorVerticalUsesYAxisOnly() {
        assertEquals(
            ShaderUniforms(MirrorShader.MODE_MIRROR_V, axisY = 0.6f, sideY = -1f),
            settings.copy(type = EffectType.MIRROR_V).toShaderUniforms(),
        )
    }

    @Test
    fun quadUsesBothAxes() {
        assertEquals(
            ShaderUniforms(MirrorShader.MODE_MIRROR_QUAD, 0.2f, 0.8f, 1f, -1f),
            settings.copy(type = EffectType.MIRROR_QUAD).toShaderUniforms(),
        )
    }
}
