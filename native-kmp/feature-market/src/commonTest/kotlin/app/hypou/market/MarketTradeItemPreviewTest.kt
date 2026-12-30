package app.hypou.market

import kotlin.test.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class MarketTradeItemPreviewTest {
    private val a="11111111-1111-4111-8111-111111111111"
    private val b="22222222-2222-4222-8222-222222222222"
    private val match="33333333-3333-4333-8333-333333333333"
    private val i="44444444-4444-4444-8444-444444444444"
    private val j="55555555-5555-4555-8555-555555555555"
    private val outsider="66666666-6666-4666-8666-666666666666"
    private fun item(id:String,who:String,name:String)=mapOf<String,Any?>(
        "id" to id,"user_id" to who,"name" to name,"market_value" to 5000L,
        "category" to "Livros","condition" to "used","location" to "Cidade de teste",
        "description" to "Descrição sintética")
    private val head=mapOf<String,Any?>("id" to match,"user_a_id" to a,"user_b_id" to b,
        "status" to "accepted","item_a_id" to i,"item_b_id" to j,"item_a" to item(i,a,"Livro A"),
        "item_b" to item(j,b,"Livro B"))
    private fun line(id:String,who:String,side:String,quantity:Int,nested:Any?)=mapOf<String,Any?>(
        "match_id" to match,"item_id" to id,"user_id" to who,"side" to side,"quantity" to quantity,"item" to nested)
    private val alice=line(i,a,"a",2,item(i,a,"Livro A"))
    private val bob=line(j,b,"b",1,item(j,b,"Livro B"))
    private inner class Wire(
        val owner:String=a,var first:Map<String,Any?>?=head,var lines:List<Map<String,Any?>> =listOf(alice,bob),
        var last:Map<String,Any?>?=head,var onRead:(Int)->Unit={}
    ):MarketTransport {
        val calls=mutableListOf<MarketRequest>()
        override suspend fun send(request:MarketRequest):MarketReply {
            calls+=request;val index=calls.size
            check(request.method=="GET" && request.body.isEmpty() && request.headers.isEmpty() && request.uploadPhotoID==null)
            check(request.query["select"]?.contains("image_url")!=true)
            val rows=when(index){
                1,3->{
                    check(request.path=="rest/v1/matches" && request.query["id"]=="eq."+match &&
                        request.query["or"]=="(user_a_id.eq."+owner+",user_b_id.eq."+owner+")" && request.query["limit"]=="2")
                    listOfNotNull(if(index==1)first else last)
                }
                2->{
                    check(request.path=="rest/v1/match_items" && request.query["match_id"]=="eq."+match &&
                        request.query["limit"]=="5")
                    lines
                }
                else->error("unexpected request")
            }
            onRead(index);return MarketReply(200,rows)
        }
        suspend fun read(current:()->Boolean={true})=
            RemoteMarketplace(owner,"https://example.invalid",this).tradeItemPreviews(match,current)
    }
    @Test fun exactContractMetadataIsMemberRelativeAndOnlyRead()=runBlocking{
        for(owner in listOf(a,b)){
            val w=Wire(owner=owner);val rows=w.read()!!
            assertEquals(2,rows.size);assertTrue(rows.first().mine);assertFalse(rows.last().mine)
            val own=rows.first();assertEquals(if(owner==a)i else j,own.item)
            assertEquals(if(owner==a)2 else 1,own.quantity);assertEquals(5000L,own.unitCents)
            assertEquals("Livros",own.category);assertEquals("used",own.condition)
            assertEquals("Cidade de teste",own.location);assertEquals("Descrição sintética",own.description)
            assertFalse(own.unavailable);assertEquals(3,w.calls.size)
        }
    }
    @Test fun wrongMatchOrParticipantStopsBeforePrivateLines()=runBlocking{
        for(bad in listOf(head+("id" to outsider),head+("user_a_id" to outsider),head+("user_b_id" to a))){
            val w=Wire(first=bad);assertFails{w.read()};assertEquals(1,w.calls.size)
        }
        val absent=Wire(first=null);assertNull(absent.read());assertEquals(1,absent.calls.size)
    }
    @Test fun wrongFkOwnerSideDuplicateOrBoundNeverPublishesMetadata()=runBlocking{
        val malformed=listOf(
            listOf(alice+("item" to item(j,a,"Wrong ID")),bob),
            listOf(alice+("item" to item(i,outsider,"Wrong owner")),bob),
            listOf(alice+("user_id" to b),bob),listOf(alice+("side" to "b"),bob),
            listOf(alice+("match_id" to outsider),bob),listOf(alice,alice,bob),
            listOf(alice+("quantity" to 0),bob),listOf(alice,bob+("quantity" to 2)),
            listOf(alice),listOf(alice,alice,alice,alice,bob))
        for(lines in malformed){val w=Wire(lines=lines);assertFails{w.read()};assertEquals(2,w.calls.size)}
    }
    @Test fun missingItemRemainsUnavailableAndLegacyCashOnlyHasNoSyntheticItem()=runBlocking{
        val w=Wire(lines=listOf(alice,bob+("item" to null)))
        val unavailable=w.read()!!.single{!it.mine}
        assertTrue(unavailable.unavailable);assertEquals("Item indisponível",unavailable.name)
        assertNull(unavailable.unitCents);assertNull(unavailable.description)
        val cashHead=head+mapOf("item_a_id" to null,"item_a" to null,"status" to "completed")
        val cash=Wire(first=cashHead,last=cashHead,lines=emptyList()).read()!!
        assertEquals(1,cash.size);assertEquals(j,cash.single().item);assertFalse(cash.single().mine)
    }
    private fun durable(owner:String,remoteOwner:String,wire:Wire,wrappedOwner:String=owner):DurableMarketplace{
        val remote=RemoteMarketplace(remoteOwner,"https://example.invalid",wire)
        val scoped=ScopedProposalMarket(wrappedOwner,remote,wire)
        val journal=object:MarketJournalStorage{
            override fun read(owner:String,key:String):String?=error("unexpected journal")
            override fun keys(owner:String):List<String> =error("unexpected journal")
            override fun replace(owner:String,key:String,expected:String?,next:String?):Boolean=error("unexpected journal")
        }
        val vault=object:MarketPhotoVault{
            override fun stage(owner:String,id:String,jpeg:ByteArray)=error("unexpected vault")
            override fun load(owner:String,id:String):ByteArray?=error("unexpected vault")
            override fun remove(owner:String,id:String)=error("unexpected vault")
        }
        return DurableMarketplace(owner,scoped,scoped,journal,vault)
    }
    @Test fun realDurableWrapperChecksExactOwnerAndRetirementWithoutTouchingJournalOrVault()=runBlocking{
        val w=Wire();val repo=durable(a,a,w)
        assertTrue(repo.supportsTradeItemPreviews);assertEquals(2,repo.tradeItemPreviews(match){true}!!.size)
        assertEquals(3,w.calls.size)
        val wrong=Wire();assertFails{durable(a,b,wrong).tradeItemPreviews(match){true}}
        assertFails{durable(a,a,wrong,wrappedOwner=b).tradeItemPreviews(match){true}}
        assertEquals(0,wrong.calls.size)
        val stale=Wire();val closing=durable(a,a,stale)
        stale.onRead={if(it==2)closing.closeProposalSession()}
        assertFailsWith<CancellationException>{closing.tradeItemPreviews(match){true}}
        assertEquals(2,stale.calls.size)
    }
    @Test fun routeRevocationOrChangedFinalReceiptNeverReturnsLateMetadata()=runBlocking{
        var active=true
        val w=Wire(onRead={if(it==2)active=false})
        assertFailsWith<CancellationException>{w.read{active}};assertEquals(2,w.calls.size)
        val changed=Wire(last=head+("status" to "completed"));assertFails{changed.read()};assertEquals(3,changed.calls.size)
        val lost=Wire(last=null);assertNull(lost.read());assertEquals(3,lost.calls.size)
    }
}
