package app.hypou.account
import app.hypou.shared.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*
class ProfileStatsTest {
    private val owner="aaaaaaaa-0000-0000-0000-000000000001"
    private val other="bbbbbbbb-0000-0000-0000-000000000002"
    private fun row(id:Int=1,subject:String=owner,score:String="5")="""{"id":"00000000-0000-0000-0000-${id.toString().padStart(12,'0')}","rated_id":"$subject","score":$score}"""
    private fun reader(wire:suspend(ApiRequest)->ApiResponse)=ProfileStatsReader(owner,ApiTransport{r->
        assertTrue(r.authenticated);assertNull(r.body);assertTrue(r.method in setOf("GET","HEAD"));wire(r)
    })
    @Test fun trueZero()=runTest{
        val s=reader{r->if(r.method=="HEAD")ApiResponse(200,"",0)else ApiResponse(200,"[]")}.load(owner)
        assertEquals(ProfileStats(0,0,0,0),s)
    }
    @Test fun countsAndRatingsBeyondShortPages()=runTest{
        var page=0
        val s=reader{r->if(r.method=="HEAD"){
            assertEquals("(user_a_id.eq.$owner,user_b_id.eq.$owner)",r.query["or"])
            assertEquals("count=exact",r.headers["Prefer"]);ApiResponse(200,"",if(r.query["status"]=="eq.completed")2 else 8)
        }else{
            assertEquals("eq.$owner",r.query["rated_id"])
            assertEquals("id.asc",r.query["order"])
            val body=when(page++){0->{assertNull(r.query["id"]);"[${row(score="4")}]"};1->{assertEquals("gt.00000000-0000-0000-0000-000000000001",r.query["id"]);"[${row(2,score="5")}]"};else->"[]"};ApiResponse(200,body)
        }}.load(owner)
        assertEquals(ProfileStats(2,8,2,45),s);assertEquals(3,page)
    }
    @Test fun missingCountIsNotZero()=runTest{
        assertFailsWith<IllegalStateException>{reader{ApiResponse(200,"[]")}.load(owner)}
    }
    @Test fun foreignOrMalformedRatingNeverProducesPartialAverage()=runTest{
        for(bad in listOf(row(subject=other),row(score="6"),row(score="4.2"),row(score="\"5\""))) {
            assertFailsWith<IllegalStateException>{reader{r->if(r.method=="HEAD")ApiResponse(200,"",1)else ApiResponse(200,"[$bad]")}.load(owner)}
        }
    }
    @Test fun failureAndRepeatedCursorDoNotReturnPartialSummary()=runTest{
        for(status in listOf(200,403,500)){
            var page=0;assertFailsWith<IllegalStateException>{reader{r->if(r.method=="HEAD")ApiResponse(200,"",3)else
                if(page++==0)ApiResponse(200,"[${row()}]")else ApiResponse(status,"[${row()}]")}.load(owner)}
        }
    }
    @Test fun foreignExpectedOwnerAndImpossibleCountsRejected()=runTest{
        var sends=0;assertFailsWith<IllegalArgumentException>{reader{sends++;ApiResponse(200,"",1)}.load(other)};assertEquals(0,sends)
        assertFailsWith<IllegalStateException>{reader{r->ApiResponse(200,"",if(r.query["status"]!=null)2 else 1)}.load(owner)}
    }
    @Test fun pageCapIsUnavailableNotPartial()=runTest{
        var page=0;assertFailsWith<IllegalStateException>{reader{r->if(r.method=="HEAD")ApiResponse(200,"",9)else ApiResponse(200,"[${row(++page)}]")}.load(owner)};assertEquals(128,page)
    }
    @Test fun foreignSecondPageCannotLeakOrReturnPartialRating()=runTest{
        var pages=0
        assertFailsWith<IllegalStateException>{reader{r->if(r.method=="HEAD")ApiResponse(200,"",4)else {
            val item=if(pages++==0)row() else row(2,subject=other)
            ApiResponse(200,"[$item]")
        }}.load(owner)}
        assertEquals(2,pages)
    }

    private fun rating(n:Int,subject:String=owner,score:String="5")="""{"id":"00000000-0000-0000-0000-${n.toString().padStart(12,'0')}","rated_id":"$subject","score":$score,"created_at":"2026-12-25T10:00:00+00:00","rater_display_name":"Pessoa","comment":"Boa troca","rater_item_name":null}"""
    @Test fun ratingsSheetUsesProductionReadContractAndKeyset()=runTest{
        var calls=0
        val reader=ProfileStatsReader(owner,ApiTransport{r->
            assertTrue(r.authenticated);assertEquals("POST",r.method)
            assertEquals(listOf("rest","v1","rpc","get_user_ratings_with_items"),r.path)
            assertEquals("""{"_user_id":"$owner"}""",r.body)
            assertEquals("51",r.query["limit"])
            assertEquals("created_at.desc,id.desc",r.query["order"])
            assertEquals("id,rated_id,score,comment,created_at,rater_display_name,rater_item_name",r.query["select"])
            val rows=if(calls++==0){assertNull(r.query["or"]); (51 downTo 1).map{rating(it)}}else {
                assertEquals("""(created_at.lt."2026-12-25T10:00:00+00:00",and(created_at.eq."2026-12-25T10:00:00+00:00",id.lt.00000000-0000-0000-0000-000000000002))""",r.query["or"])
                listOf(rating(1))
            }
            ApiResponse(200,rows.joinToString(",","[","]"))
        })
        val page=reader.receivedRatings(owner,null)
        assertEquals(50,page.rows.size);assertEquals("Pessoa",page.rows.first().raterName)
        assertEquals("Boa troca",page.rows.first().comment);assertNull(page.rows.first().itemName)
        val next=assertNotNull(page.next)
        val last=reader.receivedRatings(owner,next)
        assertEquals(1,last.rows.size);assertNull(last.next);assertEquals(2,calls)
    }
    @Test fun ratingsSheetRejectsForeignOwnerAndMalformedRowsWithoutPartialData()=runTest{
        var sends=0
        val otherReader=ProfileStatsReader(owner,ApiTransport{sends++;ApiResponse(200,"[]")})
        assertFailsWith<IllegalArgumentException>{otherReader.receivedRatings(other,null)}
        assertEquals(0,sends)
        for(rows in listOf(listOf(rating(4),rating(3,other)),listOf(rating(1,score="6")),listOf(rating(1),rating(1)))) {
            val reader=ProfileStatsReader(owner,ApiTransport{ApiResponse(200,rows.joinToString(",","[","]"))})
            assertFailsWith<IllegalStateException>{reader.receivedRatings(owner,null)}
        }
        assertFailsWith<IllegalArgumentException>{ProfileRatingCursor("bad,query",owner)}
    }
    @Test fun ratingsSheetEmptyAndFailedAreDistinct()=runTest{
        val empty=ProfileStatsReader(owner,ApiTransport{ApiResponse(200,"[]")}).receivedRatings(owner,null)
        assertTrue(empty.rows.isEmpty());assertNull(empty.next)
        val unavailable=ProfileStatsReader(owner,ApiTransport{ApiResponse(403,"[]")})
        assertFailsWith<IllegalStateException>{unavailable.receivedRatings(owner,null)}
    }
}
