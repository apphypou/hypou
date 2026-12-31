package app.hypou.comms

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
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
    private val video="AAAAHGZ0eXBpc29tAAACAGlzb21pc28ybXA0MQAAAAhmcmVlAAABA21kYXQAAAGzABAHAAABthMIjCo2wNoRjbb9AADIRhUbYG0Ixtt+AAABtleEEMYVG2BtCIY22/cAAMgGMKjbA2hEMbbfvwAAAbZbBBDGFRtgbQiGNtv3AADIBjCo2wNoRDG2378AAAG2X4QQxhUbYG0Ihjbb9wAAyAYwqNsDaEQxtt+/AAABtmmCCGMKjbA2hEMbbfsAAMgGMKjbA2hEMbbfvwAAAbZXhBDGFRtgbQiGNtv3AADIBjCo2wNoRDG2378AAAG2WwQQxhUbYG0Ihjbb9wAAyAYwqNsDaEQxtt+/AAABtl+EEMYVG2BtCIY22/cAAMgGMKjbA2hEMbbfvwAAA2Ntb292AAAAbG12aGQAAAAAAAAAAAAAAAAAAAPoAAAH0AABAAABAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACAAACjnRyYWsAAABcdGtoZAAAAAMAAAAAAAAAAAAAAAEAAAAAAAAH0AAAAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAEAAAAAAIAAAACAAAAAAACRlZHRzAAAAHGVsc3QAAAAAAAAAAQAAB9AAAAAAAAEAAAAAAgZtZGlhAAAAIG1kaGQAAAAAAAAAAAAAAAAAAEAAAACAAFXEAAAAAAAtaGRscgAAAAAAAAAAdmlkZQAAAAAAAAAAAAAAAFZpZGVvSGFuZGxlcgAAAAGxbWluZgAAABR2bWhkAAAAAQAAAAAAAAAAAAAAJGRpbmYAAAAcZHJlZgAAAAAAAAABAAAADHVybCAAAAABAAABcXN0YmwAAADZc3RzZAAAAAAAAAABAAAAyW1wNHYAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAIAAgAEgAAABIAAAAAAAAAAEKTGF2YyBtcGVnNAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAY//8AAABPZXNkcwAAAAADgICAPgABAASAgIAwIBEAAAAAAw1AAAAD7AWAgIAeAAABsAEAAAG1iRMAAAEAAAABIADEjYgAJQEEBBRDBoCAgAECAAAAEHBhc3AAAAABAAAAAQAAABRidHJ0AAAAAAADDUAAAAPsAAAAGHN0dHMAAAAAAAAAAQAAAAgAABAAAAAAFHN0c3MAAAAAAAAAAQAAAAEAAAAcc3RzYwAAAAAAAAABAAAAAQAAAAgAAAABAAAANHN0c3oAAAAAAAAAAAAAAAgAAAAiAAAAHwAAAB8AAAAfAAAAHwAAAB8AAAAfAAAAHwAAABRzdGNvAAAAAAAAAAEAAAAsAAAAYXVkdGEAAABZbWV0YQAAAAAAAAAhaGRscgAAAAAAAAAAbWRpcmFwcGwAAAAAAAAAAAAAAAAsaWxzdAAAACSpdG9vAAAAHGRhdGEAAAABAAAAAExhdmY2MS43LjEwMw=="
    private fun expected(encoded:String,sha:String):ByteArray{
        val b=Base64.decode(encoded,Base64.NO_WRAP)
        assertEquals(sha,MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)})
        return b
    }
    private fun visiblePlayer(media:ChatPrivatePlayback){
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
        ui.waitUntil(6000){bytes.all{it==0.toByte()}}
        ui.onNodeWithText("Fechar").assertDoesNotExist()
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
        val b=expected(video,"9e80cad9c67db00f213e16bd30aa7e70c116a8cabb45cfbc48cea1ed9b67eebf")
        val media=ChatPrivatePlayback("video","video/mp4",b,{true},{true})
        visiblePlayer(media);waitPlay()
        ui.onNodeWithText("Reproduzir").performClick()
        ui.onNodeWithText("Pausar").assertExists()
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
        ui.waitUntil(6000){b.all{it==0.toByte()}}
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
        var shown by mutableStateOf<ChatPrivatePlayback?>(old)
        ui.setContent{shown?.let{p->key(p){PlayPrivateMedia(p){if(shown===p)shown=null}}}}
        ui.waitUntil(6000){ui.onAllNodesWithContentDescription("Foto da conversa").fetchSemanticsNodes().isNotEmpty()}
        ui.runOnIdle{shown=replacement}
        ui.waitUntil(6000){oldBytes.all{it==0.toByte()} && ui.onAllNodesWithContentDescription("Foto da conversa").fetchSemanticsNodes().isNotEmpty()}
        ui.runOnIdle{assertSame(replacement,shown);assertTrue(newBytes.any{it!=0.toByte()})}
        closeAndWipe(newBytes)
    }
}
