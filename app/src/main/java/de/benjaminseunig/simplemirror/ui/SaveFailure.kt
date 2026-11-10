package de.benjaminseunig.simplemirror.ui

import android.system.ErrnoException
import android.system.OsConstants
import de.benjaminseunig.simplemirror.render.ExportRenderException

/** Kurze Ursache für die Snackbar, wenn Speichern fehlschlägt (SPEC 9). */
enum class SaveFailure { NO_SPACE, RENDER, OTHER }

fun Throwable.toSaveFailure(): SaveFailure {
    val noSpace = generateSequence(this) { it.cause }.any {
        (it as? ErrnoException)?.errno == OsConstants.ENOSPC || it.message?.contains("ENOSPC") == true
    }
    return when {
        noSpace -> SaveFailure.NO_SPACE
        this is ExportRenderException || this is OutOfMemoryError -> SaveFailure.RENDER
        else -> SaveFailure.OTHER
    }
}
