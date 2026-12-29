package app.hypou.explore

internal const val SELLER_CATALOG_PAGE_SIZE=20
data class ExploreSellerCatalogItem(val id:String,val sellerId:String,val name:String,val category:String,val location:String,val cents:Long)
data class ExploreSellerCatalogCursor(val createdAt:String,val id:String,val count:Int)
data class ExploreSellerCatalogPage(val rows:List<ExploreSellerCatalogItem>,val next:ExploreSellerCatalogCursor?,val truncated:Boolean=false)
/** Optional, authenticated read-only surface; the guest and demonstration ports need not implement it. */
interface ExploreSellerCatalogPort {
    fun supportsSellerCatalog(sellerId:String):Boolean
    fun sellerCatalog(sellerId:String,cursor:ExploreSellerCatalogCursor?,success:(ExploreSellerCatalogPage)->Unit,failure:()->Unit)
}
