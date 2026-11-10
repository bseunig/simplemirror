package de.benjaminseunig.simplemirror.collage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CollageSettingsTest {

    private fun paths(n: Int) = (1..n).map { "/cache/collage/photo_$it" }

    @Test
    fun newSelectionStartsWithFirstMatchingLayout() {
        val settings = CollageSettings().withPhotos(paths(5))
        assertEquals("5_rows_2_3", settings.layout?.id)
        assertEquals(List(5) { CellCrop() }, settings.photos.map { it.crop })
    }

    @Test
    fun chosenLayoutIsUsedWhenItFits() {
        val settings = CollageSettings().withPhotos(paths(3)).withLayout("3_big_top")
        assertEquals("3_big_top", settings.layout?.id)
    }

    @Test
    fun layoutFallsBackToFirstMatchingWhenPhotoCountChanges() {
        // SPEC 4.7: Passt das aktuelle Layout nach „Fotos ändern“ nicht mehr, wird das erste passende gewählt.
        val settings = CollageSettings().withPhotos(paths(3)).withLayout("3_big_top").withPhotos(paths(4))
        assertEquals("4_grid", settings.layout?.id)
    }

    @Test
    fun unknownLayoutIdFallsBack() {
        assertEquals("2_side_by_side", CollageSettings().withPhotos(paths(2)).withLayout("gibt_es_nicht").layout?.id)
    }

    @Test
    fun noLayoutWithoutEnoughPhotos() {
        assertNull(CollageSettings().layout)
        assertNull(CollageSettings().withPhotos(paths(1)).layout)
    }

    @Test
    fun cropBelongsToOnePhotoOnly() {
        val crop = CellCrop(0.2f, 0.7f, 2f)
        val settings = CollageSettings().withPhotos(paths(3)).withCrop(1, crop)
        assertEquals(listOf(CellCrop(), crop, CellCrop()), settings.photos.map { it.crop })
    }
}
