package app.hypou.market
import kotlin.test.*
class MarketAppleStorageTest {
    private class MemoryPort:MarketAppleStoragePort {
        var fail=false
        val records=mutableMapOf<Pair<String,String>,String>()
        val photos=mutableMapOf<Pair<String,String>,ByteArray>()
        override fun readResult(owner:String,key:String)=MarketAppleText(!fail,records[owner to key])
        override fun keysResult(owner:String)=MarketAppleKeys(!fail,records.keys.filter{it.first==owner}.map{it.second})
        override fun replaceResult(owner:String,key:String,expected:String?,next:String?):MarketAppleCAS {
            if(fail)return MarketAppleCAS(false,false)
            val k=owner to key
            if(records[k]!=expected)return MarketAppleCAS(true,false)
            if(next==null)records.remove(k)else records[k]=next
            return MarketAppleCAS(true,true)
        }
        override fun stageResult(owner:String,id:String,jpeg:ByteArray):Boolean {if(fail)return false;photos[owner to id]=jpeg;return true}
        override fun loadResult(owner:String,id:String)=MarketAppleBytes(!fail,photos[owner to id])
        override fun sizeResult(owner:String,id:String)=MarketAppleSize(!fail,photos[owner to id]?.size?:-1)
        override fun removeResult(owner:String,id:String):Boolean {if(fail)return false;photos.remove(owner to id);return true}
    }
    @Test fun normalAbsenceAndCasConflictRemainValues() {
        val p=MemoryPort();val a=MarketAppleStorageAdapter(p)
        assertNull(a.read("a","l-1"));assertNull(a.load("a","photo"));assertEquals(-1,a.size("a","photo"));assertTrue(a.keys("a").isEmpty())
        assertTrue(a.replace("a","l-1",null,"value"));assertFalse(a.replace("a","l-1",null,"other"));assertEquals("value",a.read("a","l-1"))
        assertNull(a.read("b","l-1"));assertEquals(listOf("l-1"),a.keys("a"));assertTrue(a.keys("b").isEmpty())
        a.stage("a","photo",byteArrayOf(1,2,3));assertEquals(3,a.size("a","photo"));assertContentEquals(byteArrayOf(1,2,3),a.load("a","photo"));assertNull(a.load("b","photo"))
        a.remove("a","photo");assertNull(a.load("a","photo"));assertTrue(a.replace("a","l-1","value",null));assertNull(a.read("a","l-1"))
    }
    @Test fun allFailuresThrowInsteadOfReturningMissingOrConflict() {
        val p=MemoryPort();val a=MarketAppleStorageAdapter(p);p.fail=true
        assertFails{a.read("a","l-1")};assertFails{a.keys("a")};assertFails{a.replace("a","l-1",null,"value")}
        assertFails{a.stage("a","photo",byteArrayOf(1))};assertFails{a.load("a","photo")};assertFails{a.size("a","photo")};assertFails{a.remove("a","photo")}
        assertTrue(p.records.isEmpty());assertTrue(p.photos.isEmpty())
    }
}
