package app.hypou.market

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.*

/**
 * Host-only synthetic fixture: real Java FileChannel locks in two OS processes.
 * The child is launched through the host JDK source launcher, not a Gradle
 * worker CLASSPATH, and never sees app data, credentials, or a network.
 * No app caller/wiring. This does not claim Android device or remote safety.
 */
class AndroidListingOwnerOperationCrossProcessTest {
    private fun id(n:Int)="00000000-0000-4000-8000-"+n.toString().padStart(12,'0')
    private val scope=ListingVideoScope("https://fixture.example.invalid",id(1),id(2))
    private fun lock(root:File) =
        File(File(File(root,"hypou-market-v1"),scope.owner),AndroidListingOwnerOperationGate.LOCK_NAME)

    private val childSource="""
        import java.io.RandomAccessFile;
        import java.nio.channels.FileLock;

        public final class HypouOwnerGateChild {
            public static void main(String[] args) throws Exception {
                if (args.length != 2 || !(args[1].equals("probe") || args[1].equals("hold"))) {
                    throw new IllegalArgumentException("fixture arguments");
                }
                try (RandomAccessFile handle = new RandomAccessFile(args[0], "rw")) {
                    FileLock lock = handle.getChannel().tryLock();
                    if (lock == null) {
                        System.out.println("BUSY");
                        System.out.flush();
                        return;
                    }
                    try {
                        if (args[1].equals("probe")) {
                            System.out.println("ACQUIRED");
                            System.out.flush();
                        } else {
                            System.out.println("HELD");
                            System.out.flush();
                            System.in.read();
                        }
                    } finally {
                        lock.release();
                    }
                }
            }
        }
    """.trimIndent()

    private fun <T> fixture(block:suspend (File,File)->T):T = runBlocking {
        val root=Files.createTempDirectory("listing-owner-cross-process-test").toFile()
        try {
            val source=File(root,"HypouOwnerGateChild.java")
            source.writeText(childSource)
            withTimeout(45_000){block(root,source)}
        } finally {
            check(root.deleteRecursively())
        }
    }

    /**
     * Keep creation+use+cleanup in a single lexical IO scope. Child startup may
     * use the JDK compiler locally (no Maven/Gradle/network). Cleanup is bounded
     * even on cancellation and kills only the exact Process just started.
     */
    private suspend fun <T> withChild(source:File,lock:File,mode:String,
        block:suspend (Process)->T):T = withContext(Dispatchers.IO) {
        val java=File(File(System.getProperty("java.home"),"bin"),"java")
        check(java.isFile && java.canExecute()){"Host Java launcher unavailable."}
        check(lock.isFile && lock.canonicalFile==lock.absoluteFile){"Synthetic gate inode missing."}
        check(mode=="probe" || mode=="hold")
        // The .java file selects source mode on JDK11+. Use the running host's
        // default feature level; stripped JRE images may omit older ct.sym releases.
        val process=ProcessBuilder(java.absolutePath,source.absolutePath,
            lock.absolutePath,mode).redirectErrorStream(true).start()
        try {
            block(process)
        } finally {
            withContext(NonCancellable+Dispatchers.IO) {
                if(process.isAlive)process.destroyForcibly()
                check(process.waitFor(5,TimeUnit.SECONDS)){"Synthetic child failed to exit."}
                process.outputStream.close()
                process.inputStream.close()
                process.errorStream.close()
            }
        }
    }

    /** Bound the handshake without a blocking read of an unfinished line. */
    private suspend fun line(process:Process):String=withTimeout(15_000) {
        val input=process.inputStream
        val bytes=ByteArrayOutputStream()
        while(true){
            if(input.available()>0){
                val byte=input.read()
                check(byte>=0){"Child output ended."}
                if(byte==10)return@withTimeout bytes.toString(Charsets.UTF_8.name()).trimEnd('\r')
                check(bytes.size()<512){"Unexpected child output length."}
                bytes.write(byte)
            } else {
                check(process.isAlive){"Fixture child exited before its lock receipt."}
                delay(10)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("No lock receipt")
    }

    private suspend fun exitedSuccessfully(process:Process) = withContext(Dispatchers.IO) {
        check(process.waitFor(5,TimeUnit.SECONDS)){"Fixture child did not exit."}
        assertEquals(0,process.exitValue())
    }

    @Test fun parentLeaseExcludesChildEvenAfterLocalContender()=fixture { root,source ->
        val a=AndroidListingOwnerOperationGate(root)
        val b=AndroidListingOwnerOperationGate(File(root,"."))
        val result=a.run(scope,30_000,{true}) { lease ->
            assertTrue(lease.isCurrent(scope))
            // If a contender opened/closed another same-process descriptor,
            // POSIX may drop the first OS lock; child probe detects that.
            assertEquals(ListingOwnerOperationResult.Busy,
                b.run(scope.copy(item=id(3)),1000,{true}){error("Busy callback")})
            withChild(source,lock(root),"probe"){child->
                assertEquals("BUSY",line(child))
                exitedSuccessfully(child)
            }
            assertTrue(lease.isCurrent(scope))
            "parent complete"
        }
        assertEquals(ListingOwnerOperationResult.Completed("parent complete"),result)
        // Same child can acquire on a later explicit probe after parent exits.
        withChild(source,lock(root),"probe"){child->
            assertEquals("ACQUIRED",line(child))
            exitedSuccessfully(child)
        }
    }

    @Test fun childLeaseExcludesParentAndProcessDeathReleasesStableInode()=fixture { root,source ->
        val gate=AndroidListingOwnerOperationGate(root)
        assertEquals(ListingOwnerOperationResult.Completed(1),gate.run(scope,1000,{true}){1})
        val stable=lock(root)
        withChild(source,stable,"hold"){child->
            assertEquals("HELD",line(child))
            assertEquals(ListingOwnerOperationResult.Busy,gate.run(scope,1000,{true}){error("Busy callback")})
            assertEquals(ListingOwnerOperationResult.Busy,
                gate.run(scope.copy(origin="https://other.invalid"),1000,{true}){error("Busy callback")})
            assertEquals(ListingOwnerOperationResult.Completed("other owner"),
                gate.run(scope.copy(owner=id(9)),1000,{true}){"other owner"})
            child.destroyForcibly()
            assertTrue(withContext(Dispatchers.IO){child.waitFor(5,TimeUnit.SECONDS)})
            assertFalse(child.isAlive)
            assertTrue(stable.isFile)
            assertEquals(ListingOwnerOperationResult.Completed("explicit reopen"),
                gate.run(scope,1000,{true}){"explicit reopen"})
        }
    }
}
