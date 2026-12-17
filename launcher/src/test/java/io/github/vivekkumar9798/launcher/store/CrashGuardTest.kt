package io.github.vivekkumar9798.launcher.store

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashGuardTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var file: File
    private var now = 500_000L

    /** A new object every time, because a crash ends the process. */
    private val guard get() = CrashGuard(file) { now }

    @Before
    fun setUp() {
        file = File(folder.root, "not/created/yet/crashes")
    }

    private fun crash(afterSeconds: Int) {
        now += afterSeconds * 1000L
        guard.record()
    }

    @Test
    fun `three crashes within a minute are a loop`() {
        crash(0)
        crash(20)
        assertFalse(guard.isLooping)
        crash(20)
        assertTrue(guard.isLooping)
    }

    @Test
    fun `slow crashes are not a loop`() {
        crash(0)
        crash(40)
        crash(40)
        assertFalse(guard.isLooping)
    }

    @Test
    fun `a loop does not end by waiting`() {
        repeat(3) { crash(1) }
        now += 3_600_000
        assertTrue(guard.isLooping)
    }

    @Test
    fun `clearing or restarting the phone gives the home screen another chance`() {
        repeat(3) { crash(1) }
        guard.clear()
        assertFalse(guard.isLooping)
        repeat(3) { crash(1) }
        now = 10_000
        assertFalse(guard.isLooping)
    }

    @Test
    fun `an unreadable file is not a loop and does not stop recording`() {
        file.parentFile!!.mkdirs()
        file.writeText("not a number")
        assertFalse(guard.isLooping)
        repeat(3) { crash(1) }
        assertTrue(guard.isLooping)
    }
}
