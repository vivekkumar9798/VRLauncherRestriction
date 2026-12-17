package io.github.vivekkumar9798.launcher.store

import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockStep
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Properties

/**
 * Keeps the lock and the PIN in two small files.
 *
 * Pass a directory inside `noBackupFilesDir`: a backup restored on another phone must not carry
 * over a lock that was never applied there.
 */
internal class FileLockStore(private val directory: File) : LockStore {
    private val lockFile = File(directory, "lock.properties")
    private val pinFile = File(directory, "pin.properties")

    override var lock: StoredLock
        get() {
            val saved = read(lockFile) ?: return StoredLock()
            return StoredLock(
                policy = if (saved.flag(HAS_POLICY)) saved.toPolicy() else null,
                active = saved.flag(ACTIVE),
                applied = saved.names(APPLIED).mapNotNullTo(mutableSetOf()) { name ->
                    LockStep.entries.find { it.name == name }
                },
                permissions = saved.names(PERMISSIONS).mapTo(mutableSetOf()) {
                    AppPermission(it.substringBefore(' '), it.substringAfter(' '))
                },
            )
        }
        set(value) = write(lockFile) {
            set(HAS_POLICY, value.policy != null)
            set(ACTIVE, value.active)
            set(APPLIED, value.applied.joinToString(",") { it.name })
            set(PERMISSIONS, value.permissions.joinToString(",") { "${it.packageName} ${it.permission}" })
            value.policy?.let { policy ->
                set(ALLOWED, policy.allowedApps.joinToString(","))
                set(HELPERS, policy.helperApps.joinToString(","))
                set(CAMERA, policy.camera)
                set(BLUETOOTH, policy.bluetooth)
                set(SCREENSHOTS, policy.screenshots)
                set(VOLUME, policy.volume)
                set(USB, policy.usb)
            }
        }

    override var pin: PinRecord?
        get() = read(pinFile)?.let {
            PinRecord(
                algorithm = it.getProperty(ALGORITHM),
                iterations = it.getProperty(ITERATIONS).toInt(),
                salt = it.getProperty(SALT),
                hash = it.getProperty(HASH),
                failures = it.getProperty(FAILURES).toInt(),
                lastFailureAt = it.getProperty(LAST_FAILURE).toLong(),
            )
        }
        set(value) {
            if (value == null) {
                if (pinFile.exists() && !pinFile.delete()) throw IOException("Could not delete $pinFile")
                return
            }
            write(pinFile) {
                set(ALGORITHM, value.algorithm)
                set(ITERATIONS, value.iterations)
                set(SALT, value.salt)
                set(HASH, value.hash)
                set(FAILURES, value.failures)
                set(LAST_FAILURE, value.lastFailureAt)
            }
        }

    private fun Properties.toPolicy() = LockPolicy(
        allowedApps = names(ALLOWED),
        helperApps = names(HELPERS),
        camera = flag(CAMERA),
        bluetooth = flag(BLUETOOTH),
        screenshots = flag(SCREENSHOTS),
        volume = flag(VOLUME),
        usb = flag(USB),
    )

    private fun Properties.set(key: String, value: Any) {
        setProperty(key, value.toString())
    }

    private fun Properties.flag(key: String) = getProperty(key).toBoolean()

    private fun Properties.names(key: String): Set<String> =
        getProperty(key).orEmpty().split(',').filterTo(mutableSetOf()) { it.isNotEmpty() }

    private fun read(file: File): Properties? {
        if (!file.exists()) return null
        return Properties().apply { file.inputStream().use(::load) }
    }

    /** Writes a new file and swaps it in, so a crash never leaves a half-written one. */
    private fun write(file: File, fill: Properties.() -> Unit) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create $directory")
        val temporary = File(directory, "${file.name}.tmp")
        FileOutputStream(temporary).use { output ->
            Properties().apply(fill).store(output, null)
            output.fd.sync()
        }
        if (!temporary.renameTo(file)) throw IOException("Could not save $file")
    }

    private companion object {
        const val HAS_POLICY = "hasPolicy"
        const val ACTIVE = "active"
        const val APPLIED = "applied"
        const val PERMISSIONS = "permissions"
        const val ALLOWED = "allowedApps"
        const val HELPERS = "helperApps"
        const val CAMERA = "camera"
        const val BLUETOOTH = "bluetooth"
        const val SCREENSHOTS = "screenshots"
        const val VOLUME = "volume"
        const val USB = "usb"
        const val ALGORITHM = "algorithm"
        const val ITERATIONS = "iterations"
        const val SALT = "salt"
        const val HASH = "hash"
        const val FAILURES = "failures"
        const val LAST_FAILURE = "lastFailureAt"
    }
}
