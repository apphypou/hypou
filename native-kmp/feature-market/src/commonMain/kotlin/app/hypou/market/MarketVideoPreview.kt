package app.hypou.market

/** Private, display-only, short-lived. Never persist or log the result. */
interface MarketVideoPreviewSource {
    @Throws(Exception::class) suspend fun videoPreview(itemId:String):String?
}
internal fun validVideoPath(owner:String,path:String,item:String?=null):Boolean {
    val parts=path.split('/')
    if(parts.size!=3 || parts[0]!=owner || item!=null && parts[1]!=item)return false
    if(runCatching{MarketRules.uuid(parts[1])}.getOrNull()!=parts[1])return false
    val name=parts[2].split('.')
    return name.size==2 && name[1] in setOf("mp4","mov","webm","m4v") && runCatching{MarketRules.uuid(name[0])}.getOrNull()==name[0]
}
