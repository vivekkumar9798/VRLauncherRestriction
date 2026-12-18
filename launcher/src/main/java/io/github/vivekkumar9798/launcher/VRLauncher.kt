package io.github.vivekkumar9798.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import io.github.vivekkumar9798.launcher.engine.AppAccess
import io.github.vivekkumar9798.launcher.engine.ControlLevel
import io.github.vivekkumar9798.launcher.engine.LockEngine
import io.github.vivekkumar9798.launcher.link.LinkTarget
import io.github.vivekkumar9798.launcher.model.LinkResult
import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockState
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import io.github.vivekkumar9798.launcher.platform.AndroidLockPlatform
import io.github.vivekkumar9798.launcher.store.CrashGuard
import io.github.vivekkumar9798.launcher.store.FileLockStore
import io.github.vivekkumar9798.launcher.store.PinVault
import io.github.vivekkumar9798.launcher.ui.LauncherHomeActivity
import io.github.vivekkumar9798.launcher.ui.SetupActivity
import io.github.vivekkumar9798.launcher.ui.setSystemBarsHidden
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Limits a phone to an approved list of apps.
 *
 * ```
 * VRLauncher.lock(this)                        // only this app
 * VRLauncher.lock(this, "com.example.scanner") // this app and one more
 * ```
 */
public class VRLauncher private constructor(private val context: Context) {
    private val platform = AndroidLockPlatform(context)
    private val store = FileLockStore(File(context.noBackupFilesDir, "vrlauncher"))
    internal val pin = PinVault(store, SystemClock::elapsedRealtime)
    private val engine = LockEngine(context.packageName, platform, store, pin)
    internal val crashGuard =
        CrashGuard(File(context.noBackupFilesDir, "vrlauncher/crashes"), SystemClock::elapsedRealtime)

    /** Set by the home screen, so that crashes of the host app's own screens are not counted. */
    @Volatile
    internal var isHomeOpen = false

    /** The lock to apply once the admin has finished the setup screen. */
    private var pending: (() -> LockState)? = null

    public val state: StateFlow<LockState> = engine.state

    /** Apps to show on the home screen, including the host app. */
    internal val visibleApps: Set<String>
        get() = policy.allowedApps + context.packageName

    /** True when the admin paused a lock that is still set up. */
    internal val isPaused: Boolean
        get() = store.lock.active && state.value == LockState.Unlocked

