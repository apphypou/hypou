package app.hypou.nativepreview

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.hypou.account.AndroidSessionVault
import app.hypou.comms.AndroidChatTextJournal
import app.hypou.comms.PendingSend
import app.hypou.comms.androidChatTextScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyStore
import java.util.UUID

/** Actual AndroidKeyStore + noBackup encrypted file, synthetic private proof namespace. */
@RunWith(AndroidJUnit4::class)
class AndroidChatTextVaultProof {
    @Test fun attemptedTextIsEncryptedAndBoundAcrossNewVaultInstance()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val namespace="proof-"+UUID.randomUUID().toString()
        val owner="00000000-0000-4000-8000-000000000001"
        val thread="00000000-0000-4000-8000-000000000002"
        val request="00000000-0000-4000-8000-000000000003"
        val sid="00000000-0000-4000-8000-000000000004"
        val changed="00000000-0000-4000-8000-000000000005"
        val pending=PendingSend(owner,thread,request,"Fixture private attempted text")
        val scope=androidChatTextScope("https://fixture.example.invalid",owner,sid)
        val next=androidChatTextScope("https://fixture.example.invalid",owner,changed)
        val vault=AndroidSessionVault(context,namespace,"chat-text")
        val file=File(context.noBackupFilesDir,"hypou-chat-text-$namespace.vault")
        try{
            val journal=AndroidChatTextJournal(vault::load,vault::store)
            val epoch=checkNotNull(journal.admit(scope,journal.generation()))
            assertTrue(journal.retain(scope,epoch,pending));assertTrue(file.isFile)
            val bytes=file.readBytes();assertTrue(bytes.size>30)
            val visible=bytes.toString(Charsets.ISO_8859_1)
            assertFalse(visible.contains(pending.content));assertFalse(visible.contains(owner));assertFalse(visible.contains(sid))
            val secondVault=AndroidSessionVault(context,namespace,"chat-text")
            val second=AndroidChatTextJournal(secondVault::load,secondVault::store)
            val same=checkNotNull(second.admit(scope,second.generation()))
            assertEquals(pending,second.load(scope,same,thread))
            val newEpoch=checkNotNull(second.admit(next,second.generation()))
            assertNull(second.load(next,newEpoch,thread));assertFalse(file.exists())
        }finally{
            vault.store(null)
            KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry("hypou.native.chat-text.$namespace")}
        }
    }
}
