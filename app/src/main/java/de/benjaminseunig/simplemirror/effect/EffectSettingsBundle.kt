package de.benjaminseunig.simplemirror.effect

import android.os.Bundle

// Speichern im SavedStateHandle, damit Prozess-Tod die Parameter nicht verliert.

fun EffectSettings.toBundle(): Bundle = Bundle().apply {
    putString("type", type.name)
    putFloat("h.position", mirrorH.position)
    putString("h.template", mirrorH.template.name)
    putFloat("v.position", mirrorV.position)
    putString("v.template", mirrorV.template.name)
    putFloat("quad.centerX", quad.centerX)
    putFloat("quad.centerY", quad.centerY)
    putString("quad.templateX", quad.templateX.name)
    putString("quad.templateY", quad.templateY.name)
}

fun Bundle.toEffectSettings(): EffectSettings {
    val defaults = EffectSettings()
    fun side(key: String, default: Side) = getString(key)?.let { Side.valueOf(it) } ?: default
    return EffectSettings(
        type = getString("type")?.let { EffectType.valueOf(it) } ?: defaults.type,
        mirrorH = AxisParams(
            template = side("h.template", defaults.mirrorH.template),
        ).withPosition(getFloat("h.position", defaults.mirrorH.position)),
        mirrorV = AxisParams(
            template = side("v.template", defaults.mirrorV.template),
        ).withPosition(getFloat("v.position", defaults.mirrorV.position)),
        quad = QuadParams(
            templateX = side("quad.templateX", defaults.quad.templateX),
            templateY = side("quad.templateY", defaults.quad.templateY),
        ).withCenter(
            x = getFloat("quad.centerX", defaults.quad.centerX),
            y = getFloat("quad.centerY", defaults.quad.centerY),
        ),
    )
}
