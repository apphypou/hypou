package app.hypou.market

import app.hypou.shared.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class MarketVideoPreviewTest {
    private val base=MarketTest(); private val me=base.owner; private val item=base.item
    private val origin="https://fixture.invalid"; private val path="$me/$item/${base.photo}.mp4"
    private val raw="$origin/functions/v1/item-media/item-videos/$path"
    private val sig="/object/sign/item-videos/$path?token=abc.def-9_xyz"
    private fun video(link:String=raw,owner:String=me,id:String=item)=mapOf("id" to base.attempt,"user_id" to owner,"item_id" to id,"video_url" to link)
    private fun row(v:Any?=video())=mapOf("id" to item,"user_id" to me,"status" to "active","deleted_at" to null,"item_videos" to v)
    private fun signed(p:String=path,url:String=sig)=mapOf("path" to p,"signedURL" to url)
    @Test fun validSourceAndReceiptProduceOnlyShortLivedSameOriginPlayback()=runBlocking {
        for(v in listOf(video(),listOf(video("$origin/storage/v1/object/public/item-videos/$path")))){
            val ops=mutableListOf<MarketRequest>()
            val service=RemoteMarketplace(me,origin,MarketTransport{q->ops+=q
                when(q.method){
                    "GET"->{assertEquals("eq.$me",q.query["user_id"]);assertEquals("eq.$item",q.query["id"]);assertEquals("rest/v1/items",q.path);MarketReply(200,listOf(row(v)))}
                    "POST"->{assertEquals("storage/v1/object/sign/item-videos",q.path);assertEquals(mapOf("expiresIn" to 600,"paths" to listOf(path)),q.body);MarketReply(200,listOf(signed()))}
                    else->error("Unexpected operation")
                }
            })
            assertTrue(ops.isEmpty());assertEquals("$origin/storage/v1$sig",service.videoPreview(item));assertEquals(listOf("GET","POST"),ops.map{it.method})
        }
    }
    @Test fun noVideoIsNotAnAuthenticationOrBackendFailure()=runBlocking{
        for(v in listOf(null,emptyList<Any>())){val ops=mutableListOf<String>()
            assertNull(RemoteMarketplace(me,origin,MarketTransport{ops+=it.method;MarketReply(200,listOf(row(v)))}).videoPreview(item))
            assertEquals(listOf("GET"),ops)
        }
        for(reply in listOf(MarketReply(403),MarketReply(503),MarketReply(200),MarketReply(200,listOf(row()-"item_videos")),MarketReply(200,listOf(row(listOf(video(),video())))))){
            val ops=mutableListOf<String>();assertFails{RemoteMarketplace(me,origin,MarketTransport{ops+=it.method;reply}).videoPreview(item)}
            assertEquals(listOf("GET"),ops)
        }
    }
    @Test fun rejectsForeignRowsAndUntrustedMediaBeforeSigning()=runBlocking {
        for(r in listOf(row()+("user_id" to base.target),row()+("id" to base.target),row()+("deleted_at" to "2026-12-01"),
            row(video(owner=base.target)),row(video(id=base.target)),row(video(raw.replace(me,base.target))),
            row(video(raw.replace(item,base.target))),row(video(raw.replace("fixture.invalid","other.invalid"))),
            row(video(raw+"?token=bad")),row(video(raw.replace(".mp4","/../else.mp4"))))){
            val ops=mutableListOf<String>();assertFails{RemoteMarketplace(me,origin,MarketTransport{ops+=it.method;MarketReply(200,listOf(r))}).videoPreview(item)};assertEquals(listOf("GET"),ops)
        }
    }
    @Test fun onlyMatchedSignerReceiptIsUsable()=runBlocking{
        for(bad in listOf(MarketReply(403),MarketReply(500),MarketReply(200),MarketReply(200,listOf(signed(),signed())),
            MarketReply(200,listOf(signed(p=path.replace(item,base.target)))), MarketReply(200,listOf(signed(url="https://other.invalid/file"))),
            MarketReply(200,listOf(signed(url=sig+"&redirect=https://other.invalid"))))){
            val ops=mutableListOf<String>();assertFails{RemoteMarketplace(me,origin,MarketTransport{ops+=it.method;if(it.method=="GET")MarketReply(200,listOf(row()))else bad}).videoPreview(item)}
            assertEquals(listOf("GET","POST"),ops)
        }
    }
    @Test fun typedTransportAllowsOnlyOneOwnedShortLivedVideoSignature()=runBlocking{
        val sent=mutableListOf<ApiRequest>()
        val gate=A1MarketTransport(me,ApiTransport{sent+=it;ApiResponse(200,"[]")},MarketBinaryGateway{error("no upload")})
        val request=MarketRequest("POST","storage/v1/object/sign/item-videos",body=mapOf("expiresIn" to 600,"paths" to listOf(path)))
        for(q in listOf(request.copy(method="DELETE"),request.copy(query=mapOf("upsert" to "true")),request.copy(body=mapOf("expiresIn" to 3600,"paths" to listOf(path))),
            request.copy(body=mapOf("expiresIn" to 600,"paths" to listOf(path,path))),request.copy(body=mapOf("expiresIn" to 600,"paths" to listOf(path.replace(me,base.target)))))){
            assertFails{gate.send(q)}
        }
        assertTrue(sent.isEmpty())
        for(ext in listOf("mp4","mov","webm","m4v")){gate.send(request.copy(body=mapOf("expiresIn" to 600,"paths" to listOf(path.substringBeforeLast('.')+"."+ext))))}
        assertEquals(4,sent.size);assertTrue(sent.all{it.authenticated && it.method=="POST" && it.path==request.path.split('/')})
    }
}
