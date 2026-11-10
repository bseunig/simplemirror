package de.benjaminseunig.simplemirror.render

import de.benjaminseunig.simplemirror.effect.AxisParams
import de.benjaminseunig.simplemirror.effect.EffectSettings
import de.benjaminseunig.simplemirror.effect.EffectType
import de.benjaminseunig.simplemirror.effect.GridParams
import de.benjaminseunig.simplemirror.effect.QuadParams
import de.benjaminseunig.simplemirror.effect.RadialParams
import de.benjaminseunig.simplemirror.effect.Side
import de.benjaminseunig.simplemirror.effect.StripesParams
import de.benjaminseunig.simplemirror.effect.TunnelParams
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

    @Test
    fun stripesUseTheirOwnAxis() {
        val h = EffectSettings(type = EffectType.STRIPES_H, stripesH = StripesParams(4, 0.2f)).toShaderUniforms()
        assertEquals(ShaderUniforms(MirrorShader.MODE_STRIPES_H, count = 4, offsetX = 0.2f), h)
        val v = EffectSettings(type = EffectType.STRIPES_V, stripesV = StripesParams(5, 0.8f)).toShaderUniforms()
        assertEquals(ShaderUniforms(MirrorShader.MODE_STRIPES_V, count = 5, offsetY = 0.8f), v)
    }

    @Test
    fun gridUsesBothOffsets() {
        val grid = EffectSettings(type = EffectType.GRID, grid = GridParams(3, 0.1f, 0.9f)).toShaderUniforms()
        assertEquals(ShaderUniforms(MirrorShader.MODE_GRID, count = 3, offsetX = 0.1f, offsetY = 0.9f), grid)
    }

    @Test
    fun radialConvertsDegreesToRadians() {
        val params = RadialParams(segments = 8, rotation = 90f, centerX = 0.3f, centerY = 0.4f, sourceX = 0.6f, sourceY = 0.7f, zoom = 1.5f)
        val uniforms = EffectSettings(type = EffectType.KALEIDOSCOPE, kaleidoscope = params).toShaderUniforms()
        assertEquals(MirrorShader.MODE_KALEIDOSCOPE, uniforms.mode)
        assertEquals(8, uniforms.count)
        assertEquals((Math.PI / 2).toFloat(), uniforms.rotationRadians, 1e-6f)
        assertEquals(0.3f, uniforms.axisX)
        assertEquals(0.4f, uniforms.axisY)
        assertEquals(0.6f, uniforms.sourceX)
        assertEquals(0.7f, uniforms.sourceY)
        assertEquals(1.5f, uniforms.zoom)
        val rotation = EffectSettings(type = EffectType.ROTATION, rotation = params).toShaderUniforms()
        assertEquals(uniforms.copy(mode = MirrorShader.MODE_ROTATION), rotation)
    }

    @Test
    fun tunnelOffMeansZeroLevels() {
        assertEquals(0, EffectSettings().toShaderUniforms().tunnelLevels)
    }

    @Test
    fun tunnelIsAddedToAnyPattern() {
        val tunnel = TunnelParams(enabled = true, levels = 20, scale = 0.6f, rotation = -45f, centerX = 0.3f, centerY = 0.7f)
        EffectType.entries.forEach { type ->
            val withTunnel = EffectSettings(type = type, tunnel = tunnel).toShaderUniforms()
            val without = EffectSettings(type = type).toShaderUniforms()
            assertEquals(type.name, without, withTunnel.copy(tunnelLevels = 0, tunnelScale = 0.75f, tunnelRotationRadians = 0f, tunnelX = 0.5f, tunnelY = 0.5f))
            assertEquals(20, withTunnel.tunnelLevels)
            assertEquals(0.6f, withTunnel.tunnelScale)
            assertEquals((-Math.PI / 4).toFloat(), withTunnel.tunnelRotationRadians, 1e-6f)
            assertEquals(0.3f, withTunnel.tunnelX)
            assertEquals(0.7f, withTunnel.tunnelY)
        }
    }
}
