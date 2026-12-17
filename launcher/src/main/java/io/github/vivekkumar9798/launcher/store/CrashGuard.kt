package io.github.vivekkumar9798.launcher.store

import java.io.File
import java.io.IOException

/** Notices when the home screen keeps crashing, so that a simpler screen can take its place. */
internal class CrashGuard(private val file: File, private val uptimeMillis: () -> Long) {
    /** Stays true until [clear] or a restart of the phone. */
    val isLooping: Boolean
        get() = times().size >= LIMIT

    /** Runs while the app is crashing, so it must not throw. */
    fun record() {
        val now = uptimeMillis()
        val recent = times().filter { now - it <= WINDOW_MILLIS } + now
        try {
            file.parentFile?.mkdirs()
            file.writeText(recent.joinToString("\n"))
        } catch (_: IOException) {
            // Without the record the home screen simply starts again.
        }
    }

    fun clear() {
        file.delete()
    }

    /** Times later than now are from before a restart. */
    private fun times(): List<Long> = try {
        file.readLines().mapNotNull(String::toLongOrNull).filter { it <= uptimeMillis() }
    } catch (_: IOException) {
        emptyList()
    }

    private companion object {
        const val LIMIT = 3
        const val WINDOW_MILLIS = 60_000L
    }
}
