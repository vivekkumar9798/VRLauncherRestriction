package io.github.vivekkumar9798.launcher.engine

import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PermissionChoice

internal enum class ControlLevel { DEVICE_OWNER, HOME_APP, NONE }

/** How far an app may be used while the phone is locked. */
internal enum class AppAccess {
    ALLOWED,

    /** May run for other apps, but is not on the home screen. */
    HELPER,
    BLOCKED,
}

/** The Android side of the lock. [apply] and [revert] throw if the system refuses the change. */
internal interface LockPlatform {
    fun controlLevel(): ControlLevel

    /** Whether the system is already in the state [apply] would produce. */
    fun isApplied(step: LockStep, allowedPackages: Set<String>): Boolean

    fun apply(step: LockStep, allowedPackages: Set<String>)

    fun revert(step: LockStep)

    /** The default phone app, if the phone has one. */
    val phoneApp: String?

    /** True if the phone makes calls and the host app kept READ_PHONE_STATE in its manifest. */
    val canShowCallScreen: Boolean

    fun permissionChoice(packageName: String, permission: String): PermissionChoice

    /** Returns false if Android did not accept the choice, for example because the app is not installed. */
    fun setPermission(packageName: String, permission: String, choice: PermissionChoice): Boolean
}
