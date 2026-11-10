package de.benjaminseunig.simplemirror.image

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

/** Dateiname für den Export, z. B. `SimpleMirror_20261110_084512.jpg`. */
fun exportFileName(prefix: String, time: LocalDateTime): String = "${prefix}_${TIMESTAMP.format(time)}.jpg"

const val EXPORT_PREFIX_MIRROR = "SimpleMirror"
const val EXPORT_PREFIX_COLLAGE = "SimpleMirror_Collage"
