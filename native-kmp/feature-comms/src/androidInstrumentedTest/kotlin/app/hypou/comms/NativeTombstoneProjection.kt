package app.hypou.comms

import java.io.InputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Test-only selected Android15 debuggerd protobuf projection.
 * AOSP android-15.0.0_r17 debuggerd/proto/tombstone.proto
 * blob 444c9732f0842c4ab9303938f6b8967044a53756.
 * No full tombstone is buffered, persisted, logged or returned. */
internal object NativeTombstoneProjection {
    private const val CAP=8*1024*1024
    private const val PACKAGE="app.hypou.comms.kmp.test"
    enum class Signal { SEGV, ABRT, BUS, ILL, FPE }
    enum class Code { MAPERR, ACCERR, OTHER }
    enum class Module { ART, LIBC, HWUI, SKIA, GRAPHICS, ANDROID_RUNTIME, OTHER, NONE }
    enum class AbortFamily { JNI_DETECTED, CHECK_FAILED, UNKNOWN_HELD }
    data class Category(val signal:Signal,val code:Code,val first:Module,val second:Module,val third:Module,
        val abortFamily:AbortFamily=AbortFamily.UNKNOWN_HELD){
        fun fixed()=listOf(signal.name,code.name,first.name,second.name,third.name).joinToString(":")
    }
    // Immutable Android15 r17 ART JavaVMExt::JniAbort and libbase CHECK logging prefixes.
    // Never copy/return the observed bytes as a String; only compare fixed public literals.
    private val JNI_PREFIX="JNI DETECTED ERROR IN APPLICATION: ".toByteArray(Charsets.US_ASCII)
    private val CHECK_PREFIX="Check failed: ".toByteArray(Charsets.US_ASCII)
    private class Held:Exception()
    private fun ck(ok:Boolean){if(!ok)throw Held()}
    private data class Field(val n:Int,val wire:Int)
    private val top=mapOf(1 to 0,24 to 0,2 to 2,3 to 2,4 to 2,5 to 0,6 to 0,7 to 0,8 to 2,9 to 2,
        20 to 0,10 to 2,14 to 2,21 to 2,15 to 2,16 to 2,25 to 2,17 to 2,18 to 2,19 to 2,22 to 0,23 to 0,26 to 2)
    private val topRepeated=setOf(9,21,15,16,25,17,18,19)
    private val signalFields=mapOf(1 to 0,2 to 2,3 to 0,4 to 2,5 to 0,6 to 0,7 to 0,8 to 0,9 to 0,10 to 2)
    private val threadFields=mapOf(1 to 0,2 to 2,3 to 2,7 to 2,9 to 2,4 to 2,5 to 2,6 to 0,8 to 0)
    private val threadRepeated=setOf(3,7,9,4,5)
    private val frameFields=mapOf(1 to 0,2 to 0,3 to 0,4 to 2,5 to 0,6 to 2,7 to 0,8 to 2)
    private class Wire(private val input:InputStream,private val deadline:Long,private val time:()->Long){
        var pos=0;private set
        private val scratch=ByteArray(4096)
        private fun budget(){ck(time()<=deadline)}
        private fun octet(end:Int?,optional:Boolean=false):Int {
            budget()
            if(end!=null && pos==end){if(optional)return -1 else throw Held()}
            ck(end==null || pos<end)
            val b=input.read();budget()
            if(b<0){if(optional && end==null)return -1 else throw Held()}
            ck(pos<CAP && b<=255);pos++;return b
        }
        fun uint(end:Int?,first:Int?=null):ULong {
            var v=0uL
            for(i in 0..9){
                val b=if(i==0 && first!=null)first else octet(end)
                ck(i!=9 || b<=1)
                v=v or ((b and 127).toULong() shl (7*i))
                if(b<128){ck(i==0 || b!=0);return v}
            }
            throw Held()
        }
        fun next(end:Int?):Field? {
            val b=octet(end,true);if(b<0)return null
            val key=uint(end,b);ck(key in 8uL..(Int.MAX_VALUE.toULong()))
            val n=(key shr 3).toInt();val w=(key and 7uL).toInt()
            ck(n>0 && (w==0 || w==2));return Field(n,w)
        }
        fun limit(end:Int?):Int {
            val n=uint(end);ck(n<=CAP.toULong())
            val size=n.toInt();ck(size<=CAP-pos && (end==null || size<=end-pos));return pos+size
        }
        fun skipTo(end:Int) {
            ck(end>=pos && end<=CAP)
            while(pos<end){
                budget();val n=input.read(scratch,0,minOf(scratch.size,end-pos));budget()
                ck(n>0 && n<=end-pos && n<=scratch.size);pos+=n;scratch.fill(0)
            }
        }
        fun ascii(end:Int?,cap:Int):String {
            val finish=limit(end);val n=finish-pos;ck(n in 1..cap)
            val v=ByteArray(n)
            try {
                for(i in v.indices){val b=octet(finish);ck(b in 32..126);v[i]=b.toByte()}
                return String(v,Charsets.US_ASCII)
            }finally{v.fill(0)}
        }
        // Sole schema field14; duplicate/wrong wire remain rejected by unchanged unique().
        // Oversized/empty/unknown/malformed UTF-8 remain unknown for this optional family,
        // but keep the original module projection semantics and consume the whole field.
        fun abortFamily(end:Int?):AbortFamily {
            val finish=limit(end);val n=finish-pos
            if(n !in 1..16384){skipTo(finish);return AbortFamily.UNKNOWN_HELD}
            var jni=n>JNI_PREFIX.size;var check=n>CHECK_PREFIX.size
            var valid=true;var remaining=0;var low=128;var high=191
            for(i in 0 until n){
                val b=octet(finish)
                if(i<JNI_PREFIX.size && b!=JNI_PREFIX[i].toInt())jni=false
                if(i<CHECK_PREFIX.size && b!=CHECK_PREFIX[i].toInt())check=false
                // Full bounded UTF-8 well-formedness, no decoded dynamic data or buffer.
                if(valid){
                    if(remaining>0){
                        if(b !in low..high)valid=false
                        else {remaining--;low=128;high=191}
                    }else when(b){
                        0->valid=false
                        in 1..127->Unit
                        in 194..223->{remaining=1;low=128;high=191}
                        224->{remaining=2;low=160;high=191}
                        in 225..236,in 238..239->{remaining=2;low=128;high=191}
                        237->{remaining=2;low=128;high=159}
                        240->{remaining=3;low=144;high=191}
                        in 241..243->{remaining=3;low=128;high=191}
                        244->{remaining=3;low=128;high=143}
                        else->valid=false
                    }
                }
            }
            if(!valid || remaining!=0)return AbortFamily.UNKNOWN_HELD
            return when {jni->AbortFamily.JNI_DETECTED;check->AbortFamily.CHECK_FAILED;else->AbortFamily.UNKNOWN_HELD}
        }
        fun skip(f:Field,end:Int?) {if(f.wire==0)uint(end) else skipTo(limit(end))}
        fun clear(){scratch.fill(0)}
    }
    private fun timestamp(value:String):Long {
        ck(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}\\.[0-9]{9}\\+0000").matches(value))
        val parsed=OffsetDateTime.parse(value,DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSSSSSSSSxx",java.util.Locale.ROOT).withResolverStyle(ResolverStyle.STRICT))
        return parsed.toInstant().toEpochMilli()
    }
    private fun positive(v:ULong):Int {ck(v in 1uL..Int.MAX_VALUE.toULong());return v.toInt()}
    private fun signed(v:ULong):Int {val i=v.toInt();ck(v==i.toLong().toULong());return i}
    private fun unique(f:Field,schema:Map<Int,Int>,seen:MutableSet<Int>,repeated:Set<Int> = emptySet()){
        ck(schema[f.n]==f.wire && (f.n in repeated || seen.add(f.n)))
    }
    private fun module(path:String):Module=when {
        Regex("/apex/com\\.android\\.art/lib(64)?/libart\\.so").matches(path)->Module.ART
        Regex("/apex/com\\.android\\.runtime/lib(64)?/bionic/libc\\.so").matches(path)->Module.LIBC
        Regex("/system/lib(64)?/libhwui\\.so").matches(path)->Module.HWUI
        Regex("/system/lib(64)?/libskia\\.so").matches(path)->Module.SKIA
        Regex("/system/lib(64)?/lib(EGL|GLESv1_CM|GLESv2|GLESv3)\\.so").matches(path)->Module.GRAPHICS
        Regex("/system/lib(64)?/libandroid_runtime\\.so").matches(path)->Module.ANDROID_RUNTIME
        else->Module.OTHER
    }
    private fun signal(w:Wire,end:Int):Pair<Signal,Code> {
        val seen=mutableSetOf<Int>();var count=0
        var number:Int?=null;var name:String?=null;var code:Int?=null;var label:String?=null
        while(true){val f=w.next(end) ?:break;ck(++count<=32);unique(f,signalFields,seen)
            when(f.n){1->number=signed(w.uint(end));2->name=w.ascii(end,32);3->code=signed(w.uint(end));4->label=w.ascii(end,64);else->w.skip(f,end)}
        }
        val sig=when(number to name){
            11 to "SIGSEGV"->Signal.SEGV;6 to "SIGABRT"->Signal.ABRT;7 to "SIGBUS"->Signal.BUS
            4 to "SIGILL"->Signal.ILL;8 to "SIGFPE"->Signal.FPE;else->throw Held()
        }
        ck(code!=null && label!=null && Regex("[A-Z0-9_]{1,64}").matches(label!!))
        val kind=when {
            sig==Signal.SEGV && code==1 && label=="SEGV_MAPERR"->Code.MAPERR
            sig==Signal.SEGV && code==2 && label=="SEGV_ACCERR"->Code.ACCERR
            (sig==Signal.SEGV && code in setOf(1,2)) || label in setOf("SEGV_MAPERR","SEGV_ACCERR")->throw Held()
            else->Code.OTHER
        }
        return sig to kind
    }
    private fun frame(w:Wire,end:Int):Module {
        val seen=mutableSetOf<Int>();var count=0;var category:Module?=null
        while(true){val f=w.next(end) ?:break;ck(++count<=32);unique(f,frameFields,seen)
            if(f.n==6)category=module(w.ascii(end,512)) else w.skip(f,end)
        }
        return category ?:throw Held()
    }
    private fun thread(w:Wire,end:Int,tid:Int):List<Module> {
        val seen=mutableSetOf<Int>();var count=0;var id:Int?=null;var frames=0
        val top3=mutableListOf<Module>()
        while(true){val f=w.next(end) ?:break;ck(++count<=4096);unique(f,threadFields,seen,threadRepeated)
            when(f.n){
                1->id=positive(w.uint(end))
                4->{ck(++frames<=256);val category=frame(w,w.limit(end));if(frames<=3)top3+=category}
                else->w.skip(f,end)
            }
        }
        ck(id==tid && frames>0);return top3
    }
    private fun entry(w:Wire,end:Int,tid:Int,keys:MutableSet<Int>):List<Module>? {
        // Canonical AOSP map key before value, exactly once. Never buffer other threads.
        val first=w.next(end) ?:throw Held();ck(first==Field(1,0))
        val key=positive(w.uint(end));ck(keys.size<1024 && keys.add(key))
        val second=w.next(end) ?:throw Held();ck(second==Field(2,2))
        val bound=w.limit(end)
        val result=if(key==tid)thread(w,bound,tid) else {w.skipTo(bound);null}
        ck(w.next(end)==null)
        return result
    }
    /** Caller owns stream close and exact ActivityExitInfo identity. Unknown or
     * malformed input never yields a category. The parser only interprets the
     * selected outer fields/crashing thread and skips other schema-known data. */
    fun project(input:InputStream,pid:Int,uid:Int,readyMs:Long,exitMs:Long,time:()->Long=System::nanoTime):Category? {
        val beginning=time()
        val w=Wire(input,beginning+2_000_000_000L,time)
        try {
            ck(pid>0 && uid in 10000..19999 && readyMs>0 && exitMs>readyMs && exitMs-readyMs<=180_000L && beginning>=0 && beginning<Long.MAX_VALUE-2_000_000_000L)
            val seen=mutableSetOf<Int>();val keys=mutableSetOf<Int>();var count=0
            var arch:Int?=null;var stamp:Long?=null;var victim:Int?=null;var crashTid:Int?=null;var owner:Int?=null;var command=false
            var s:Pair<Signal,Code>?=null;var frames:List<Module>?=null
            var abort=AbortFamily.UNKNOWN_HELD
            while(true){val f=w.next(null) ?:break;ck(++count<=8192);unique(f,top,seen,topRepeated)
                when(f.n){
                    1->arch=positive(w.uint(null))
                    4->stamp=timestamp(w.ascii(null,64))
                    5->victim=positive(w.uint(null))
                    6->crashTid=positive(w.uint(null))
                    7->owner=positive(w.uint(null))
                    9->{ck(!command && w.ascii(null,64)==PACKAGE);command=true}
                    10->s=signal(w,w.limit(null))
                    14->abort=w.abortFamily(null)
                    16->{val t=crashTid ?:throw Held();val result=entry(w,w.limit(null),t,keys)
                        if(result!=null){ck(frames==null);frames=result}}
                    else->w.skip(f,null)
                }
            }
            ck(stamp!=null && stamp!!>readyMs && stamp!!<=exitMs && exitMs-stamp!!<=10_000L)
            ck(arch==3 && victim==pid && owner==uid && crashTid!=null && command && s!=null && frames!=null)
            val f=frames!!+listOf(Module.NONE,Module.NONE,Module.NONE)
            val family=if(s!!.first==Signal.ABRT && s!!.second==Code.OTHER && f[0]==Module.LIBC && f[1]==Module.ART)
                abort else AbortFamily.UNKNOWN_HELD
            return Category(s!!.first,s!!.second,f[0],f[1],f[2],family)
        }catch(_:Exception){return null}finally{w.clear()}
    }
}
