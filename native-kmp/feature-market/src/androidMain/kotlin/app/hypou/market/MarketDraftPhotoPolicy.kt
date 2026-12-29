package app.hypou.market

/** Create uses sequential upload positions. Existing-row ordering in the shared repository is
 * read-only; an edit must not pretend to have changed the stored cover. */
internal fun makeDraftCover(photos:List<MarketPhoto>,id:String,editing:Boolean):List<MarketPhoto> {
    require(!editing && photos.none{it.existing}){"A capa de anúncio existente não pode ser reordenada nesta versão."}
    val first=photos.single{it.id==id}
    return listOf(first)+photos.filterNot{it.id==id}
}

/** Linear 2D EXIF transform. Android creates the bounding bitmap after mapping its corners. */
internal fun exifTransform(value:Int):FloatArray = when(value) {
    2 -> floatArrayOf(-1f,0f,0f, 0f,1f,0f, 0f,0f,1f)
    3 -> floatArrayOf(-1f,0f,0f, 0f,-1f,0f, 0f,0f,1f)
    4 -> floatArrayOf(1f,0f,0f, 0f,-1f,0f, 0f,0f,1f)
    5 -> floatArrayOf(0f,1f,0f, 1f,0f,0f, 0f,0f,1f)
    6 -> floatArrayOf(0f,-1f,0f, 1f,0f,0f, 0f,0f,1f)
    7 -> floatArrayOf(0f,-1f,0f, -1f,0f,0f, 0f,0f,1f)
    8 -> floatArrayOf(0f,1f,0f, -1f,0f,0f, 0f,0f,1f)
    else -> floatArrayOf(1f,0f,0f, 0f,1f,0f, 0f,0f,1f)
}
