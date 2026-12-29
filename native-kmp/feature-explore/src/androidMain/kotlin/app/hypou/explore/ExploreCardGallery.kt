package app.hypou.explore

/** Selection is a catalog media identity, not the old index when a live row is rehydrated.
 * Duplicate photos retain their occurrence so each slide keeps the seller's own framing. */
internal data class ExploreMediaKey(val video:Boolean,val source:String,val occurrence:Int=0)
internal data class ExploreMediaSlide(val key:ExploreMediaKey,val preview:String?,val frame:ExplorePhotoFrame)
internal object ExploreCardGallery {
    fun slides(ad:ExploreAd):List<ExploreMediaSlide> = buildList {
        val seen=mutableMapOf<String,Int>()
        ad.imageUrls.forEachIndexed {index,url->
            val occurrence=seen.getOrDefault(url,0);seen[url]=occurrence+1
            add(ExploreMediaSlide(ExploreMediaKey(false,url,occurrence),null,ad.photoFrame(index)))
        }
        ad.video?.let{video->add(ExploreMediaSlide(ExploreMediaKey(true,video.source),video.poster,ExplorePhotoFrame()))}
    }
    fun indexOf(slides:List<ExploreMediaSlide>,selected:ExploreMediaKey?):Int =
        if(slides.isEmpty())-1 else slides.indexOfFirst{it.key==selected}.coerceAtLeast(0)
    fun step(slides:List<ExploreMediaSlide>,i:Int,delta:Int):ExploreMediaKey? {
        if(slides.isEmpty())return null
        val base=i.coerceIn(slides.indices)
        return slides[Math.floorMod(base.toLong()+delta.toLong(),slides.size.toLong()).toInt()].key
    }
    fun position(slides:List<ExploreMediaSlide>,i:Int):String {
        val s=slides.getOrNull(i) ?: return ""
        return (if(s.key.video)"Vídeo" else "Foto") + " "+(i+1)+" de "+slides.size
    }
}
