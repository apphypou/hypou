package app.hypou.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The non-exportable key is kept in AndroidKeyStore; ciphertext lives in noBackupFilesDir, not SharedPreferences. */
class AndroidSessionVault(context:Context, namespace:String, category:String):AccountVault {
    constructor(context:Context,namespace:String):this(context,namespace,"session")
    private val alias="hypou.native."+category+"."+namespace
    private val file=AtomicFile(File(context.noBackupFilesDir,"hypou-"+category+"-"+namespace+".vault"))
    init { require(category in setOf("session","fcm","chat-text"));require(namespace.matches(Regex("[A-Za-z0-9_-]{1,64}"))) }
    private fun key(create:Boolean):SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing=store.getKey(alias,null) as? SecretKey
        if(existing!=null)return existing
        check(create) { "Session unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    @Synchronized override fun load():String? {
        val data=try { file.openRead().use { it.readBytes() } } catch(e:FileNotFoundException) {return null}
        check(data.size in 30..(1024*1024) && data[0]==1.toByte()) { "Session unavailable" }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,data.copyOfRange(1,13)))
        cipher.updateAAD(alias.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(data,13,data.size-13).toString(Charsets.UTF_8)
    }
    @Synchronized override fun store(session:String?) {
        if(session==null){file.delete();check(!file.baseFile.exists());return}
        require(session.toByteArray(Charsets.UTF_8).size<1024*1024-32)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(alias.toByteArray(Charsets.UTF_8))
        val iv=cipher.iv;check(iv.size==12)
        val data=byteArrayOf(1)+iv+cipher.doFinal(session.toByteArray(Charsets.UTF_8))
        val output=file.startWrite()
        try { output.write(data);file.finishWrite(output) } catch(e:Exception){file.failWrite(output);throw e}
    }
}

/** Place callback verifiers in a distinct AndroidSessionVault scoped "<project>-pkce". */
class AndroidAccountPKCE:AccountPKCEFactory {
    override fun make():AccountPKCE {
        val raw=ByteArray(32).also{java.security.SecureRandom().nextBytes(it)}
        fun encoded(bytes:ByteArray)=android.util.Base64.encodeToString(bytes,android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        val verifier=encoded(raw)
        return AccountPKCE(verifier,encoded(java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))))
    }
}
class AndroidAccountPreferences(context:Context):AccountPreferences {
    private val prefs=context.getSharedPreferences("hypou-native-settings",Context.MODE_PRIVATE)
    override fun reminderDisabled()=prefs.getBoolean("hypou:disable-pending-resume",false)
    override fun setReminderDisabled(disabled:Boolean){check(prefs.edit().putBoolean("hypou:disable-pending-resume",disabled).commit())}
    override fun clearPendingProposal(){check(prefs.edit().remove("hypou:pending-like-item").commit())}
}
