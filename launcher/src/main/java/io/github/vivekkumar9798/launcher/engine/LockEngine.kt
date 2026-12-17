package io.github.vivekkumar9798.launcher.engine

import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockState
import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import io.github.vivekkumar9798.launcher.model.SetupReason
import io.github.vivekkumar9798.launcher.store.AppPermission
import io.github.vivekkumar9798.launcher.store.LockStore
import io.github.vivekkumar9798.launcher.store.PinVault
import io.github.vivekkumar9798.launcher.store.StoredLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Decides which system changes a policy needs, and remembers them so that all can be undone. */
internal class LockEngine(
    private val ownPackage: String,
    private val platform: LockPlatform,
    private val store: LockStore,
    private val pin: PinVault,
) {
    private val mutableState = MutableStateFlow<LockState>(LockState.Unlocked)
    val state: StateFlow<LockState> = mutableState.asStateFlow()

    /** Kept in memory only, so a restart ends the pause and locks the phone again. */
    private var paused = false

    /** Safe to call on every launch: [defaults] only count until a policy has been saved. */
    @Synchronized
    fun start(defaults: LockPolicy): LockState =
        if (paused) state.value else lock(store.lock.policy ?: defaults)

    @Synchronized
    fun lock(policy: LockPolicy): LockState {
        if (!pin.isSet) return report(LockState.SetupNeeded(SetupReason.PIN_MISSING))
        return when (platform.controlLevel()) {
            ControlLevel.DEVICE_OWNER -> lockFully(policy)
            ControlLevel.HOME_APP -> {
                // Android drops every restriction along with Device Owner, so nothing is left to undo.
                store.lock = StoredLock(policy, active = true)
                paused = false
                report(LockState.BasicOnly)
            }
            ControlLevel.NONE -> {
                // Saved now, because Android opens the home screen the moment the role is granted.
                store.lock = store.lock.copy(policy = policy, active = true)
                report(LockState.SetupNeeded(SetupReason.HOME_NOT_SET))
            }
        }
    }

    @Synchronized
    fun setAccess(packageName: String, access: AppAccess): LockState {
        require(packageName != ownPackage) { "The host app is always allowed" }
        return update {
            it.copy(
                allowedApps = if (access == AppAccess.ALLOWED) it.allowedApps + packageName else it.allowedApps - packageName,
                helperApps = if (access == AppAccess.HELPER) it.helperApps + packageName else it.helperApps - packageName,
            )
        }
    }

    /** Changes the saved policy, and the phone too if it is locked. */
    @Synchronized
    fun update(change: (LockPolicy) -> LockPolicy): LockState {
        val saved = store.lock
        val policy = change(checkNotNull(saved.policy) { "Call lock() before changing the policy" })
        if (saved.active && !paused) return lock(policy)
        store.lock = saved.copy(policy = policy)
        return state.value
    }

    @Synchronized
    fun setPermission(packageName: String, permission: String, choice: PermissionChoice): Boolean {
        listOf(packageName, permission).forEach {
            require(it.isNotEmpty() && it.none { char -> char == ',' || char == ' ' }) { "Not a valid name: '$it'" }
        }
        val saved = store.lock
        checkNotNull(saved.policy) { "Call lock() before setting app permissions" }
        if (platform.controlLevel() != ControlLevel.DEVICE_OWNER) return false
        val target = AppPermission(packageName, permission)
        store.lock = saved.copy(permissions = saved.permissions + target)
        var accepted = false
        attempt { accepted = platform.setPermission(packageName, permission, choice) }
        if (accepted && choice != PermissionChoice.ASK) return true
        if (accepted || handBack(target)) store.lock = saved.copy(permissions = saved.permissions - target)
        return accepted
    }

    /** Pauses the lock. Our home screen and uninstall protection stay in place. */
    @Synchronized
    fun unlock(): LockState {
        val saved = store.lock
        if (!saved.active) return state.value
        paused = true
        val failed = revertAll(saved.applied - KEPT_WHILE_PAUSED)
        store.lock = saved.copy(applied = saved.applied.intersect(KEPT_WHILE_PAUSED) + failed)
        return reportResult(failed, LockState.Unlocked)
    }

    /** Undoes everything. If a step fails, the PIN stays and the next [restore] tries again. */
    @Synchronized
    fun release(): LockState {
        val failed = revertAll(store.lock.applied)
        val heldPermissions = store.lock.permissions.filterNot(::handBack).toSet()
        store.lock = StoredLock(applied = failed.toSet(), permissions = heldPermissions)
        paused = false
        val allFailed = if (heldPermissions.isEmpty()) failed else failed + LockStep.APP_PERMISSIONS
        if (allFailed.isEmpty()) pin.clear()
        return reportResult(allFailed, LockState.Unlocked)
    }

    /** Ends a pause. */
    @Synchronized
    fun resume(): LockState {
        paused = false
        return restore()
    }

    /** Call when the home screen starts: locks again after a restart, or finishes a failed release. */
    @Synchronized
    fun restore(): LockState {
        // Android recreates the home screen when lock task mode ends, so a pause must survive this call.
        if (paused) return state.value
        val saved = store.lock
        return when {
            saved.active && saved.policy != null -> lock(saved.policy)
            saved.applied.isNotEmpty() || saved.permissions.isNotEmpty() -> release()
            else -> state.value
        }
    }

    /** Call when a screen opens: the user may have changed the home app or Device Owner outside this app. */
    @Synchronized
    fun refresh(): LockState {
        val expected = when (state.value) {
            LockState.FullLocked, is LockState.Failed -> ControlLevel.DEVICE_OWNER
            LockState.BasicOnly -> ControlLevel.HOME_APP
            LockState.SetupNeeded(SetupReason.HOME_NOT_SET) -> ControlLevel.NONE
            else -> return state.value
        }
        return if (platform.controlLevel() == expected) state.value else restore()
    }

    private fun lockFully(policy: LockPolicy): LockState {
        val saved = store.lock
        val recorded = saved.applied
        val packages = policy.allowedApps + policy.helperApps + ownPackage
        // A step already in place that we did not apply belongs to the host app, so leave it alone.
        val needed = stepsFor(policy).filter { it in recorded || !platform.isApplied(it, packages) }

        // Saved before applying: if the app dies halfway, release still knows what to undo.
        store.lock = saved.copy(policy = policy, active = true, applied = recorded + needed)
        paused = false

        val notApplied = needed.filterNot { attempt { platform.apply(it, packages) } }
        val notReverted = revertAll(recorded - needed.toSet())

        val neverApplied = notApplied.filterNot { it in recorded }.toSet()
        store.lock = saved.copy(
            policy = policy,
            active = true,
            applied = needed.toSet() - neverApplied + notReverted,
        )
        return reportResult(notApplied + notReverted, LockState.FullLocked)
    }

    private fun revertAll(steps: Set<LockStep>): List<LockStep> =
        steps.filterNot { attempt { platform.revert(it) } }

    /** False only if Android refuses. An app that was uninstalled counts as handed back. */
    private fun handBack(target: AppPermission): Boolean =
        attempt { platform.setPermission(target.packageName, target.permission, PermissionChoice.ASK) }

    private inline fun attempt(action: () -> Unit): Boolean = try {
        action()
        true
    } catch (_: RuntimeException) {
        false
    }

    private fun reportResult(failed: List<LockStep>, success: LockState): LockState =
        report(if (failed.isEmpty()) success else LockState.Failed(failed))

    private fun report(newState: LockState): LockState = newState.also { mutableState.value = it }

    private fun stepsFor(policy: LockPolicy): List<LockStep> = buildList {
        addAll(BASE_STEPS)
        if (!policy.camera) add(LockStep.BLOCK_CAMERA)
        if (!policy.bluetooth) add(LockStep.BLOCK_BLUETOOTH)
        if (!policy.screenshots) add(LockStep.BLOCK_SCREENSHOTS)
        if (!policy.volume) add(LockStep.BLOCK_VOLUME)
        if (!policy.usb) add(LockStep.BLOCK_USB)
        if (platform.phoneApp !in policy.allowedApps + policy.helperApps + ownPackage) add(LockStep.BLOCK_CALLS)
        if (platform.canShowCallScreen) add(LockStep.CALL_SCREEN)
    }

    private companion object {
        val BASE_STEPS = listOf(
            LockStep.ALLOWED_APPS,
            LockStep.SYSTEM_FEATURES,
            LockStep.PERSISTENT_HOME,
            LockStep.BLOCK_UNINSTALL,
            LockStep.BLOCK_SAFE_BOOT,
            LockStep.BLOCK_ADD_USER,
            LockStep.BLOCK_FACTORY_RESET,
        )
        val KEPT_WHILE_PAUSED = setOf(LockStep.PERSISTENT_HOME, LockStep.BLOCK_UNINSTALL)
    }
}