    init {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (isHomeOpen) crashGuard.record()
            next?.uncaughtException(thread, error)
        }
        (context as Application).registerActivityLifecycleCallbacks(object : ActivityObserver() {
            override fun onActivityResumed(activity: Activity) {
                val before = state.value
                val now = engine.refresh()
                // Only when it changes, so leaving the setup screen does not open it again.
                if (now is LockState.SetupNeeded && now != before && activity !is SetupActivity) {
                    activity.startActivity(Intent(activity, SetupActivity::class.java))
                }
                updateSystemBars(activity)
                enterLockTask(activity)
            }
        })
    }

    /** Replaces the saved policy, including changes the admin made on the phone. */
    public fun lock(activity: Activity, policy: LockPolicy): LockState = run(activity) { engine.lock(policy) }

    /**
     * Replaces the saved policy with one read from JSON, as [LockPolicy.toJson] writes it, and locks.
     * Use it to give many phones the same setup, for example from a file or your server.
     *
     * @throws IllegalArgumentException if [json] is not a valid policy. Nothing changes then.
     */
    public fun importPolicy(activity: Activity, json: String): LockState = lock(activity, LockPolicy.fromJson(json))

    /** The saved policy as JSON, including changes the admin made on the phone, or null before the first lock. */
    public fun exportPolicy(): String? = store.lock.policy?.toJson()

    /** Adds an app to a policy set earlier with `lock`. */
    public fun allowApp(packageName: String): LockState = engine.setAccess(packageName, AppAccess.ALLOWED)

    public fun blockApp(packageName: String): LockState = engine.setAccess(packageName, AppAccess.BLOCKED)

    /**
     * Fixes a runtime permission of an app, or hands it back to the user with [PermissionChoice.ASK].
     *
     * Returns false, and leaves the permission on ASK, if this app is not Device Owner or Android refuses.
     * After ALLOW, going back to ASK keeps the permission granted, but the user can then turn it off.
     */
    public fun setPermission(packageName: String, permission: String, choice: PermissionChoice): Boolean =
        engine.setPermission(packageName, permission, choice)

    /** Opens a link in an allowed app. While the phone is not locked, any app may open it. */
    public fun openLink(activity: Activity, uri: Uri): LinkResult {
        // A task of its own, as a launcher does. Started in the caller's task, which can be our home task,
        // the app would land in a lock task that Android brings back to the front over it.
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        engine.restore()
        if (store.lock.active && !isPaused) {
            val packages = context.packageManager
            val handlers = packages.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            val preferred = packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            val target = LinkTarget.choose(
                handlers.map { it.activityInfo.packageName },
                preferred?.activityInfo?.packageName,
                visibleApps + policy.helperApps,
            )
            when (target) {
                LinkTarget.Blocked -> return LinkResult.BLOCKED
                LinkTarget.NoApp -> return LinkResult.NO_APP
                is LinkTarget.Open -> intent.setPackage(target.packageName)
            }
        }
        return try {
            activity.startActivity(intent)
            LinkResult.OPENED
        } catch (_: ActivityNotFoundException) {
            LinkResult.NO_APP
        }
    }

    /** True from the moment the PIN is accepted until the admin screen closes. Never saved. */
    internal var adminSession = false

    internal val isDeviceOwner: Boolean get() = platform.controlLevel() == ControlLevel.DEVICE_OWNER

    /** A full lock was on before the restart. A pause does not survive a restart, so it counts too. */
    internal val shouldOpenHomeAfterBoot: Boolean get() = store.lock.active && isDeviceOwner
    internal val isSetUp: Boolean get() = pin.isSet && store.lock.policy != null
    internal val policy: LockPolicy get() = store.lock.policy ?: LockPolicy()

    internal fun accessTo(packageName: String): AppAccess = when (packageName) {
        in policy.allowedApps -> AppAccess.ALLOWED
        in policy.helperApps -> AppAccess.HELPER
        else -> AppAccess.BLOCKED
    }

    internal fun setAccess(packageName: String, access: AppAccess) = engine.setAccess(packageName, access)

    internal fun update(change: (LockPolicy) -> LockPolicy) = engine.update(change)

    internal fun permissionChoice(packageName: String, permission: String) =
        platform.permissionChoice(packageName, permission)

    /** Pauses the lock until [resumeLock], or until this app or the phone restarts. */
    public fun unlock(): LockState = engine.unlock()

    /** Removes the lock, the policy and the admin PIN. */
    public fun release(): LockState {
        val result = engine.release()
        if (result == LockState.Unlocked) platform.setHomeEnabled(false)
        return result
    }

    /** Ends a pause started with [unlock]. Call it while one of your activities is open. */
    public fun resumeLock(activity: Activity): LockState = run(activity) { engine.resume() }

    internal fun restore(): LockState = engine.restore()

    private fun start(activity: Activity, defaults: LockPolicy): LockState = run(activity) { engine.start(defaults) }

    private fun run(activity: Activity, action: () -> LockState): LockState {
        val result = action()
        if (result is LockState.SetupNeeded) {
            pending = action
            activity.startActivity(Intent(activity, SetupActivity::class.java))
        } else {
            // Posted, because Android refuses lock task mode before the activity is on screen.
            activity.window.decorView.post {
                updateSystemBars(activity)
                enterLockTask(activity)
            }
        }
        return result
    }

    /** Runs the lock that was waiting for setup, or the saved one if the process restarted in between. */
    internal fun continueSetup(): LockState {
        val result = (pending ?: engine::restore)()
        if (result !is LockState.SetupNeeded) pending = null
        return result
    }

    internal fun setHomeEnabled(enabled: Boolean) = platform.setHomeEnabled(enabled)

    internal val isFullyLocked: Boolean
        get() = state.value is LockState.FullLocked || state.value is LockState.Failed

    /** Hides both bars while locked. Screens of an app that was never locked are left alone. */
    internal fun updateSystemBars(activity: Activity) {
        if (isFullyLocked) {
            activity.window.setSystemBarsHidden(true)
            activity.window.decorView.setTag(R.id.vrlauncher_bars_hidden, true)
        } else if (activity.window.decorView.getTag(R.id.vrlauncher_bars_hidden) == true) {
            activity.window.setSystemBarsHidden(false)
            activity.window.decorView.setTag(R.id.vrlauncher_bars_hidden, null)
        }
    }

    private fun enterLockTask(activity: Activity) {
        if (!isFullyLocked) return
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isLockTaskPermitted(context.packageName)) return
        val manager = context.getSystemService(ActivityManager::class.java)
        if (manager.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_LOCKED) return
        try {
            activity.startLockTask()
        } catch (_: RuntimeException) {
            // Not in front. The home screen enters lock task mode by itself when it opens.
            context.startActivity(
                Intent(context, LauncherHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    public companion object {
        @SuppressLint("StaticFieldLeak") // Holds the application context only.
        @Volatile
        private var instance: VRLauncher? = null

        @JvmStatic
        public fun get(context: Context): VRLauncher = instance ?: synchronized(this) {
            instance ?: VRLauncher(context.applicationContext).also { instance = it }
        }

        /**
         * Locks the phone to this app and [allowedApps]. Call it in `onCreate` of your first activity.
         *
         * The list only counts the first time. After that the saved policy is used, so changes made by
         * the admin are kept. The first call opens a screen to create the admin PIN.
         *
         * Without Device Owner this is [LockState.BasicOnly]: a home screen, not a lock.
         */
        @JvmStatic
        public fun lock(activity: Activity, vararg allowedApps: String): LockState =
            get(activity).start(activity, LockPolicy(allowedApps = allowedApps.toSet()))
    }
}

private abstract class ActivityObserver : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
