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
    fun onlyOriginalHasNoPosition() {
        assertFalse(EffectSettings(type = EffectType.ORIGINAL).hasPosition)
        EffectType.entries.filter { it != EffectType.ORIGINAL }.forEach {
            assertTrue(it.name, EffectSettings(type = it).hasPosition)
        }
    }
}
