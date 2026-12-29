package app.hypou.comms

import kotlinx.coroutines.CancellationException

/** Personal archive only. One explicit bounded batch, no retry of an ambiguous write. */
internal interface AndroidBulkArchiveSource {
    suspend fun archiveSelected(ids:List<String>,stillCurrent:()->Boolean):AndroidArchiveBatchResult
}

data class AndroidArchiveBatchResult internal constructor(val confirmed:Int,val total:Int) {
    init { require(confirmed in 0..total && total in 1..50) }
}

internal object AndroidArchiveSelection {
    const val MAX=50
    private val uuid=Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun valid(id:String)=uuid.matches(id)
    fun eligible(ids:List<String>):List<String> {
        val counts=ids.groupingBy{it.lowercase()}.eachCount()
        return ids.filter{valid(it) && counts[it.lowercase()]==1}.take(MAX)
    }
    fun checked(ids:List<String>):List<String> {
        require(ids.size in 1..MAX && ids.all(::valid) && ids.map{it.lowercase()}.distinct().size==ids.size)
        return ids.toList()
    }
    fun exactReceipt(body:String,owner:String,thread:String):Boolean {
        require(valid(owner) && valid(thread))
        val rows=MissedCallStrictRows(body,1).parse()
        if(rows.isEmpty())return false
        val row=rows.single()
        check(row.keys==setOf("user_id","conversation_id") &&
            row["user_id"]?.equals(owner,true)==true && row["conversation_id"]?.equals(thread,true)==true)
        return true
    }
}

internal class AndroidArchiveBatch(
    private val owner:String,
    private val read:suspend (String,()->Boolean)->String,
    private val write:suspend (String,()->Boolean)->Unit
) {
    suspend fun submit(ids:List<String>,stillCurrent:()->Boolean):AndroidArchiveBatchResult {
        require(AndroidArchiveSelection.valid(owner))
        val selected=AndroidArchiveSelection.checked(ids)
        fun current(){if(!stillCurrent())throw CancellationException("Archive route retired.")}
        suspend fun receipt(id:String):Boolean {
            current()
            val found=AndroidArchiveSelection.exactReceipt(read(id,stillCurrent),owner,id)
            current();return found
        }
        var count=0
        for(id in selected){
            current()
            try {
                // Prior confirmed state is already the requested outcome; do not send another write.
                if(!receipt(id)){
                    current()
                    try{write(id,stillCurrent)}
                    catch(e:CancellationException){throw e}
                    catch(e:ChatReadDenied){throw e}
                    catch(_:Exception){} // A lost receipt permits a read, never another write.
                    if(!receipt(id))break
                }
                current();count++
            } catch(e:CancellationException){throw e}
            catch(e:ChatReadDenied){break}
            catch(_:Exception){break}
        }
        current()
        return AndroidArchiveBatchResult(count,selected.size)
    }
}
