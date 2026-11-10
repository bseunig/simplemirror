package de.benjaminseunig.simplemirror.collage

/** Ein Foto der Collage: Datei im App-Cache und sein Ausschnitt. Foto i liegt in Zelle i. */
data class CollagePhoto(val path: String, val crop: CellCrop = CellCrop())

data class CollageSettings(
    val photos: List<CollagePhoto> = emptyList(),
    val layoutId: String? = null,
    val design: CollageDesign = CollageDesign(),
) {
    /** Das gewählte Layout, falls es zur Fotozahl passt, sonst das erste passende (SPEC 4.7). */
    val layout: CollageLayout?
        get() = LayoutCatalog.byId(layoutId ?: "")?.takeIf { it.photoCount == photos.size }
            ?: LayoutCatalog.forPhotoCount(photos.size).firstOrNull()

    fun withPhotos(paths: List<String>) = copy(photos = paths.map { CollagePhoto(it) })

    fun withLayout(id: String) = copy(layoutId = id)

    fun withCrop(index: Int, crop: CellCrop) =
        copy(photos = photos.mapIndexed { i, photo -> if (i == index) photo.copy(crop = crop) else photo })
}
