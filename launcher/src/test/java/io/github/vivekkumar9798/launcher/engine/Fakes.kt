package io.github.vivekkumar9798.launcher.engine

import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import io.github.vivekkumar9798.launcher.store.LockStore
import io.github.vivekkumar9798.launcher.store.PinRecord
import io.github.vivekkumar9798.launcher.store.StoredLock

/** Behaves like a phone: remembers what is applied, and can refuse steps. */
internal class FakePhone(var level: ControlLevel = ControlLevel.DEVICE_OWNER) : LockPlatform {
    val applied = mutableSetOf<LockStep>()
    var allowed: Set<String> = emptySet()
    var refuses: Set<LockStep> = emptySet()
    var diesAt: LockStep? = null

    override fun controlLevel() = level

    override fun isApplied(step: LockStep, allowedPackages: Set<String>) =
        step in applied && (step != LockStep.ALLOWED_APPS || allowed == allowedPackages)

    override fun apply(step: LockStep, allowedPackages: Set<String>) {
        if (step == diesAt) throw ProcessDeath()
        if (step in refuses) throw SecurityException("refused $step")
        applied += step
        if (step == LockStep.ALLOWED_APPS) allowed = allowedPackages
    }

    val permissions = mutableMapOf<String, PermissionChoice>()
    var refusesPermission: PermissionChoice? = null
    var permissionsBroken = false

    override var phoneApp: String? = "com.phone"
    override var canShowCallScreen = false

    override fun permissionChoice(packageName: String, permission: String) =
        permissions["$packageName $permission"] ?: PermissionChoice.ASK

    override fun setPermission(packageName: String, permission: String, choice: PermissionChoice): Boolean {
        if (permissionsBroken) throw SecurityException("refused")
        if (choice == refusesPermission) return false
        if (choice == PermissionChoice.ASK) permissions -= "$packageName $permission"
        else permissions["$packageName $permission"] = choice
        return true
    }

    override fun revert(step: LockStep) {
        if (step in refuses) throw SecurityException("refused $step")
        applied -= step
        if (step == LockStep.ALLOWED_APPS) allowed = emptySet()
    }
}

/** An Error, so the engine does not handle it as a refused step. */
internal class ProcessDeath : Error()

internal class MemoryStore : LockStore {
    override var lock = StoredLock()
    override var pin: PinRecord? = null
}
