package app.hypou.explore

import app.hypou.shared.*
import kotlin.test.*
import kotlinx.coroutines.*

class ExploreVideoTest {
    private val id="10000000-0000-4000-8000-000000000001"
    private fun candidate(videos:String):ExploreAd {
        val photo="https://cdn.example/photo"
        val row="""{"id":"$id","user_id":"$id","name":"Vídeo","category":"Livros","market_value":1,
        "item_images":[{"position":0,"image_url":"$photo"}],"item_videos":$videos}"""
        val port=ExploreReadPort(ApiTransport{ require(it.query.getValue("select").contains("item_videos(video_url,thumbnail_url)"));ApiResponse(200,"[$row]") },
            null, CoroutineScope(Dispatchers.Unconfined),listOf("https://cdn.example"))
        var result:ExploreBatch?=null
        port.page(ExploreCriteria(),null,{result=it},{fail()})
        return result!!.items.single()
    }
    @Test fun firstClipFallbackMatchesLegacyLastPhoto() {
        val source="https://cdn.example/one"
        assertEquals(ExploreVideo(source,"https://cdn.example/photo"),
            candidate("""[{"video_url":"$source"},{"video_url":"https://cdn.example/two"}]""").video)
        assertEquals("https://cdn.example/poster",candidate("""[{"video_url":"$source","thumbnail_url":"https://cdn.example/poster"}]""").video?.poster)
    }
    @Test fun unsafeOrAbsentClipsDoNotTurnFeedIntoRemotePlayer() {
        for(source in listOf("https://cdn.example.evil/clip","http://cdn.example/clip","file:///clip"))
            assertNull(candidate("""[{"video_url":"$source"}]""").video)
        assertNull(candidate("[]").video)
    }
}
