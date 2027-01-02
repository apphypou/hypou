package app.hypou.comms

import java.io.ByteArrayInputStream

/** Synthetic byte fixtures only. Executed in the collector before querying
 * ActivityExitInfo, never accesses Android/provider data. */
internal object NativeTombstoneProjectionModel {
    private const val P=462;private const val U=10462;private const val T=467
    private const val STAMP=1_700_000_000_000L
    private const val READY=STAMP-1000;private const val EXIT=STAMP+1000
    private const val TS="2023-11-14 22:13:20.000000000+0000"
    private val pkg="app.hypou.comms.kmp.test".toByteArray()
    private val art="/apex/com.android.art/lib64/libart.so".toByteArray()
    private val libc="/apex/com.android.runtime/lib64/bionic/libc.so".toByteArray()
    private val hwui="/system/lib64/libhwui.so".toByteArray()
    private fun v(n:Int):ByteArray {
        require(n>=0);var x=n;val out=mutableListOf<Byte>()
        while(x>127){out+=(x and 127 or 128).toByte();x=x ushr 7};out+=x.toByte();return out.toByteArray()
    }
    private fun i(k:Int,n:Int)=v(k shl 3)+v(n)
    private fun b(k:Int,x:ByteArray)=v((k shl 3) or 2)+v(x.size)+x
    private fun text(k:Int,x:String)=b(k,x.toByteArray(Charsets.US_ASCII))
    private fun frame(path:ByteArray)=b(4,b(6,path))
    private fun entry(key:Int,value:ByteArray)=b(16,i(1,key)+b(2,value))
    private val prefix get()=i(1,3)+text(4,TS)+i(5,P)+i(6,T)+i(7,U)+b(9,pkg)
    private val sig get()=i(1,11)+text(2,"SIGSEGV")+i(3,1)+text(4,"SEGV_MAPERR")
    private val thread get()=i(1,T)+frame(art)+frame(libc)+frame(hwui)
    private fun parse(bytes:ByteArray,p:Int=P,u:Int=U)=
        ByteArrayInputStream(bytes).use{NativeTombstoneProjection.project(it,p,u,READY,EXIT,{0L})}
    fun exact():Boolean {
        val good=prefix+b(10,sig)+entry(T,thread)
        check(parse(good)?.fixed()=="SEGV:MAPERR:ART:LIBC:HWUI")
        check(parse(good+b(17,byteArrayOf(7,8,9)))?.fixed()=="SEGV:MAPERR:ART:LIBC:HWUI")
        check(parse(prefix+b(10,sig)+entry(T,i(1,T)+frame("other".toByteArray())))?.fixed()=="SEGV:MAPERR:OTHER:NONE:NONE")
        val bad=listOf(
            byteArrayOf(),good.copyOf(good.size-1),good+byteArrayOf(0),good+i(27,1),good+i(5,P),good+i(6,T),good+i(7,U),
            good+b(9,pkg),good+b(10,sig),good+entry(T,thread),good+i(9,1),
            prefix+b(10,sig)+entry(T+1,thread),prefix+b(10,sig)+entry(T,i(1,T+1)+frame(art)),
            prefix+b(10,sig)+entry(T,i(1,T)),prefix+b(10,sig)+entry(T,i(1,T)+frame(byteArrayOf())),
            prefix+b(10,sig)+entry(T,i(1,T)+frame(ByteArray(513){65})),
            prefix+b(10,sig)+entry(T,i(1,T)+frame("bad\nline".toByteArray())),
            prefix+b(10,sig)+entry(T,i(1,T)+(0 until 257).fold(byteArrayOf()){a,_->a+frame(art)}),
            prefix+b(10,i(1,11)+text(2,"SIGABRT")+i(3,1)+text(4,"SEGV_MAPERR"))+entry(T,thread),
            prefix+b(10,i(1,11)+text(2,"SIGSEGV")+i(3,1)+text(4,"SEGV_ACCERR"))+entry(T,thread),
            prefix+b(10,i(1,6)+text(2,"SIGABRT")+i(3,1)+text(4,"SEGV_MAPERR"))+entry(T,thread),
            prefix+b(10,sig+i(1,11))+entry(T,thread),prefix+b(10,sig)+entry(T,thread+i(1,T)),
            prefix+b(10,sig)+entry(T,i(1,T)+b(4,b(6,art)+b(6,libc))),
            prefix+b(10,sig)+entry(T,i(1,T)+b(4,i(6,1))),
            byteArrayOf(0x88.toByte(),0)+good.copyOfRange(1,good.size),
            good+byteArrayOf(0x82.toByte(),1,0xff.toByte(),0xff.toByte(),0xff.toByte(),0x7f),
            good+ByteArray(11){0xff.toByte()},good+i(1,3),good+text(4,TS),
            prefix+b(10,sig)+b(16,b(2,thread)+i(1,T)),
            prefix+b(10,sig)+entry(T,thread)+entry(T,thread)
        )
        check(bad.all{parse(it)==null})
        check(parse(good,P+1,U)==null && parse(good,P,U+1)==null && parse(good,0,U)==null && parse(good,P,0)==null)
        check(ByteArrayInputStream(good).use{NativeTombstoneProjection.project(it,P,U,STAMP,EXIT,{0L})}==null)
        check(ByteArrayInputStream(good).use{NativeTombstoneProjection.project(it,P,U,READY,STAMP-1,{0L})}==null)
        var time=0L
        check(ByteArrayInputStream(good).use{NativeTombstoneProjection.project(it,P,U,READY,EXIT,{time+=2_100_000_000L;time})}==null)
        // Optional field14 is a sanitized prefix label, never parsed/retained text.
        val abortSig=i(1,6)+text(2,"SIGABRT")+i(3,0)+text(4,"SI_USER")
        val abort=prefix+b(10,abortSig)+entry(T,i(1,T)+frame(libc)+frame(art)+frame("other".toByteArray()))
        fun family(data:ByteArray)=parse(data)?.abortFamily
        val unknown=NativeTombstoneProjection.AbortFamily.UNKNOWN_HELD
        val jni=NativeTombstoneProjection.AbortFamily.JNI_DETECTED
        val checkFailed=NativeTombstoneProjection.AbortFamily.CHECK_FAILED
        val j="JNI DETECTED ERROR IN APPLICATION: ".toByteArray()
        val c="Check failed: ".toByteArray()
        check(family(abort+b(14,j+"fixture".toByteArray()))==jni)
        check(family(abort+b(14,c+"fixture".toByteArray()))==checkFailed)
        check(family(abort+b(14,c+"\u00e9\ud83d\ude00".toByteArray(Charsets.UTF_8)))==checkFailed)
        check(family(abort+b(14,c+ByteArray(16384-c.size){65}))==checkFailed)
        check(family(abort)==unknown)
        val held=listOf(byteArrayOf(),j,c,"prefix ".toByteArray()+j+"fixture".toByteArray(),
            "check failed: fixture".toByteArray(),j+byteArrayOf(0),j+byteArrayOf(0xc0.toByte(),0x80.toByte()),
            j+byteArrayOf(0xe0.toByte(),0x80.toByte(),0x80.toByte()),j+byteArrayOf(0xed.toByte(),0xa0.toByte(),0x80.toByte()),
            j+byteArrayOf(0xf4.toByte(),0x90.toByte(),0x80.toByte(),0x80.toByte()),j+byteArrayOf(0xc2.toByte()),
            c+ByteArray(16385-c.size){65})
        for(badMessage in held){
            val message=abort+b(14,badMessage)
            check(parse(message)?.fixed()=="ABRT:OTHER:LIBC:ART:OTHER")
            check(family(message)==unknown)
        }
        check(family(good+b(14,j+"fixture".toByteArray()))==unknown)
        val wrongModules=prefix+b(10,abortSig)+entry(T,thread)
        check(family(wrongModules+b(14,c+"fixture".toByteArray()))==unknown)
        check(parse(abort+b(14,j+"fixture".toByteArray())+b(14,c+"fixture".toByteArray()))==null)
        check(parse(abort+i(14,1))==null)
        check(parse((abort+b(14,j+"fixture".toByteArray())).dropLast(1).toByteArray())==null)
        return true
    }
}
