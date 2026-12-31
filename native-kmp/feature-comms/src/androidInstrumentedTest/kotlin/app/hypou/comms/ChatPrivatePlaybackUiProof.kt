package app.hypou.comms

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Local generated media only. Silent AAC and solid blue MPEG4 authored
 * specifically for this test; no network, provider, private user file,
 * microphone or camera. Emulated native decoder and view are exercised. */
class ChatPrivatePlaybackUiProof {
    @get:Rule val ui=createComposeRule()
    private val audio="AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAAAhmcmVlAAABaG1kYXQBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHARggBwEYIAcBGCAHAAADDm1vb3YAAABsbXZoZAAAAAAAAAAAAAAAAAAAA+gAAAfQAAEAAAEAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAI5dHJhawAAAFx0a2hkAAAAAwAAAAAAAAAAAAAAAQAAAAAAAAfQAAAAAAAAAAAAAAABAQAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAJGVkdHMAAAAcZWxzdAAAAAAAAAABAAAH0AAABAAAAQAAAAABsW1kaWEAAAAgbWRoZAAAAAAAAAAAAAAAAAAArEQAAVyIVcQAAAAAAC1oZGxyAAAAAAAAAABzb3VuAAAAAAAAAAAAAAAAU291bmRIYW5kbGVyAAAAAVxtaW5mAAAAEHNtaGQAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAASBzdGJsAAAAfnN0c2QAAAAAAAAAAQAAAG5tcDRhAAAAAAAAAAEAAAAAAAAAAAABABAAAAAArEQAAAAAADZlc2RzAAAAAAOAgIAlAAEABICAgBdAFQAAAAAAfQAAAAVvBYCAgAUSCFblAAaAgIABAgAAABRidHJ0AAAAAAAAfQAAAAVvAAAAIHN0dHMAAAAAAAAAAgAAAFcAAAQAAAAAAQAAAIgAAAAcc3RzYwAAAAAAAAABAAAAAQAAAFgAAAABAAAAFHN0c3oAAAAAAAAABAAAAFgAAAAUc3RjbwAAAAAAAAABAAAALAAAABpzZ3BkAQAAAHJvbGwAAAACAAAAAf//AAAAHHNiZ3AAAAAAcm9sbAAAAAEAAABYAAAAAQAAAGF1ZHRhAAAAWW1ldGEAAAAAAAAAIWhkbHIAAAAAAAAAAG1kaXJhcHBsAAAAAAAAAAAAAAAALGlsc3QAAAAkqXRvbwAAABxkYXRhAAAAAQAAAABMYXZmNjEuNy4xMDM="
    private val video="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"
    private fun expected(encoded:String,sha:String):ByteArray{
        val b=Base64.decode(encoded,Base64.NO_WRAP)
        assertEquals(sha,MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)})
        return b
    }
    private fun visiblePlayer(media:ChatPrivatePlayback){
        assertTrue("Previous exact native player must be released before viewer mount",ChatNativePlaybackProcess.fence.available())
        var open by mutableStateOf(true)
        ui.setContent{if(open)PlayPrivateMedia(media){open=false}}
    }
    private fun waitPlay(){
        ui.waitUntil(10000){ui.onAllNodesWithText("Reproduzir").fetchSemanticsNodes().any{
            !it.config.contains(SemanticsProperties.Disabled)
        }}
        ui.onNodeWithText("Pausar").assertDoesNotExist()
    }
    private fun closeAndWipe(bytes:ByteArray){
        ui.onNodeWithText("Fechar").performClick()
        try{
            ui.waitUntil(6000){bytes.all{it==0.toByte()} && ChatNativePlaybackProcess.fence.available()}
        }catch(e:ComposeTimeoutException){
            assertTrue("Viewer still owns retired bytes",bytes.all{it==0.toByte()})
            assertTrue("Exact native release remains held",ChatNativePlaybackProcess.fence.available())
            throw e
        }
        ui.onNodeWithText("Fechar").assertDoesNotExist()
        assertTrue("Viewer close must confirm native release as well as wipe",ChatNativePlaybackProcess.fence.available())
    }
    @Test fun generatedSilentAudioPreparesLocallyPlaysOnlyOnExplicitTapAndReleasesOwnedBuffer(){
        val b=expected(audio,"9d3a6229a3118151b38aa5b88933f2b44bbad3f4621d9eff746ddf543769c7e9")
        val media=ChatPrivatePlayback("audio","audio/mp4",b,{true},{true})
        visiblePlayer(media);waitPlay()
        assertTrue(b.any{it!=0.toByte()})
        ui.onNodeWithText("Reproduzir").performClick()
        ui.onNodeWithText("Pausar").assertExists()
        closeAndWipe(b)
    }
    @Test fun generatedColorVideoUsesLocalSurfaceAndReleasesAfterExplicitPlayback(){
        val b=expected(video,"24fca5c82ec54a33937e31a900e878312c6edea3f66721d64a4c9b22be21b0cb")
        val media=ChatPrivatePlayback("video","video/mp4",b,{true},{true})
        visiblePlayer(media);waitPlay()
        ui.onNodeWithTag("comms.media.fullscreen").assertExists()
        val surface=ui.onNodeWithTag("comms.media.video-surface").fetchSemanticsNode().boundsInRoot
        val play=ui.onNodeWithText("Reproduzir").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Native surface has no visible layout",surface.width>0f && surface.height>0f)
        assertTrue("Playback control has no visible layout",play.width>0f && play.height>0f)
        assertTrue("Native video surface and playback control overlap",surface.bottom<=play.top)
        ui.onNodeWithText("Reproduzir").performClick()
        // The neutral ten-second fixture keeps the actual media clock alive
        // through the asynchronous native start and first Compose redraw.
        // Never accept a failed prepare/start or missing Pause state.
        try{
            ui.waitUntil(5000){
                check(ui.onAllNodesWithText("Não foi possível abrir a mídia.").fetchSemanticsNodes().isEmpty()){
                    "Generated local video reported playback failure"
                }
                ui.onAllNodesWithText("Pausar").fetchSemanticsNodes().size==1
            }
        }catch(e:ComposeTimeoutException){
            val config=ui.onAllNodesWithTag("comms.media.playback-control").fetchSemanticsNodes().singleOrNull()?.config
            val state=if(config!=null && config.contains(SemanticsProperties.StateDescription))config[SemanticsProperties.StateDescription] else null
            val known=setOf("Preparando mídia","Reprodução pronta","Comando de reprodução recebido",
                "Comando indisponível","Reprodução pausada","Reprodução iniciada","Reprodução concluída","Falha na reprodução")
            throw AssertionError("Explicit video Pause state not observed; "+(state?.takeIf{it in known}?:"control unavailable"),e)
        }
        ui.onNodeWithText("Pausar").assertExists()
        ui.onNodeWithTag("comms.media.playback-control").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Reprodução iniciada"))
        closeAndWipe(b)
    }
    @Test fun generatedImageDecodedLocallyAndRetiredOnClose(){
        val image=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
        val b=try{
            image.eraseColor(0xff325588.toInt())
            ByteArrayOutputStream().use{out->check(image.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()}
        }finally{image.recycle()}
        visiblePlayer(ChatPrivatePlayback("image","image/jpeg",b,{true},{true}))
        ui.waitUntil(6000){ui.onAllNodesWithContentDescription("Foto da conversa").fetchSemanticsNodes().isNotEmpty()}
        closeAndWipe(b)
    }
    @Test fun revokedLocalCredentialClosesExactPreparedPayloadWithoutStartingPlayback(){
        val b=expected(audio,"9d3a6229a3118151b38aa5b88933f2b44bbad3f4621d9eff746ddf543769c7e9")
        val local=AtomicBoolean(true)
        visiblePlayer(ChatPrivatePlayback("audio","audio/mp4",b,{true},{local.get()}))
        waitPlay()
        local.set(false)
        try{
            ui.waitUntil(6000){b.all{it==0.toByte()} && ChatNativePlaybackProcess.fence.available()}
        }catch(e:ComposeTimeoutException){
            assertTrue("Revoked viewer still owns retired bytes",b.all{it==0.toByte()})
            assertTrue("Revoked viewer native release remains held",ChatNativePlaybackProcess.fence.available())
            throw e
        }
        ui.onNodeWithText("Reproduzir").assertDoesNotExist()
    }

    @Test fun retiredViewerCallbackCannotCloseOrWipeReplacementPayload(){
        val bitmap=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888)
        val template=try{
            bitmap.eraseColor(0xff426699.toInt())
            ByteArrayOutputStream().use{out->check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()}
        }finally{bitmap.recycle()}
        val oldBytes=template.copyOf();val newBytes=template.copyOf();template.fill(0)
        val old=ChatPrivatePlayback("image","image/jpeg",oldBytes,{true},{true})
        val replacement=ChatPrivatePlayback("image","image/jpeg",newBytes,{true},{true})
        assertTrue("Previous exact native player must be released before image replacement",ChatNativePlaybackProcess.fence.available())
        var shown by mutableStateOf<ChatPrivatePlayback?>(old)
        ui.setContent{shown?.let{p->key(p){PlayPrivateMedia(p){if(shown===p)shown=null}}}}
        try{
            ui.waitUntil(6000){ui.onAllNodesWithContentDescription("Foto da conversa").fetchSemanticsNodes().isNotEmpty()}
        }catch(e:ComposeTimeoutException){
            assertTrue("Initial image blocked by held native player",ChatNativePlaybackProcess.fence.available())
            assertTrue("Initial generated image reported viewer failure",ui.onAllNodesWithText("Não foi possível abrir a mídia.").fetchSemanticsNodes().isEmpty())
            throw AssertionError("Initial generated image did not become visible",e)
        }
        ui.runOnIdle{shown=replacement}
        try{
            ui.waitUntil(6000){oldBytes.all{it==0.toByte()} && ui.onAllNodesWithContentDescription("Foto da conversa").fetchSemanticsNodes().isNotEmpty()}
        }catch(e:ComposeTimeoutException){
            assertTrue("Retired original image bytes were not wiped",oldBytes.all{it==0.toByte()})
            assertTrue("Replacement image blocked by held native player",ChatNativePlaybackProcess.fence.available())
            assertTrue("Replacement generated image reported viewer failure",ui.onAllNodesWithText("Não foi possível abrir a mídia.").fetchSemanticsNodes().isEmpty())
            throw AssertionError("Replacement generated image did not become visible",e)
        }
        ui.runOnIdle{assertSame(replacement,shown);assertTrue(newBytes.any{it!=0.toByte()});assertFalse(old.current());assertTrue(replacement.current())}
        closeAndWipe(newBytes)
    }

    @Test fun fullscreenPhotoPinchChangesRealZoomAndKeepsExplicitClose(){
        val image=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888)
        val b=try{
            image.eraseColor(0xff325588.toInt())
            ByteArrayOutputStream().use{out->check(image.compress(Bitmap.CompressFormat.JPEG,90,out));out.toByteArray()}
        }finally{image.recycle()}
        visiblePlayer(ChatPrivatePlayback("image","image/jpeg",b,{true},{true}))
        ui.waitUntil(6000){ui.onAllNodesWithTag("comms.media.zoom-image").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithTag("comms.media.fullscreen").assertExists()
        val zoom=ui.onNodeWithTag("comms.media.zoom-image")
        zoom.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"Zoom 100%"))
        zoom.performTouchInput {
            val c=center
            down(0,c-Offset(25f,0f));down(1,c+Offset(25f,0f))
            moveTo(0,c-Offset(90f,0f));moveTo(1,c+Offset(90f,0f))
            up(0);up(1)
        }
        ui.waitUntil(5000){ui.onAllNodesWithTag("comms.media.zoom-image").fetchSemanticsNodes().any{
            it.config[SemanticsProperties.StateDescription]!="Zoom 100%"
        }}
        ui.onNodeWithText("Fechar").assertIsEnabled()
        closeAndWipe(b)
    }
}
