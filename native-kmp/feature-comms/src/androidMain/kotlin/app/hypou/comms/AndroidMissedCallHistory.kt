package app.hypou.comms

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Read-only projection of production /chamadas (ChamadasPerdidas.tsx).
 * No callback, media, room/ticket, provider or timeline mutation. Only the current
 * authenticated callee's missed/declined rows and matching public caller names.
 */
data class AndroidMissedCall(
    val id: String,
    val callerName: String,
    val kind: String,
    val status: String,
    val startedMicros: Long
) {
    val kindLabel: String get() = if (kind == "video") "Vídeo" else "Áudio"
    val statusLabel: String get() = if (status == "declined") "Recusada" else "Perdida"
}

interface AndroidMissedCallHistorySource {
    suspend fun missedCallHistory(stillCurrent: () -> Boolean): List<AndroidMissedCall>
}

internal fun interface AndroidMissedCallRead {
    suspend fun get(path: String, query: Map<String,String>, maxResponseBytes: Int): String
}

/** Used only on this bounded history read; existing gateway behavior is unchanged. */
internal fun readMissedCallUtf8(input: InputStream, limit: Int): String {
    require(limit in 1..262144)
    val out = ByteArrayOutputStream()
    val chunk = ByteArray(4096)
    while (true) {
        val count = input.read(chunk)
        if (count == -1) break
        check(count > 0 && out.size() <= limit-count) { "Resposta indisponível." }
        out.write(chunk,0,count)
    }
    return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(out.toByteArray())).toString()
}

internal class AndroidMissedCallReader(
    account: String,
    private val read: AndroidMissedCallRead
) {
    private val owner = uuid(account)
    private data class CallRow(val id:String,val caller:String,val kind:String,val status:String,val time:Long)

    suspend fun load(stillCurrent: () -> Boolean): List<AndroidMissedCall> {
        suspend fun guard() {
            currentCoroutineContext().ensureActive()
            if (!stillCurrent()) throw kotlinx.coroutines.CancellationException("Histórico encerrado.")
        }
        guard()
        val raw = read.get("/rest/v1/call_sessions",linkedMapOf(
            "select" to "id,caller_id,callee_id,kind,status,started_at",
            "callee_id" to "eq.$owner",
            "status" to "in.(missed,declined)",
            "order" to "started_at.desc",
            "limit" to "50"
        ),CALL_BYTES)
        guard()
        val calls = rows(raw,CALL_BYTES,50).map { j ->
            exactFields(j,setOf("id","caller_id","callee_id","kind","status","started_at"))
            val caller=uuid(requiredString(j,"caller_id"))
            check(uuid(requiredString(j,"callee_id"))==owner && caller!=owner)
            val kind=requiredString(j,"kind");val status=requiredString(j,"status")
            check(kind in setOf("audio","video") && status in setOf("missed","declined"))
            CallRow(uuid(requiredString(j,"id")),caller,kind,status,missedCallMicros(requiredString(j,"started_at")))
        }
        check(calls.map{it.id}.distinct().size==calls.size)
        check(calls.zipWithNext().all{(a,b)->a.time>=b.time})
        guard()
        if(calls.isEmpty()) return emptyList()
        val ids=calls.map{it.caller}.distinct()
        guard()
        // No avatar URL: current authenticated public-name projection is sufficient for
        // initials. Do not fetch/emit an unverified image or private link.
        val profiles=rows(read.get("/rest/v1/public_profiles",linkedMapOf(
            "select" to "user_id,display_name",
            "user_id" to "in.("+ids.joinToString(",")+")",
            "limit" to ids.size.toString()
        ),PROFILE_BYTES),PROFILE_BYTES,ids.size)
        guard()
        val names=mutableMapOf<String,String>()
        for(j in profiles) {
            exactFields(j,setOf("user_id","display_name"))
            val id=uuid(requiredString(j,"user_id"));check(id in ids && !names.containsKey(id))
            val rawName=j["display_name"]
            names[id]=rawName?.trim()?.takeIf{it.length in 1..120 && it.none{ch->ch.isISOControl()}}?:"Usuário"
        }
        // Missing public row is a real permitted response; label it generically, never
        // substitute a different caller. Transport/shape errors are unavailable, not empty.
        guard()
        return calls.map{AndroidMissedCall(it.id,names[it.caller]?:"Usuário",it.kind,it.status,it.time)}
    }

    companion object {
        private const val CALL_BYTES=65536
        private const val PROFILE_BYTES=32768
        private val UUID=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        private fun uuid(raw:String):String {
            require(raw.matches(UUID))
            return raw.lowercase(Locale.ROOT)
        }
        private fun rows(raw:String,limit:Int,maxRows:Int):List<Map<String,String?>> {
            check(raw.length<=limit && raw.toByteArray(Charsets.UTF_8).size<=limit)
            return MissedCallStrictRows(raw,maxRows).parse()
        }
        private fun exactFields(j:Map<String,String?>,fields:Set<String>){check(j.keys==fields)}
        private fun requiredString(j:Map<String,String?>,k:String):String=j[k] ?: error("Resposta indisponível.")
    }
}


