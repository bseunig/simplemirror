package de.benjaminseunig.simplemirror.effect

import android.os.Bundle

// Speichern im SavedStateHandle, damit Prozess-Tod die Parameter nicht verliert.

fun EffectSettings.toBundle(): Bundle = Bundle().apply {
    putString("type", type.name)
    putBundle("mirrorH", mirrorH.toBundle())
    putBundle("mirrorV", mirrorV.toBundle())
    putBundle("quad", quad.toBundle())
    putBundle("stripesH", stripesH.toBundle())
    putBundle("stripesV", stripesV.toBundle())
    putBundle("grid", grid.toBundle())
    putBundle("kaleidoscope", kaleidoscope.toBundle())
    putBundle("rotation", rotation.toBundle())
    putBundle("tunnel", tunnel.toBundle())
}

fun Bundle.toEffectSettings(): EffectSettings {
    val defaults = EffectSettings()
    return EffectSettings(
        type = getString("type")?.let { EffectType.valueOf(it) } ?: defaults.type,
        mirrorH = getBundle("mirrorH")?.toAxisParams() ?: defaults.mirrorH,
        mirrorV = getBundle("mirrorV")?.toAxisParams() ?: defaults.mirrorV,
        quad = getBundle("quad")?.toQuadParams() ?: defaults.quad,
        stripesH = getBundle("stripesH")?.toStripesParams() ?: defaults.stripesH,
        stripesV = getBundle("stripesV")?.toStripesParams() ?: defaults.stripesV,
        grid = getBundle("grid")?.toGridParams() ?: defaults.grid,
        kaleidoscope = getBundle("kaleidoscope")?.toRadialParams() ?: defaults.kaleidoscope,
        rotation = getBundle("rotation")?.toRadialParams() ?: defaults.rotation,
        tunnel = getBundle("tunnel")?.toTunnelParams() ?: defaults.tunnel,
    )
}

private fun Bundle.side(key: String) = getString(key)?.let { Side.valueOf(it) } ?: Side.START

private fun AxisParams.toBundle() = Bundle().apply {
    putFloat("position", position)
    putString("template", template.name)
}

private fun Bundle.toAxisParams() = AxisParams(template = side("template")).withPosition(getFloat("position", POSITION_DEFAULT))

private fun QuadParams.toBundle() = Bundle().apply {
    putFloat("centerX", centerX)
    putFloat("centerY", centerY)
    putString("templateX", templateX.name)
    putString("templateY", templateY.name)
}

private fun Bundle.toQuadParams() = QuadParams(templateX = side("templateX"), templateY = side("templateY"))
    .withCenter(getFloat("centerX", POSITION_DEFAULT), getFloat("centerY", POSITION_DEFAULT))

private fun StripesParams.toBundle() = Bundle().apply {
    putInt("count", count)
    putFloat("offset", offset)
}

private fun Bundle.toStripesParams() = StripesParams(getInt("count"), getFloat("offset")).normalized()

private fun GridParams.toBundle() = Bundle().apply {
    putInt("count", count)
    putFloat("offsetX", offsetX)
    putFloat("offsetY", offsetY)
}

private fun Bundle.toGridParams() = GridParams(getInt("count"), getFloat("offsetX"), getFloat("offsetY")).normalized()

private fun RadialParams.toBundle() = Bundle().apply {
    putInt("segments", segments)
    putFloat("rotation", rotation)
    putFloat("centerX", centerX)
    putFloat("centerY", centerY)
    putFloat("sourceX", sourceX)
    putFloat("sourceY", sourceY)
    putFloat("zoom", zoom)
}

private fun Bundle.toRadialParams() = RadialParams(
    segments = getInt("segments"),
    rotation = getFloat("rotation"),
    centerX = getFloat("centerX"),
    centerY = getFloat("centerY"),
    sourceX = getFloat("sourceX"),
    sourceY = getFloat("sourceY"),
    zoom = getFloat("zoom"),
).normalized()

private fun TunnelParams.toBundle() = Bundle().apply {
    putBoolean("enabled", enabled)
    putInt("levels", levels)
    putFloat("scale", scale)
    putFloat("rotation", rotation)
    putFloat("centerX", centerX)
    putFloat("centerY", centerY)
}

private fun Bundle.toTunnelParams() = TunnelParams(
    enabled = getBoolean("enabled"),
    levels = getInt("levels"),
    scale = getFloat("scale"),
    rotation = getFloat("rotation"),
    centerX = getFloat("centerX"),
    centerY = getFloat("centerY"),
).normalized()
