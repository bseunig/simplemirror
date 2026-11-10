package de.benjaminseunig.simplemirror.collage

import android.os.Bundle

// Speichern im SavedStateHandle, damit Prozess-Tod die Collage nicht verliert.

fun CollageSettings.toBundle(): Bundle = Bundle().apply {
    putStringArrayList("paths", ArrayList(photos.map { it.path }))
    putFloatArray("centerX", photos.map { it.crop.centerX }.toFloatArray())
    putFloatArray("centerY", photos.map { it.crop.centerY }.toFloatArray())
    putFloatArray("zoom", photos.map { it.crop.zoom }.toFloatArray())
    putString("layoutId", layoutId)
    putString("aspect", design.aspect.name)
    putFloat("innerSpacing", design.innerSpacing)
    putFloat("outerMargin", design.outerMargin)
    putFloat("cornerRadius", design.cornerRadius)
    putInt("backgroundColor", design.backgroundColor)
}

fun Bundle.toCollageSettings(): CollageSettings {
    val paths = getStringArrayList("paths").orEmpty()
    val centerX = getFloatArray("centerX") ?: FloatArray(paths.size) { 0.5f }
    val centerY = getFloatArray("centerY") ?: FloatArray(paths.size) { 0.5f }
    val zoom = getFloatArray("zoom") ?: FloatArray(paths.size) { 1f }
    val defaults = CollageDesign()
    return CollageSettings(
        photos = paths.mapIndexed { i, path ->
            CollagePhoto(path, CellCrop(centerX.getOrElse(i) { 0.5f }, centerY.getOrElse(i) { 0.5f }, zoom.getOrElse(i) { 1f }))
        },
        layoutId = getString("layoutId"),
        design = CollageDesign(
            aspect = getString("aspect")?.let { AspectRatio.valueOf(it) } ?: defaults.aspect,
            innerSpacing = getFloat("innerSpacing", defaults.innerSpacing),
            outerMargin = getFloat("outerMargin", defaults.outerMargin),
            cornerRadius = getFloat("cornerRadius", defaults.cornerRadius),
            backgroundColor = getInt("backgroundColor", defaults.backgroundColor),
        ),
    )
}
