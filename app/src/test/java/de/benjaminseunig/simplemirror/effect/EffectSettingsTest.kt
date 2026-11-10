package de.benjaminseunig.simplemirror.effect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectSettingsTest {

    @Test
    fun defaultsMatchSpec() {
        val settings = EffectSettings()
        assertEquals(0.5f, settings.mirrorH.position)
        assertEquals(Side.START, settings.mirrorH.template)
        assertEquals(0.5f, settings.mirrorV.position)
        assertEquals(Side.START, settings.mirrorV.template)
        assertEquals(QuadParams(0.5f, 0.5f, Side.START, Side.START), settings.quad)
    }

    @Test
    fun positionIsClampedToAllowedRange() {
        assertEquals(0.1f, AxisParams().withPosition(-3f).position)
        assertEquals(0.9f, AxisParams().withPosition(0.95f).position)
        assertEquals(0.3f, AxisParams().withPosition(0.3f).position)
        val quad = QuadParams().withCenter(x = 0f, y = 1f)
        assertEquals(0.1f, quad.centerX)
        assertEquals(0.9f, quad.centerY)
    }

    @Test
    fun dragPositionUsesTheMatchingCoordinate() {
        val base = EffectSettings()
        assertEquals(0.2f, base.copy(type = EffectType.MIRROR_H).withPosition(0.2f, 0.7f).mirrorH.position)
        assertEquals(0.7f, base.copy(type = EffectType.MIRROR_V).withPosition(0.2f, 0.7f).mirrorV.position)
        val quad = base.copy(type = EffectType.MIRROR_QUAD).withPosition(0.2f, 0.7f).quad
        assertEquals(0.2f, quad.centerX)
        assertEquals(0.7f, quad.centerY)
        val original = base.copy(type = EffectType.ORIGINAL)
        assertEquals(original, original.withPosition(0.2f, 0.7f))
    }

    @Test
    fun sliderUpdatesOnlyTheGivenCoordinate() {
        val quad = EffectSettings(type = EffectType.MIRROR_QUAD).withPosition(x = 0.3f, y = null).quad
        assertEquals(0.3f, quad.centerX)
        assertEquals(0.5f, quad.centerY)
        val h = EffectSettings(type = EffectType.MIRROR_H)
        assertEquals(h, h.withPosition(x = null, y = 0.2f))
    }

    @Test
    fun templateUsesTheMatchingAxis() {
        val h = EffectSettings(type = EffectType.MIRROR_H).withTemplate(Side.END, Side.END)
        assertEquals(Side.END, h.mirrorH.template)
        assertEquals(Side.START, h.mirrorV.template)
        val quad = EffectSettings(type = EffectType.MIRROR_QUAD).withTemplate(x = null, y = Side.END).quad
        assertEquals(Side.START, quad.templateX)
        assertEquals(Side.END, quad.templateY)
    }

    @Test
    fun parametersSurviveSwitchingEffects() {
        val edited = EffectSettings(type = EffectType.MIRROR_H).withPosition(0.3f, 0f)
        val back = edited.copy(type = EffectType.MIRROR_V).copy(type = EffectType.MIRROR_H)
        assertEquals(0.3f, back.mirrorH.position)
    }

    @Test
    fun resetOnlyAffectsCurrentEffect() {
        val edited = EffectSettings(
            type = EffectType.MIRROR_V,
            mirrorH = AxisParams(0.3f, Side.END),
            mirrorV = AxisParams(0.7f, Side.END),
        )
        val reset = edited.resetCurrent()
        assertEquals(AxisParams(), reset.mirrorV)
        assertEquals(AxisParams(0.3f, Side.END), reset.mirrorH)
        assertEquals(EffectType.MIRROR_V, reset.type)
    }

    @Test
    fun onlyAxisAndCenterEffectsAreDraggable() {
        val draggable = EffectType.entries.filter { EffectSettings(type = it).hasPosition }
        assertEquals(
            listOf(
                EffectType.MIRROR_H, EffectType.MIRROR_V, EffectType.MIRROR_QUAD,
                EffectType.KALEIDOSCOPE, EffectType.ROTATION,
            ),
            draggable,
        )
    }

    @Test
    fun newEffectDefaultsMatchSpec() {
        val settings = EffectSettings()
        assertEquals(StripesParams(count = 3, offset = 0.5f), settings.stripesH)
        assertEquals(StripesParams(count = 3, offset = 0.5f), settings.stripesV)
        assertEquals(2, settings.grid.count)
        with(settings.kaleidoscope) {
            assertEquals(6, segments)
            assertEquals(0f, rotation)
            assertEquals(1f, zoom)
            assertEquals(0.5f, centerX)
            assertEquals(0.5f, sourceY)
        }
        assertEquals(settings.kaleidoscope, settings.rotation)
    }

    @Test
    fun countsAreClampedToSpecRanges() {
        assertEquals(2, StripesParams().with(Param.COUNT, 1f).count)
        assertEquals(6, StripesParams().with(Param.COUNT, 9f).count)
        assertEquals(4, GridParams().with(Param.COUNT, 5f).count)
        assertEquals(3, RadialParams().with(Param.COUNT, 2f).segments)
        assertEquals(16, RadialParams().with(Param.COUNT, 30f).segments)
        assertEquals(12, RadialParams().with(Param.COUNT, 11.6f).segments)
    }

    @Test
    fun radialValuesAreClamped() {
        val radial = RadialParams()
            .with(Param.ZOOM, 5f)
            .with(Param.ROTATION, -10f)
            .with(Param.SOURCE_X, 1.5f)
            .withCenter(x = -1f, y = 0.25f)
        assertEquals(2f, radial.zoom)
        assertEquals(0f, radial.rotation)
        assertEquals(1f, radial.sourceX)
        assertEquals(0f, radial.centerX)
        assertEquals(0.25f, radial.centerY)
        assertEquals(0.5f, RadialParams().with(Param.ZOOM, 0.1f).zoom)
    }

    @Test
    fun paramsGoToTheSelectedEffectOnly() {
        val settings = EffectSettings(type = EffectType.STRIPES_V).withParam(Param.COUNT, 5f)
        assertEquals(5, settings.stripesV.count)
        assertEquals(3, settings.stripesH.count)
        val kaleidoscope = EffectSettings(type = EffectType.KALEIDOSCOPE).withParam(Param.COUNT, 12f)
        assertEquals(12, kaleidoscope.kaleidoscope.segments)
        assertEquals(6, kaleidoscope.rotation.segments)
    }

    @Test
    fun irrelevantParamsAreIgnored() {
        assertEquals(StripesParams(), StripesParams().with(Param.ZOOM, 2f))
        assertEquals(GridParams(), GridParams().with(Param.OFFSET, 0.1f))
        val mirror = EffectSettings(type = EffectType.MIRROR_H)
        assertEquals(mirror, mirror.withParam(Param.COUNT, 4f))
    }

    @Test
    fun resetWorksForEveryEffect() {
        EffectType.entries.forEach { type ->
            val edited = EffectSettings(type = type)
                .withPosition(0.2f, 0.3f)
                .withParam(Param.COUNT, 4f)
                .withParam(Param.ZOOM, 1.5f)
                .withTemplate(Side.END, Side.END)
            assertEquals(type.name, EffectSettings(type = type), edited.resetCurrent())
        }
    }

    @Test
    fun tunnelDefaultsMatchSpec() {
        val expected = TunnelParams(enabled = false, levels = 6, scale = 0.75f, rotation = 0f, centerX = 0.5f, centerY = 0.5f)
        assertEquals(expected, EffectSettings().tunnel)
    }

    @Test
    fun tunnelValuesAreClamped() {
        val tunnel = TunnelParams()
            .with(TunnelParam.LEVELS, 25f)
            .with(TunnelParam.SCALE, 0.2f)
            .with(TunnelParam.ROTATION, -90f)
            .with(TunnelParam.CENTER_X, 2f)
        assertEquals(20, tunnel.levels)
        assertEquals(0.5f, tunnel.scale)
        assertEquals(-45f, tunnel.rotation)
        assertEquals(1f, tunnel.centerX)
        assertEquals(1, TunnelParams().with(TunnelParam.LEVELS, 0f).levels)
        assertEquals(0.95f, TunnelParams().with(TunnelParam.SCALE, 1f).scale)
    }

    @Test
    fun tunnelIsSharedAcrossEffects() {
        val settings = EffectSettings(type = EffectType.GRID)
            .withTunnelEnabled(true)
            .withTunnel(TunnelParam.LEVELS, 12f)
            .copy(type = EffectType.KALEIDOSCOPE)
        assertTrue(settings.tunnel.enabled)
        assertEquals(12, settings.tunnel.levels)
    }

    @Test
    fun resetAlsoResetsTunnel() {
        val settings = EffectSettings(type = EffectType.KALEIDOSCOPE)
            .withParam(Param.COUNT, 12f)
            .withTunnelEnabled(true)
            .withTunnel(TunnelParam.SCALE, 0.6f)
            .resetCurrent()
        assertEquals(TunnelParams(), settings.tunnel)
        assertEquals(RadialParams(), settings.kaleidoscope)
    }

    @Test
    fun dragMovesPatternPositionOrTunnelCenter() {
        val kaleidoscope = EffectSettings(type = EffectType.KALEIDOSCOPE).withTunnelEnabled(true).withDragPosition(0.2f, 0.3f)
        assertEquals(0.2f, kaleidoscope.kaleidoscope.centerX)
        assertEquals(0.5f, kaleidoscope.tunnel.centerX)

        val grid = EffectSettings(type = EffectType.GRID).withTunnelEnabled(true).withDragPosition(0.2f, 0.3f)
        assertEquals(0.2f, grid.tunnel.centerX)
        assertEquals(0.3f, grid.tunnel.centerY)

        val gridWithoutTunnel = EffectSettings(type = EffectType.GRID)
        assertFalse(gridWithoutTunnel.isDraggable)
        assertEquals(gridWithoutTunnel, gridWithoutTunnel.withDragPosition(0.2f, 0.3f))
    }
}
