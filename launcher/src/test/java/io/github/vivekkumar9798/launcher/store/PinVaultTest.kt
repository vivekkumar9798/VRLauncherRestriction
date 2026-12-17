package io.github.vivekkumar9798.launcher.store

import io.github.vivekkumar9798.launcher.engine.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PinVaultTest {
    private val store = MemoryStore()
    private var now = 1_000L
    private val vault = PinVault(store) { now }

    private fun fail(times: Int) = repeat(times) { vault.verify("0000") }

    @Test
    fun `accepts the right PIN and rejects a wrong one`() {
        vault.create("1234")
        assertEquals(PinResult.Wrong(0), vault.verify("4321"))
        assertEquals(PinResult.Correct, vault.verify("1234"))
    }

    @Test
    fun `reports when no PIN is set`() {
        assertFalse(vault.isSet)
        assertEquals(PinResult.NotSet, vault.verify("1234"))
    }

    @Test
    fun `rejects PINs that are not 4 to 12 digits`() {
        for (bad in listOf("", "123", "1234567890123", "12a4", "१२३४")) {
            assertThrows(bad, IllegalArgumentException::class.java) { vault.create(bad) }
        }
    }

    @Test
    fun `an existing PIN cannot be overwritten`() {
        vault.create("1234")
        assertThrows(IllegalStateException::class.java) { vault.create("9999") }
        assertEquals(PinResult.Correct, vault.verify("1234"))
    }

    @Test
    fun `the same PIN is stored differently each time and never in plain text`() {
        vault.create("1234")
        val first = store.pin!!
        vault.clear()
        vault.create("1234")
        assertNotEquals(first.hash, store.pin!!.hash)
        assertFalse(first.toString().contains("1234,"))
    }

    @Test
    fun `fifth wrong PIN starts a wait that blocks even the right PIN`() {
        vault.create("1234")
        fail(4)
        assertEquals(PinResult.Wrong(30_000), vault.verify("0000"))
        now += 10_000
        assertEquals(PinResult.Wait(20_000), vault.verify("1234"))
        now += 20_000
        assertEquals(PinResult.Correct, vault.verify("1234"))
    }

    @Test
    fun `the wait doubles and stops growing at one hour`() {
        vault.create("1234")
        fail(5)
        val waits = List(9) {
            now += 3_600_000
            (vault.verify("0000") as PinResult.Wrong).waitMillis
        }
        assertEquals(listOf(60L, 120, 240, 480, 960, 1920, 3600, 3600, 3600).map { it * 1000 }, waits)
    }

    @Test
    fun `a correct PIN resets the count`() {
        vault.create("1234")
        fail(4)
        vault.verify("1234")
        assertEquals(PinResult.Wrong(0), vault.verify("0000"))
    }

    @Test
    fun `restarting the phone does not skip the wait`() {
        now = 500_000
        vault.create("1234")
        fail(5)
        now = 2_000
        assertEquals(PinResult.Wait(30_000), vault.verify("1234"))
        now += 30_000
        assertEquals(PinResult.Correct, vault.verify("1234"))
    }

    @Test
    fun `clear removes the PIN`() {
        vault.create("1234")
        assertTrue(vault.isSet)
        vault.clear()
        assertFalse(vault.isSet)
    }
}
