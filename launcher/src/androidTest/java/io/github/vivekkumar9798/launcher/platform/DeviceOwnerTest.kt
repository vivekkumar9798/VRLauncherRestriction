package io.github.vivekkumar9798.launcher.platform

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.UserManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import io.github.vivekkumar9798.launcher.admin.LauncherAdminReceiver
import io.github.vivekkumar9798.launcher.engine.ControlLevel
import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Checks the real system state. Skipped unless the test app is Device Owner: run scripts/device-owner-tests.sh. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 28)
class DeviceOwnerTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val admin = ComponentName(context, LauncherAdminReceiver::class.java)
    private val platform = AndroidLockPlatform(context)
    private val packages = setOf(context.packageName, "com.android.settings")
    private val steps = LockStep.entries - LockStep.APP_PERMISSIONS

    @Before
    fun onlyAsDeviceOwner() = assumeTrue(dpm.isDeviceOwnerApp(context.packageName))

    @After
    fun undo() {
        if (dpm.isDeviceOwnerApp(context.packageName)) steps.forEach(platform::revert)
    }

    private fun homePackage(): String? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }

    private fun restrictions(): Bundle = users.userRestrictions

    private fun isActive(step: LockStep): Boolean = when (step) {
        LockStep.ALLOWED_APPS -> dpm.getLockTaskPackages(admin).toSet() == packages
        LockStep.SYSTEM_FEATURES -> dpm.getLockTaskFeatures(admin) ==
            (DevicePolicyManager.LOCK_TASK_FEATURE_HOME or
                DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD)
        LockStep.PERSISTENT_HOME -> homePackage() == context.packageName
        LockStep.BLOCK_UNINSTALL -> dpm.isUninstallBlocked(admin, context.packageName)
        LockStep.BLOCK_SAFE_BOOT -> restrictions().getBoolean(UserManager.DISALLOW_SAFE_BOOT)
        LockStep.BLOCK_ADD_USER -> restrictions().getBoolean(UserManager.DISALLOW_ADD_USER)
        LockStep.BLOCK_FACTORY_RESET -> restrictions().getBoolean(UserManager.DISALLOW_FACTORY_RESET)
        LockStep.BLOCK_CAMERA -> dpm.getCameraDisabled(admin)
        LockStep.BLOCK_BLUETOOTH -> restrictions().getBoolean(UserManager.DISALLOW_BLUETOOTH)
        LockStep.BLOCK_SCREENSHOTS -> dpm.getScreenCaptureDisabled(admin)
        LockStep.BLOCK_VOLUME -> restrictions().getBoolean(UserManager.DISALLOW_ADJUST_VOLUME)
        LockStep.BLOCK_USB -> restrictions().getBoolean(UserManager.DISALLOW_USB_FILE_TRANSFER)
        LockStep.BLOCK_CALLS -> restrictions().getBoolean(UserManager.DISALLOW_OUTGOING_CALLS)
        LockStep.CALL_SCREEN -> dpm.getPermissionGrantState(admin, context.packageName, Manifest.permission.READ_PHONE_STATE) ==
            DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
        LockStep.APP_PERMISSIONS -> error("not a step")
        LockStep.BLOCK_INSTALL_APPS -> restrictions().getBoolean(UserManager.DISALLOW_INSTALL_APPS)
        LockStep.BLOCK_UNINSTALL_APPS -> restrictions().getBoolean(UserManager.DISALLOW_UNINSTALL_APPS)
        LockStep.BLOCK_WIFI_SETTINGS -> restrictions().getBoolean(UserManager.DISALLOW_CONFIG_WIFI)
        LockStep.BLOCK_MOBILE_NETWORK_SETTINGS -> restrictions().getBoolean(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS)
        LockStep.BLOCK_HOTSPOT -> restrictions().getBoolean(UserManager.DISALLOW_CONFIG_TETHERING)
        LockStep.BLOCK_AIRPLANE_MODE -> restrictions().getBoolean(UserManager.DISALLOW_AIRPLANE_MODE)
        LockStep.BLOCK_LOCATION -> restrictions().getBoolean(UserManager.DISALLOW_SHARE_LOCATION)
        LockStep.BLOCK_SMS -> restrictions().getBoolean(UserManager.DISALLOW_SMS)
        LockStep.BLOCK_DATE_TIME -> restrictions().getBoolean(UserManager.DISALLOW_CONFIG_DATE_TIME)
        LockStep.BLOCK_SD_CARD -> restrictions().getBoolean(UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA)
    }

    @Test
    fun deviceOwnerIsDetected() = assertEquals(ControlLevel.DEVICE_OWNER, platform.controlLevel())

    @Test
    fun everyStepChangesTheSystemAndCanBeUndone() {
        for (step in steps) {
            platform.revert(step)
            assertFalse("$step before", isActive(step))
            platform.apply(step, packages)
            assertTrue("$step applied", isActive(step))
            platform.revert(step)
            assertFalse("$step undone", isActive(step))
        }
    }

    @Test
    fun stepsAlreadyInPlaceAreRecognised() {
        // Android cannot report a persistent home, so that step is always applied again.
        for (step in steps - LockStep.PERSISTENT_HOME) {
            platform.revert(step)
            assertFalse("$step before", platform.isApplied(step, packages))
            platform.apply(step, packages)
            assertTrue("$step applied", platform.isApplied(step, packages))
        }
        assertFalse(platform.isApplied(LockStep.ALLOWED_APPS, packages - "com.android.settings"))
    }

    @Test
    fun appPermissionsFollowTheChoice() {
        val app = appThatCanAskForCamera().packageName
        val states = mapOf(
            PermissionChoice.ALLOW to DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED,
            PermissionChoice.DENY to DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED,
            PermissionChoice.ASK to DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT,
        )
        for ((choice, state) in states) {
            assertTrue("$choice for $app", platform.setPermission(app, Manifest.permission.CAMERA, choice))
            assertEquals(state, dpm.getPermissionGrantState(admin, app, Manifest.permission.CAMERA))
            val granted = context.packageManager.checkPermission(Manifest.permission.CAMERA, app)
            if (choice == PermissionChoice.ALLOW) assertEquals(PackageManager.PERMISSION_GRANTED, granted)
            if (choice == PermissionChoice.DENY) assertNotEquals(PackageManager.PERMISSION_GRANTED, granted)
        }
    }

    /** Android 16 answers false when nothing changes, which is not a refusal. */
    @Test
    fun choosingTheCurrentPermissionStateIsAccepted() {
        val app = appThatCanAskForCamera().packageName
        for (choice in listOf(PermissionChoice.ASK, PermissionChoice.ASK, PermissionChoice.ALLOW, PermissionChoice.ALLOW)) {
            assertTrue("$choice twice for $app", platform.setPermission(app, Manifest.permission.CAMERA, choice))
        }
        platform.setPermission(app, Manifest.permission.CAMERA, PermissionChoice.ASK)
        platform.revert(LockStep.CALL_SCREEN)
        platform.revert(LockStep.CALL_SCREEN)
    }

    @Test
    fun permissionForAMissingAppIsNotAccepted() {
        assertFalse(platform.setPermission("com.not.installed", Manifest.permission.CAMERA, PermissionChoice.ALLOW))
    }

    private fun appThatCanAskForCamera(): PackageInfo {
        @Suppress("DEPRECATION")
        val installed = context.packageManager.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        return installed.first { app ->
            app.requestedPermissions.orEmpty().contains(Manifest.permission.CAMERA) &&
                context.packageManager.getLaunchIntentForPackage(app.packageName) != null &&
                dpm.setPermissionGrantState(
                    admin, app.packageName, Manifest.permission.CAMERA, DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED,
                )
        }
    }
}
