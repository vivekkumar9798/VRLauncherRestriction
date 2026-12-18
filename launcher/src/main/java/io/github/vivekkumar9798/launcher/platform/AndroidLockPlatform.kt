package io.github.vivekkumar9798.launcher.platform

import android.Manifest
import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import android.telecom.TelecomManager
import io.github.vivekkumar9798.launcher.admin.LauncherAdminReceiver
import io.github.vivekkumar9798.launcher.engine.ControlLevel
import io.github.vivekkumar9798.launcher.engine.LockPlatform
import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import io.github.vivekkumar9798.launcher.ui.LauncherHomeActivity

/** Steps run only as Device Owner on Android 9 and later, which [controlLevel] decides. */
@SuppressLint("InlinedApi")
internal class AndroidLockPlatform(private val context: Context) : LockPlatform {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val home = ComponentName(context, LauncherHomeActivity::class.java)

    /** The host app may already be Device Owner through a receiver of its own. */
    private val admin: ComponentName
        get() = dpm.activeAdmins?.firstOrNull { it.packageName == context.packageName }
            ?: ComponentName(context, LauncherAdminReceiver::class.java)

    override fun controlLevel(): ControlLevel = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dpm.isDeviceOwnerApp(context.packageName) ->
            ControlLevel.DEVICE_OWNER
        isDefaultHome() -> ControlLevel.HOME_APP
        else -> ControlLevel.NONE
    }

    private fun isDefaultHome(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun setHomeEnabled(enabled: Boolean) {
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        context.packageManager.setComponentEnabledSetting(home, state, PackageManager.DONT_KILL_APP)
    }

    @TargetApi(Build.VERSION_CODES.P)
    override fun isApplied(step: LockStep, allowedPackages: Set<String>): Boolean {
        requireLockTaskFeatures()
        return when (step) {
            LockStep.ALLOWED_APPS -> dpm.getLockTaskPackages(admin).toSet() == allowedPackages
            LockStep.SYSTEM_FEATURES -> dpm.getLockTaskFeatures(admin) == LOCKED_FEATURES
            LockStep.PERSISTENT_HOME -> false // Android has no way to read this back.
            LockStep.BLOCK_UNINSTALL -> dpm.isUninstallBlocked(admin, context.packageName)
            LockStep.BLOCK_CAMERA -> dpm.getCameraDisabled(admin)
            LockStep.BLOCK_SCREENSHOTS -> dpm.getScreenCaptureDisabled(admin)
            LockStep.CALL_SCREEN -> dpm.getPermissionGrantState(admin, context.packageName, PHONE_STATE) ==
                DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
            else -> dpm.getUserRestrictions(admin).getBoolean(restrictionFor(step))
        }
    }

    @TargetApi(Build.VERSION_CODES.P)
    override fun apply(step: LockStep, allowedPackages: Set<String>) {
        requireLockTaskFeatures()
        when (step) {
            LockStep.ALLOWED_APPS -> dpm.setLockTaskPackages(admin, allowedPackages.toTypedArray())
            LockStep.SYSTEM_FEATURES -> dpm.setLockTaskFeatures(admin, LOCKED_FEATURES)
            LockStep.PERSISTENT_HOME -> {
                setHomeEnabled(true)
                val filter = IntentFilter(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addCategory(Intent.CATEGORY_DEFAULT)
                }
                dpm.addPersistentPreferredActivity(admin, filter, home)
            }
            LockStep.BLOCK_UNINSTALL -> dpm.setUninstallBlocked(admin, context.packageName, true)
            LockStep.BLOCK_CAMERA -> dpm.setCameraDisabled(admin, true)
            LockStep.BLOCK_SCREENSHOTS -> dpm.setScreenCaptureDisabled(admin, true)
            LockStep.CALL_SCREEN -> grantPhoneState(DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED)
            else -> dpm.addUserRestriction(admin, restrictionFor(step))
        }
    }

    @TargetApi(Build.VERSION_CODES.P)
    override fun revert(step: LockStep) {
        requireLockTaskFeatures()
        when (step) {
            LockStep.ALLOWED_APPS -> dpm.setLockTaskPackages(admin, emptyArray())
            LockStep.SYSTEM_FEATURES ->
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS)
            LockStep.PERSISTENT_HOME -> {
                dpm.clearPackagePersistentPreferredActivities(admin, context.packageName)
                setHomeEnabled(false)
            }
            LockStep.BLOCK_UNINSTALL -> dpm.setUninstallBlocked(admin, context.packageName, false)
            LockStep.BLOCK_CAMERA -> dpm.setCameraDisabled(admin, false)
            LockStep.BLOCK_SCREENSHOTS -> dpm.setScreenCaptureDisabled(admin, false)
            LockStep.CALL_SCREEN -> grantPhoneState(DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT)
            else -> dpm.clearUserRestriction(admin, restrictionFor(step))
        }
    }

    override val phoneApp: String?
        get() = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage

    override val canShowCallScreen: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) && declaresPhoneState()

    private fun declaresPhoneState(): Boolean {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        return Manifest.permission.READ_PHONE_STATE in info.requestedPermissions.orEmpty()
    }

    override fun permissionChoice(packageName: String, permission: String): PermissionChoice =
        when (dpm.getPermissionGrantState(admin, packageName, permission)) {
            DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED -> PermissionChoice.ALLOW
            DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED -> PermissionChoice.DENY
            else -> PermissionChoice.ASK
        }

    override fun setPermission(packageName: String, permission: String, choice: PermissionChoice): Boolean {
        val state = when (choice) {
            PermissionChoice.ASK -> DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
            PermissionChoice.ALLOW -> DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
            PermissionChoice.DENY -> DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED
        }
        return setGrantState(packageName, permission, state)
    }

    private fun grantPhoneState(state: Int) {
        check(setGrantState(context.packageName, PHONE_STATE, state)) { "Android refused READ_PHONE_STATE" }
    }

    /**
     * Android 16 answers false when the state is already the one asked for, so that counts as accepted.
     * A missing app reads as DEFAULT: only a request for DEFAULT is then accepted, which hands nothing back.
     */
    private fun setGrantState(packageName: String, permission: String, state: Int): Boolean =
        dpm.setPermissionGrantState(admin, packageName, permission, state) ||
            dpm.getPermissionGrantState(admin, packageName, permission) == state

    private fun restrictionFor(step: LockStep): String = when (step) {
        LockStep.BLOCK_SAFE_BOOT -> UserManager.DISALLOW_SAFE_BOOT
        LockStep.BLOCK_ADD_USER -> UserManager.DISALLOW_ADD_USER
        LockStep.BLOCK_FACTORY_RESET -> UserManager.DISALLOW_FACTORY_RESET
        LockStep.BLOCK_BLUETOOTH -> DISALLOW_BLUETOOTH
        LockStep.BLOCK_VOLUME -> UserManager.DISALLOW_ADJUST_VOLUME
        LockStep.BLOCK_USB -> UserManager.DISALLOW_USB_FILE_TRANSFER
        LockStep.BLOCK_CALLS -> UserManager.DISALLOW_OUTGOING_CALLS
        LockStep.BLOCK_INSTALL_APPS -> UserManager.DISALLOW_INSTALL_APPS
        LockStep.BLOCK_UNINSTALL_APPS -> UserManager.DISALLOW_UNINSTALL_APPS
        LockStep.BLOCK_WIFI_SETTINGS -> UserManager.DISALLOW_CONFIG_WIFI
        LockStep.BLOCK_MOBILE_NETWORK_SETTINGS -> UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS
        LockStep.BLOCK_HOTSPOT -> UserManager.DISALLOW_CONFIG_TETHERING
        LockStep.BLOCK_AIRPLANE_MODE -> UserManager.DISALLOW_AIRPLANE_MODE
        LockStep.BLOCK_LOCATION -> UserManager.DISALLOW_SHARE_LOCATION
        LockStep.BLOCK_SMS -> UserManager.DISALLOW_SMS
        LockStep.BLOCK_DATE_TIME -> UserManager.DISALLOW_CONFIG_DATE_TIME
        LockStep.BLOCK_SD_CARD -> UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA
        else -> throw IllegalArgumentException("$step is not a user restriction")
    }

    private fun requireLockTaskFeatures() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw UnsupportedOperationException("Full lock needs Android 9")
        }
    }

    private companion object {
        /** UserManager.DISALLOW_BLUETOOTH, which needs API 26. Only used on API 28 and later. */
        const val DISALLOW_BLUETOOTH = "no_bluetooth"

        /** Without SYSTEM_INFO the status bar is blank in other apps. HOME stays, or users could not leave an app. */
        const val PHONE_STATE = Manifest.permission.READ_PHONE_STATE
        const val LOCKED_FEATURES = DevicePolicyManager.LOCK_TASK_FEATURE_HOME or
            DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
            DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD
    }
}
