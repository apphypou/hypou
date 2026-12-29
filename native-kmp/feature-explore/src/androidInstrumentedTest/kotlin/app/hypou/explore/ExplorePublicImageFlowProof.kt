package app.hypou.explore

import java.io.ByteArrayInputStream
import java.io.InputStream

/** Offline fixture transport: no DNS, HTTP, signing, secrets or project data. */
internal object ExplorePublicImageFlowProof {
    val picture=java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAABCAIAAAB7QOjdAAAAD0lEQVR4nGNgqPj1NYoBAAnaAsKnfa9/AAAAAElFTkSuQmCC")
    private const val base="https://media.example.test"
    private const val item="item-images/10000000-0000-0000-0000-000000000001/20000000-0000-0000-0000-000000000002/front-2.png"
    private const val initial="$base/functions/v1/item-media/$item"
    private const val original="$base/storage/v1/object/sign/$item?token=synthetic.only"
    private const val rendered="$base/storage/v1/render/image/sign/$item?token=synthetic.only"
    private class R(override val status:Int,override val locations:List<String> = emptyList(),val data:ByteArray=picture,
                    override val length:Long=data.size.toLong()):ExploreImageResponse {
        var closed=false;var streams=0
        override fun close(){check(!closed);closed=true}
        override fun stream():InputStream {check(!closed);streams++;return ByteArrayInputStream(data)}
    }
    private fun read(source:String,spec:List<Pair<String,R>>):ByteArray? {
        val rest=spec.toMutableList()
        val result=ExplorePublicImageFetch.read(source,{url->
            val (expected,r)=rest.removeAt(0);check(url.toASCIIString()==expected)
            check(spec.takeWhile{it.second!==r}.all{it.second.closed})
            r
        })
        check(rest.isEmpty() && spec.all{it.second.closed})
        return result
    }
    fun success():ByteArray {
        val redirect=R(302,listOf(original));val image=R(200)
        val bytes=read(initial,listOf(initial to redirect,original to image))!!
        check(bytes.contentEquals(picture)&& redirect.streams==0 && image.streams==1)
        for(v in listOf("thumb","medium","full","blur")){
            val from="$initial?variant=$v"
            check(read(from,listOf(from to R(302,listOf(rendered)),rendered to R(200)))!!.contentEquals(picture))
        }
        check(read(initial,listOf(initial to R(200)))!!.contentEquals(picture))
        return bytes
    }
    fun boundaries() {
        // Policy cases are all synthetic input-shape checks: no external URL is requested.
        for(target in listOf(original.replace("media.","cdn."),original.replace("https:","http:"),
            original.replace("media.example.test","media.example.test:444"),original+"#fragment",
            original.replace("media.example.test","name@media.example.test"),original.replace("front-2","front-3"),
            original.replace("item-images/","item-videos/"),original.replace("/object/sign/","/object/public/"),
            original.replace("token=synthetic.only","token="),original+"&x=1",rendered,"/storage/v1/object/sign/$item?token=synthetic.only")){
            val r=R(302,listOf(target));check(read(initial,listOf(initial to r))==null&&r.streams==0)
        }
        for(from in listOf("$initial?variant=unknown","$initial?variant=thumb&variant=full",initial.replace("/functions/v1/item-media/","/other/"))){
            check(read(from,listOf(from to R(302,listOf(original))))==null)
        }
        val vr="$initial?variant=thumb";check(read(vr,listOf(vr to R(302,listOf(original))))==null)
        check(read(initial,listOf(initial to R(302,listOf(original,original))))==null)
        check(read(initial,listOf(initial to R(307,listOf(original))))==null)
        val repeated=R(302,listOf(original));check(read(initial,listOf(initial to R(302,listOf(original)),original to repeated))==null && repeated.streams==0)
        check(read(initial,listOf(initial to R(404)))==null)
        val large=R(200,length=1_500_001);check(read(initial,listOf(initial to large))==null&&large.streams==0)
        check(read(initial,listOf(initial to R(200,data=ByteArray(1_500_001),length=-1)))==null)
        check(read(initial,listOf(initial to R(200,data=ByteArray(0))))==null)
    }
}
