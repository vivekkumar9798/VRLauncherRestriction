package io.github.vivekkumar9798.launcher.store

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockStep
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Storage and PIN hashing on real Android, where the crypto provider and file system differ from the JVM. */
@RunWith(AndroidJUnit4::class)
class LockStorageOnDeviceTest {
    private val directory =
        File(InstrumentationRegistry.getInstrumentation().targetContext.noBackupFilesDir, "lock-test")

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun lockSurvivesANewStore() {
        val lock = StoredLock(LockPolicy(setOf("com.a.one"), camera = false), true, setOf(LockStep.ALLOWED_APPS))
        FileLockStore(directory).lock = lock
        assertEquals(lock, FileLockStore(directory).lock)
    }

    @Test
    fun pinIsCheckedAfterANewStore() {
        PinVault(FileLockStore(directory)) { 1_000 }.create("1234")
        val vault = PinVault(FileLockStore(directory)) { 1_000 }
        assertEquals(PinResult.Wrong(0), vault.verify("4321"))
        val start = SystemClock.elapsedRealtime()
        assertEquals(PinResult.Correct, vault.verify("1234"))
        Log.i("VRLauncherTest", "PIN check took ${SystemClock.elapsedRealtime() - start} ms")
    }
}
