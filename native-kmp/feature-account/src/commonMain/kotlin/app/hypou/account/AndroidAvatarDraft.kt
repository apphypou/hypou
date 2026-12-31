package app.hypou.account

/** Dedicated Android first-party avatar capability. The configured account
 * adapter owns the trusted project origin. No arbitrary URL/path input. */
interface AndroidAvatarUploadWire {
    fun expectedAndroidAvatarUrl(owner:String,id:String):String
    suspend fun uploadAndroidAvatar(owner:String,id:String,jpeg:ByteArray,bearer:String):String
}

/** Fresh, bounded metadata-free JPEG from platform re-encoding only. The
 * selection token, not the image bytes, may be retained by a write hold.
 * Draft ownership remains on Main; the service takes an owned copy before
 * suspending, and always wipes its copy. */
internal class AndroidAvatarDraft private constructor(val objectId:String,private val jpeg:ByteArray){
    val selection=Any()
    private var live=true
    fun copyPayload():ByteArray?=if(live)jpeg.copyOf() else null
    fun destroy(){if(live){live=false;jpeg.fill(0)}}
    companion object {
        fun fromReencodedJpeg(objectId:String,encoded:ByteArray):AndroidAvatarDraft?{
            if(!userID.matches(objectId) || objectId!=objectId.lowercase())return null
            val jpeg=stripAndroidAvatarMetadata(encoded) ?:return null
            return AndroidAvatarDraft(objectId,jpeg)
        }
    }
}

/** Remove every APPn and COM segment from the platform-produced baseline
 * JPEG. Validate one bounded frame and one scan, no trailing data. Never
 * treat arbitrary original user bytes as this re-encoded draft. */
internal fun stripAndroidAvatarMetadata(raw:ByteArray):ByteArray? {
    if(raw.size !in 16..3*1024*1024 || raw[0].toInt() and 255!=0xff || raw[1].toInt() and 255!=0xd8)return null
    fun oct(i:Int)=raw[i].toInt() and 255
    fun u16(i:Int)=(oct(i) shl 8) or oct(i+1)
    val out=ByteArray(raw.size);out[0]=raw[0];out[1]=raw[1]
    var src=2;var dest=2;var frame=false;var scan=false
    try{
        while(src<raw.size){
            val start=src
            if(oct(src++)!=0xff)return null
            while(src<raw.size && oct(src)==0xff)src++
            if(src>=raw.size)return null
            val marker=oct(src++)
            if(marker !in setOf(0xc0,0xc4,0xdb,0xdd,0xda,0xfe) && marker !in 0xe0..0xef)return null
            if(src+2>raw.size)return null
            val size=u16(src)
            if(size<2 || src+size>raw.size)return null
            val end=src+size
            if(marker==0xc0){
                if(frame || size<11 || oct(src+2)!=8)return null
                val h=u16(src+3);val w=u16(src+5)
                val components=oct(src+7)
                if(w !in 1..1280 || h !in 1..1280 || components !in listOf(1,3) || size!=8+components*3)return null
                frame=true
            }else if(marker in 0xc0..0xcf && marker!=0xc4)return null // no progressive/arithmetic/multiple frames
            if(marker !in 0xe0..0xef && marker!=0xfe){
                raw.copyInto(out,dest,start,end);dest+=end-start
            }
            src=end
            if(marker==0xda){
                if(!frame || scan)return null
                scan=true
                val entropyStart=src
                while(src<raw.size){
                    if(oct(src++)!=0xff)continue
                    while(src<raw.size && oct(src)==0xff)src++
                    if(src>=raw.size)return null
                    when(oct(src++)){
                        0x00,in 0xd0..0xd7->Unit
                        0xd9->{
                            if(src!=raw.size || src-entropyStart<=2)return null
                            raw.copyInto(out,dest,entropyStart,src);dest+=src-entropyStart
                            return out.copyOf(dest)
                        }
                        else->return null
                    }
                }
                return null
            }
        }
        return null
    }finally{out.fill(0)}
}
