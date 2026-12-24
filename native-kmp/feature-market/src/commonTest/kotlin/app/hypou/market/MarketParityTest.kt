package app.hypou.market
import kotlin.test.*

class MarketParityTest {
    private val b=MarketTest();private val user=b.owner;private val id=b.item
    private val orig1="aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";private val orig2="bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
    private fun listingRow(photoIDs:List<String>,status:String="active",stock:Int=3,reserved:Int=1) = mapOf<String,Any?>("id" to id,"user_id" to user,"deleted_at" to null,"created_at" to "2026-11-01T00:00:00Z","name" to "Violão",
        "description" to "Acústico","category" to "Instrumentos","condition" to "used","location" to "BH","market_value" to 17000,"stock_quantity" to stock,"reserved_quantity" to reserved,
        "margin_up" to 15,"margin_down" to 10,"status" to status,"item_images" to photoIDs.mapIndexed{i,s->mapOf("id" to s,"item_id" to id,"position" to i)})
    private fun continuation(r:MarketRequest)=r.path=="rest/v1/items" && r.query["order"]=="created_at.desc,id.desc" && r.query.containsKey("or")
    @Test fun stockOnlyEditSendsOnlyStockNoConsentNoAI(){
        val calls=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport{r->if(continuation(r))return@MarketTransport MarketReply(200);calls+=r;MarketReply(200,rows=listOf(listingRow(listOf(orig1))))})
        val d=b.sync{s.listings()}.single().copy(stock=2);assertNull(b.sync{s.price(d)}.warning)
        assertEquals("saved",b.sync{s.save(d)}.state)
        val patch=calls.single{it.method=="PATCH"};assertEquals(mapOf("stock_quantity" to 2),patch.body)
        assertEquals("eq."+user,patch.query["user_id"]);assertFalse(calls.any{it.path.startsWith("functions")})
        assertEquals("saved",b.sync{s.save(d.copy(stock=3))}.state)
        assertEquals(1,calls.count{it.method=="PATCH"})
    }
    @Test fun reservedStockIsCheckedAgainAtSaveTime(){
        var reads=0;val writes=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport{r->if(continuation(r))return@MarketTransport MarketReply(200);if(r.method!="GET")writes+=r;reads++;MarketReply(200,rows=listOf(listingRow(listOf(orig1),reserved=if(reads==1)0 else 3)))})
        val d=b.sync{s.listings()}.single().copy(stock=2)
        assertFails{b.sync{s.save(d)}};assertTrue(writes.isEmpty())
    }
    @Test fun replacementRegistersBeforeDeletingOldPhotoAndChecksUncertainDelete(){
        val calls=mutableListOf<MarketRequest>();var newPhoto=false;var deleted=false
        val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport{r->if(continuation(r))return@MarketTransport MarketReply(200);calls+=r
            when {
                r.path=="rest/v1/items" ->MarketReply(200,rows=listOf(listingRow((if(deleted)emptyList()else listOf(orig1))+(if(newPhoto)listOf(orig2)else emptyList()))))
                r.path.endsWith("append_item_image")->{newPhoto=true;MarketReply(200)}
                r.method=="DELETE" -> {deleted=true;MarketReply(0)}
                r.path.endsWith("moderate-item")->MarketReply(200,value=mapOf("approved" to true,"reason" to ""))
                else->MarketReply(200)
            }
        })
        val d=b.sync{s.listings()}.single().copy(photos=listOf(MarketPhoto(b.photo,jpegBytes=4)),consent=true)
        assertEquals("approved",b.sync{s.save(d)}.state)
        val registration=calls.indexOfFirst{it.path.endsWith("append_item_image")};val deletion=calls.indexOfFirst{it.method=="DELETE"};assertTrue(registration in 0 until deletion)
        assertEquals(mapOf("id" to "eq."+orig1,"item_id" to "eq."+id),calls[deletion].query)
        assertTrue(calls[deletion+1].query["user_id"]=="eq."+user);assertFalse(calls.any{it.method=="DELETE" && it.path.startsWith("storage")})
    }
    @Test fun failedReplacementCannotDeleteOrModerate(){
        var deletes=0;var moderation=0
        val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport{r->if(continuation(r))return@MarketTransport MarketReply(200);
            if(r.method=="DELETE")deletes++;if(r.path.endsWith("moderate-item"))moderation++
            when{r.path=="rest/v1/items"->MarketReply(200,rows=listOf(listingRow(listOf(orig1))));r.uploadPhotoID!=null->MarketReply(403);else->MarketReply(200)}
        })
        val d=b.sync{s.listings()}.single().copy(photos=listOf(MarketPhoto(b.photo,jpegBytes=4)),consent=true)
        assertFails{b.sync{s.save(d)}};assertEquals(0,deletes);assertEquals(0,moderation)
    }
    @Test fun removalCannotLeaveListingWithZeroPhotosAfterConcurrentEdit(){
        var reads=0;var deletes=0;val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport{r->if(continuation(r))return@MarketTransport MarketReply(200);
            if(r.method=="DELETE")deletes++;MarketReply(200,rows=listOf(listingRow(if(++reads==1)listOf(orig1,orig2)else listOf(orig1))))
        })
        val initial=b.sync{s.listings()}.single();val d=initial.copy(photos=initial.photos.drop(1),consent=true)
        assertFails{b.sync{s.save(d)}};assertEquals(0,deletes)
    }
    @Test fun privatePreviewSignsOnlyThisOwnersExactItem(){
        val path="$user/$id/p.jpg";val calls=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport {r->calls+=r
            if(r.method=="GET") MarketReply(200,rows=listOf(mapOf("id" to id,"user_id" to user,"status" to "active","deleted_at" to null,"item_images" to listOf(
                mapOf("id" to orig1,"item_id" to id,"image_url" to "https://example.invalid/functions/v1/item-media/item-images/$path"),mapOf("id" to orig2,"item_id" to id,"image_url" to "https://other.invalid/x.jpg")))))
            else MarketReply(200,rows=listOf(mapOf("path" to path,"signedURL" to "/object/sign/item-images/$path?token=fake-test-token")))
        })
        val result=b.sync{s.previews(id)};assertEquals(setOf(orig1),result.keys);assertEquals(listOf(path),calls.last().body["paths"]);assertEquals(600,calls.last().body["expiresIn"])
    }
    @Test fun multiItemCashTradeUsesQuantitiesAndCorrectPayer(){
        val calls=mutableListOf<MarketRequest>()
        val s=RemoteMarketplace(user,"https://example.invalid",MarketTransport{r->calls+=r
            if(r.path.endsWith("public_profiles"))MarketReply(200)
            else if(r.path.endsWith("match_items"))MarketReply(200,rows=listOf(mapOf("match_id" to id,"side" to "a","quantity" to 2,"item" to mapOf("name" to "Livro")),mapOf("match_id" to id,"side" to "a","quantity" to 1,"item" to mapOf("name" to "Jogo"))))
            else MarketReply(200,rows=listOf(mapOf("id" to id,"user_a_id" to user,"user_b_id" to b.target,"status" to "proposal","cash_amount_cents" to 1990,"cash_payer_user_id" to b.target,"item_b" to mapOf("name" to "Violão"))))
        })
        assertEquals("2 × Livro + Jogo ↔ Violão + R$ 19,90",b.sync{s.trades()}.single().title)
        assertEquals("in.("+id+")",calls.last().query["match_id"])
    }
}
