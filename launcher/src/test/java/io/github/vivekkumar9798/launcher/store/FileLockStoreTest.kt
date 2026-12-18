package io.github.vivekkumar9798.launcher.store

import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PolicyFeature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileLockStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun store() = FileLockStore(File(folder.root, "lock"))

    private val full = StoredLock(
        LockPolicy(setOf("com.a.one", "com.a.two"), setOf("com.a.helper"), camera = false, usb = false),
        active = true,
        applied = setOf(LockStep.ALLOWED_APPS, LockStep.BLOCK_USB),
        permissions = setOf(AppPermission("com.a.one", "android.permission.CAMERA")),
    )

    @Test
    fun `starts empty`() {
        assertEquals(StoredLock(), store().lock)
        assertNull(store().pin)
    }

    @Test
    fun `lock survives a new store`() {
        store().lock = full
        assertEquals(full, store().lock)
    }

    @Test
    fun `every feature switch is saved separately`() {
        val base = LockPolicy()
        val policies = listOf(base) + PolicyFeature.entries.map { it.set(base, false) }
        for (policy in policies) {
            store().lock = StoredLock(policy)
            assertEquals(policy, store().lock.policy)
        }
    }

    @Test
    fun `switches missing from a file saved by an older version stay usable`() {
        store().lock = StoredLock(LockPolicy(camera = false), active = true)
        val file = File(folder.root, "lock/lock.properties")
        val newKeys = listOf("installApps", "sms", "location", "sdCard")
        file.writeText(file.readLines().filterNot { line -> newKeys.any { line.startsWith("$it=") } }.joinToString("\n"))
        assertEquals(LockPolicy(camera = false), store().lock.policy)
    }

    @Test
    fun `lock can be emptied again`() {
        store().lock = full
        store().lock = StoredLock()
        assertEquals(StoredLock(), store().lock)
    }

    @Test
    fun `PIN survives a new store and can be removed`() {
        val record = PinRecord("PBKDF2WithHmacSHA256", 1000, "c2FsdA==", "aGFzaA==", 3, 42)
        store().pin = record
        assertEquals(record, store().pin)
        store().pin = null
        assertNull(store().pin)
    }

    @Test
    fun `a step saved by a newer version is ignored`() {
        store().lock = full
        val file = File(folder.root, "lock/lock.properties")
        file.writeText(file.readText().replace("BLOCK_USB", "BLOCK_SOMETHING_NEW"))
        assertEquals(setOf(LockStep.ALLOWED_APPS), store().lock.applied)
    }
}
