package de.benjaminseunig.simplemirror.image

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ExportFileTest {

    private val time = LocalDateTime.of(2026, 11, 10, 8, 5, 9)

    @Test
    fun mirrorFileNameMatchesSpec() {
        assertEquals("SimpleMirror_20261110_080509.jpg", exportFileName(EXPORT_PREFIX_MIRROR, time))
    }

    @Test
    fun collageFileNameMatchesSpec() {
        assertEquals("SimpleMirror_Collage_20261110_080509.jpg", exportFileName(EXPORT_PREFIX_COLLAGE, time))
    }

    @Test
    fun hoursUse24HourClock() {
        assertEquals("SimpleMirror_20261110_235959.jpg", exportFileName(EXPORT_PREFIX_MIRROR, time.withHour(23).withMinute(59).withSecond(59)))
    }
}
