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

    @Test
    fun swapExchangesPhotosWithTheirCrops() {
        val crop = CellCrop(0.3f, 0.4f, 2f)
        val settings = CollageSettings().withPhotos(paths(3)).withCrop(0, crop).swapped(0, 2)
        assertEquals(listOf("/cache/collage/photo_3", "/cache/collage/photo_2", "/cache/collage/photo_1"), settings.photos.map { it.path })
        assertEquals(crop, settings.photos[2].crop)
        assertEquals(CellCrop(), settings.photos[0].crop)
    }

    @Test
    fun invalidSwapChangesNothing() {
        val settings = CollageSettings().withPhotos(paths(3))
        assertEquals(settings, settings.swapped(1, 1))
        assertEquals(settings, settings.swapped(0, 5))
    }

    @Test
    fun replaceResetsTheCropOfThatCellOnly() {
        val settings = CollageSettings().withPhotos(paths(2))
            .withCrop(0, CellCrop(zoom = 3f))
            .withCrop(1, CellCrop(zoom = 2f))
            .replaced(0, "/cache/collage/neu")
        assertEquals(CollagePhoto("/cache/collage/neu"), settings.photos[0])
        assertEquals(2f, settings.photos[1].crop.zoom)
    }

    @Test
    fun designIsClampedToSpecRanges() {
        val settings = CollageSettings().withDesign { it.copy(innerSpacing = 0.5f, outerMargin = -1f, cornerRadius = 0.3f) }
        assertEquals(0.10f, settings.design.innerSpacing)
        assertEquals(0f, settings.design.outerMargin)
        assertEquals(0.15f, settings.design.cornerRadius)
    }

    @Test
    fun changingPhotosKeepsDesignAndFittingLayout() {
        val design = CollageDesign(aspect = AspectRatio.R4_5, cornerRadius = 0.05f)
        val settings = CollageSettings(design = design).withPhotos(paths(3)).withLayout("3_big_top")
        val sameCount = settings.withPhotos(paths(3).reversed())
        assertEquals("3_big_top", sameCount.layout?.id)
        assertEquals(design, sameCount.design)
        assertEquals("5_rows_2_3", settings.withPhotos(paths(5)).layout?.id)
    }
}