/** Fixed bounded projection grammar: array of flat objects whose values are
 * JSON strings or explicit null. No lenient JSONObject/JSONTokener overwrite.
 * Projected ASCII keys must be literal (even escaped-equivalent keys fail).
 */
internal class MissedCallStrictRows(private val raw:String,private val maxRows:Int) {
    private var i=0
    private fun bad():Nothing=error("Resposta indisponível.")
    private fun ws(){while(i<raw.length && (raw[i]==' ' || raw[i]=='\t' || raw[i]=='\r' || raw[i]=='\n'))i++}
    private fun take(c:Char):Boolean {ws();if(i<raw.length && raw[i]==c){i++;return true};return false}
    private fun expect(c:Char){if(!take(c))bad()}
    private fun string(key:Boolean):String {
        expect('"')
        val b=StringBuilder()
        while(i<raw.length){
            val c=raw[i++]
            if(c=='"'){
                val result=b.toString()
                // Reject isolated surrogate halves, including escaped ones.
                var k=0
                while(k<result.length){
                    val ch=result[k++]
                    if(ch.isHighSurrogate()){
                        if(k>=result.length || !result[k].isLowSurrogate())bad()
                        k++
                    }else if(ch.isLowSurrogate())bad()
                }
                return result
            }
            if(c<' ')bad()
            if(c!='\\'){
                if(key && c.code !in 0x21..0x7e)bad()
                b.append(c);continue
            }
            if(key || i>=raw.length)bad()
            when(val e=raw[i++]){
                '"','\\','/'->b.append(e)
                'b'->b.append('\b')
                'f'->b.append('\u000c')
                'n'->b.append('\n')
                'r'->b.append('\r')
                't'->b.append('\t')
                'u'->{
                    if(i+4>raw.length)bad()
                    var code=0
                    repeat(4){
                        val hex=raw[i++]
                        val n=when(hex){
                            in '0'..'9'->hex-'0'
                            in 'a'..'f'->hex-'a'+10
                            in 'A'..'F'->hex-'A'+10
                            else->bad()
                        }
                        code=(code shl 4) or n
                    }
                    b.append(code.toChar())
                }
                else->bad()
            }
        }
        bad()
    }
    private fun value():String? {
        ws()
        if(i<raw.length && raw[i]=='"')return string(false)
        if(raw.startsWith("null",i)){i+=4;return null}
        bad()
    }
    private fun row():Map<String,String?> {
        expect('{')
        val result=linkedMapOf<String,String?>()
        if(take('}'))return result
        while(true){
            val key=string(true)
            if(result.containsKey(key))bad()
            expect(':');result[key]=value()
            if(take('}'))return result
            expect(',')
        }
    }
    fun parse():List<Map<String,String?>> {
        require(maxRows in 0..50)
        expect('[')
        val out=mutableListOf<Map<String,String?>>()
        if(!take(']')){
            while(true){
                if(out.size>=maxRows)bad()
                out.add(row())
                if(take(']'))break
                expect(',')
            }
        }
        ws();if(i!=raw.length)bad()
        return out
    }
}

/** PostgREST timestamptz ordered in microseconds; no dependency on java.time (API24–25). */
internal fun missedCallMicros(raw:String):Long {
    val match=Regex("""([0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2})(?:\.([0-9]{1,6}))?(Z|[+-](?:[01][0-9]|2[0-3]):[0-5][0-9])""").matchEntire(raw)
        ?: error("Data indisponível.")
    val f=SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",Locale.US).apply {
        isLenient=false;timeZone=TimeZone.getTimeZone("UTC")
    }
    val pos=ParsePosition(0);val date=checkNotNull(f.parse(match.groupValues[1],pos))
    check(pos.index==19)
    val zone=match.groupValues[3]
    val offset=if(zone=="Z")0L else {
        val minutes=zone.substring(1,3).toLong()*60+zone.substring(4,6).toLong()
        if(zone[0]=='+')minutes else -minutes
    }
    val whole=Math.subtractExact(Math.multiplyExact(date.time,1000L),Math.multiplyExact(offset,60_000_000L))
    return Math.addExact(whole,match.groupValues[2].padEnd(6,'0').toLong())
}

internal fun missedCallWhen(startedMicros:Long,nowMillis:Long):String {
    val millis=startedMicros/1000
    val delta=nowMillis-millis
    val minutes=kotlin.math.abs(delta)/60_000L
    if(minutes==0L)return "Agora"
    val amount:Long
    val unit:String
    when {
        minutes<60 -> {amount=minutes;unit=if(amount==1L)"minuto" else "minutos"}
        minutes<1440 -> {amount=minutes/60;unit=if(amount==1L)"hora" else "horas"}
        minutes<43_200 -> {amount=minutes/1440;unit=if(amount==1L)"dia" else "dias"}
        else -> return SimpleDateFormat("dd/MM/yyyy",Locale("pt","BR")).format(java.util.Date(millis))
    }
    return if(delta>=0)"Há $amount $unit" else "Em $amount $unit"
}
