package app.hypou.explore

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.InputStream
import java.net.URI

internal interface ExploreImageResponse:Closeable {
    val status:Int
    val locations:List<String>
    val length:Long
    fun stream():InputStream?
}

/** No I/O until a validated URL is handed to the injected read-only transport. No token persistence.
 * Initial origin is already restricted by ExploreReadPort. The one new hop must never broaden it. */
internal object ExplorePublicImageFetch {
    private const val ceiling=1_500_000
    private const val uuid="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    private val edge=Regex("/functions/v1/item-media/(item-images/$uuid/$uuid/[A-Za-z0-9_-]+\\.[A-Za-z0-9]+)")
    private val opaque=Regex("token=[A-Za-z0-9._~-]{1,8192}")
    private val variants=setOf("variant=full","variant=medium","variant=thumb","variant=blur")
    private fun https(value:String):URI? {
        if(value.length !in 1..12000 || value.any { it.code<33 || it.code>126 })return null
        return runCatching{URI(value)}.getOrNull()?.takeIf{
            it.scheme.equals("https",true) && !it.host.isNullOrBlank() && it.rawUserInfo==null && it.rawFragment==null &&
                (it.port==-1 || it.port in 1..65535)
        }
    }
    private fun port(u:URI)=if(u.port==-1)443 else u.port
    private fun signed(from:URI,locations:List<String>):URI? {
        val path=edge.matchEntire(from.rawPath)?.groupValues?.get(1) ?: return null
        val transformed=from.rawQuery?.let{if(it !in variants)return null else true} ?: false
        val target=locations.singleOrNull()?.let(::https) ?: return null
        if(!from.host.equals(target.host,true) || port(from)!=port(target))return null
        val kind=if(transformed)"render/image" else "object"
        if(target.rawPath!="/storage/v1/$kind/sign/$path" || !opaque.matches(target.rawQuery ?: ""))return null
        return target
    }
    private fun bytes(r:ExploreImageResponse,active:()->Unit):ByteArray? {
        if(r.status!=200 || r.length>ceiling)return null
        active()
        val input=r.stream() ?: return null
        return input.use{
            active()
            val result=ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true) {
                active();val n=input.read(buffer);active()
                if(n<0)break
                if(n==0 || result.size()+n>ceiling)return null
                result.write(buffer,0,n)
            }
            result.toByteArray().takeIf{it.isNotEmpty()}
        }
    }
    fun read(source:String, get:(URI)->ExploreImageResponse,active:()->Unit={}):ByteArray? {
        val first=https(source) ?: return null
        active()
        val target=get(first).use{r->
            active()
            if(r.status!=302)return bytes(r,active)
            signed(first,r.locations)
        } ?: return null
        active()
        return get(target).use{r->active();bytes(r,active)}
    }
}
