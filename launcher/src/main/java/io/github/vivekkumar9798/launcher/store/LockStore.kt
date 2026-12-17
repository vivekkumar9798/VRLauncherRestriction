package io.github.vivekkumar9798.launcher.store

import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockStep

internal data class StoredLock(
    val policy: LockPolicy? = null,
    /** True from lock until release, including while the admin has paused the lock. */
    val active: Boolean = false,
    /** Steps this module applied and must undo. */
    val applied: Set<LockStep> = emptySet(),
    /** App permissions this module fixed to allow or deny, and must hand back to the user. */
    val permissions: Set<AppPermission> = emptySet(),
)

internal data class AppPermission(val packageName: String, val permission: String)

internal data class PinRecord(
    val algorithm: String,
    val iterations: Int,
    val salt: String,
    val hash: String,
    val failures: Int = 0,
    val lastFailureAt: Long = 0,
)

internal interface LockStore {
    var lock: StoredLock
    var pin: PinRecord?
}
