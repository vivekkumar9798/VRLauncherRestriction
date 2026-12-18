package io.github.vivekkumar9798.launcher.engine

import io.github.vivekkumar9798.launcher.model.LockPolicy
import io.github.vivekkumar9798.launcher.model.LockState
import io.github.vivekkumar9798.launcher.model.LockStep
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import io.github.vivekkumar9798.launcher.model.PolicyFeature
import io.github.vivekkumar9798.launcher.model.SetupReason
import io.github.vivekkumar9798.launcher.store.PinVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val OWN = "com.host.app"
private const val CALC = "com.example.calculator"
private const val MAPS = "com.example.maps"
private const val CAMERA = "android.permission.CAMERA"
private const val HELPER = "com.example.services"

class LockEngineTest {
    private val phone = FakePhone()
    private val store = MemoryStore()
    private val pin = PinVault(store) { 0 }.apply { create("1234") }
    private var engine = newEngine()

    private fun newEngine() = LockEngine(OWN, phone, store, pin)
    private fun restartProcess() { engine = newEngine() }

    // lock

    @Test
    fun `full lock allows only the host app by default`() {
        assertEquals(LockState.FullLocked, engine.lock(LockPolicy()))
        assertEquals(setOf(OWN), phone.allowed)
        assertEquals(LockState.FullLocked, engine.state.value)
    }

    @Test
    fun `full lock allows listed and helper apps`() {
        engine.lock(LockPolicy(allowedApps = setOf(CALC), helperApps = setOf(HELPER)))
        assertEquals(setOf(OWN, CALC, HELPER), phone.allowed)
    }

    @Test
    fun `default policy applies base steps and leaves optional features usable`() {
        engine.lock(LockPolicy())
        assertEquals(
            setOf(
                LockStep.ALLOWED_APPS, LockStep.SYSTEM_FEATURES, LockStep.PERSISTENT_HOME, LockStep.BLOCK_UNINSTALL,
                LockStep.BLOCK_SAFE_BOOT, LockStep.BLOCK_ADD_USER, LockStep.BLOCK_FACTORY_RESET, LockStep.BLOCK_CALLS,
            ),
            phone.applied,
        )
    }

    @Test
    fun `each switched off feature applies its own step`() {
        val base = LockPolicy()
        val cases = mapOf(
            base.copy(camera = false) to LockStep.BLOCK_CAMERA,
            base.copy(bluetooth = false) to LockStep.BLOCK_BLUETOOTH,
            base.copy(screenshots = false) to LockStep.BLOCK_SCREENSHOTS,
            base.copy(volume = false) to LockStep.BLOCK_VOLUME,
            base.copy(usb = false) to LockStep.BLOCK_USB,
            base.copy(installApps = false) to LockStep.BLOCK_INSTALL_APPS,
            base.copy(uninstallApps = false) to LockStep.BLOCK_UNINSTALL_APPS,
            base.copy(wifiSettings = false) to LockStep.BLOCK_WIFI_SETTINGS,
            base.copy(mobileNetworkSettings = false) to LockStep.BLOCK_MOBILE_NETWORK_SETTINGS,
            base.copy(hotspot = false) to LockStep.BLOCK_HOTSPOT,
            base.copy(airplaneMode = false) to LockStep.BLOCK_AIRPLANE_MODE,
            base.copy(location = false) to LockStep.BLOCK_LOCATION,
            base.copy(sms = false) to LockStep.BLOCK_SMS,
            base.copy(dateTime = false) to LockStep.BLOCK_DATE_TIME,
            base.copy(sdCard = false) to LockStep.BLOCK_SD_CARD,
        )
        assertEquals("every switch has a case", PolicyFeature.entries.size, cases.size)
        val optional = cases.values.toSet()
        for ((policy, step) in cases) {
            engine.lock(policy)
            assertEquals(setOf(step), phone.applied intersect optional)
        }
    }

    @Test
    fun `lock without a PIN changes nothing and asks for one`() {
        store.pin = null
        assertEquals(LockState.SetupNeeded(SetupReason.PIN_MISSING), engine.lock(LockPolicy()))
        assertTrue(phone.applied.isEmpty())
    }

    @Test
    fun `home app without device owner is reported as basic only`() {
        phone.level = ControlLevel.HOME_APP
        assertEquals(LockState.BasicOnly, engine.lock(LockPolicy()))
        assertTrue(phone.applied.isEmpty())
    }

    @Test
    fun `lock without any control asks for setup`() {
        phone.level = ControlLevel.NONE
        assertEquals(LockState.SetupNeeded(SetupReason.HOME_NOT_SET), engine.lock(LockPolicy()))
    }

    @Test
    fun `failed steps are named and the remaining steps still apply`() {
        phone.refuses = setOf(LockStep.BLOCK_SAFE_BOOT)
        assertEquals(LockState.Failed(listOf(LockStep.BLOCK_SAFE_BOOT)), engine.lock(LockPolicy()))
        assertTrue(LockStep.ALLOWED_APPS in phone.applied)
        assertTrue(LockStep.BLOCK_FACTORY_RESET in phone.applied)
    }

    // start: the one-line entry point, called on every app launch

    @Test
    fun `start uses the defaults the first time`() {
        engine.start(LockPolicy(allowedApps = setOf(CALC)))
        assertEquals(setOf(OWN, CALC), phone.allowed)
    }

    @Test
    fun `start keeps changes the admin made earlier`() {
        val defaults = LockPolicy(allowedApps = setOf(CALC))
        engine.start(defaults)
        engine.setAccess(MAPS, AppAccess.ALLOWED)
        restartProcess()
        engine.start(defaults)
        assertEquals(setOf(OWN, CALC, MAPS), phone.allowed)
    }

    @Test
    fun `start does not end a pause set by the admin`() {
        engine.start(LockPolicy())
        engine.unlock()
        assertEquals(LockState.Unlocked, engine.start(LockPolicy()))
        assertFalse(LockStep.ALLOWED_APPS in phone.applied)
    }

    // allow and block

    @Test
    fun `allowing and blocking update a locked phone at once`() {
        engine.lock(LockPolicy(allowedApps = setOf(CALC)))
        engine.setAccess(MAPS, AppAccess.ALLOWED)
        assertEquals(setOf(OWN, CALC, MAPS), phone.allowed)
        engine.setAccess(CALC, AppAccess.BLOCKED)
        assertEquals(setOf(OWN, MAPS), phone.allowed)
    }

    @Test
    fun `blocking also removes a helper app`() {
        engine.lock(LockPolicy(helperApps = setOf(HELPER)))
        engine.setAccess(HELPER, AppAccess.BLOCKED)
        assertEquals(setOf(OWN), phone.allowed)
    }

    @Test
    fun `an app has one kind of access at a time`() {
        engine.lock(LockPolicy(allowedApps = setOf(CALC)))
        engine.setAccess(CALC, AppAccess.HELPER)
        assertEquals(LockPolicy(helperApps = setOf(CALC)), store.lock.policy)
        assertEquals(setOf(OWN, CALC), phone.allowed)
        engine.setAccess(CALC, AppAccess.ALLOWED)
        assertEquals(LockPolicy(allowedApps = setOf(CALC)), store.lock.policy)
        engine.setAccess(CALC, AppAccess.BLOCKED)
        assertEquals(LockPolicy(), store.lock.policy)
        assertEquals(setOf(OWN), phone.allowed)
    }

    @Test
    fun `update switches a feature off and on at once`() {
        engine.lock(LockPolicy())
        engine.update { it.copy(camera = false) }
        assertTrue(LockStep.BLOCK_CAMERA in phone.applied)
        engine.update { it.copy(camera = true) }
        assertFalse(LockStep.BLOCK_CAMERA in phone.applied)
    }

    @Test
    fun `refresh notices that the user chose another home app`() {
        phone.level = ControlLevel.HOME_APP
        engine.lock(LockPolicy())
        phone.level = ControlLevel.NONE
        assertEquals(LockState.SetupNeeded(SetupReason.HOME_NOT_SET), engine.refresh())
    }

    @Test
    fun `refresh turns basic mode into a full lock after Device Owner setup`() {
        phone.level = ControlLevel.HOME_APP
        engine.lock(LockPolicy(allowedApps = setOf(CALC)))
        phone.level = ControlLevel.DEVICE_OWNER
        assertEquals(LockState.FullLocked, engine.refresh())
        assertEquals(setOf(OWN, CALC), phone.allowed)
    }

    @Test
    fun `refresh never keeps saying locked after Device Owner is gone`() {
        engine.lock(LockPolicy())
        phone.level = ControlLevel.HOME_APP
        assertEquals(LockState.BasicOnly, engine.refresh())
    }

    @Test
    fun `refresh does not end a pause or lock an unused phone`() {
        assertEquals(LockState.Unlocked, engine.refresh())
        engine.lock(LockPolicy())
        engine.unlock()
        assertEquals(LockState.Unlocked, engine.refresh())
    }

    @Test
    fun `ordinary calls are blocked until the phone app may run`() {
        engine.lock(LockPolicy())
        assertTrue(LockStep.BLOCK_CALLS in phone.applied)
        engine.setAccess("com.phone", AppAccess.HELPER)
        assertFalse(LockStep.BLOCK_CALLS in phone.applied)
        engine.setAccess("com.phone", AppAccess.BLOCKED)
        assertTrue(LockStep.BLOCK_CALLS in phone.applied)
    }

    @Test
    fun `the call screen permission is taken only where the phone can use it`() {
        engine.lock(LockPolicy())
        assertFalse(LockStep.CALL_SCREEN in phone.applied)
        phone.canShowCallScreen = true
        engine.lock(LockPolicy())
        assertTrue(LockStep.CALL_SCREEN in phone.applied)
        engine.unlock()
        assertFalse(LockStep.CALL_SCREEN in phone.applied)
    }

    @Test
    fun `the host app cannot be made a helper`() {
        engine.lock(LockPolicy())
        assertThrows(IllegalArgumentException::class.java) { engine.setAccess(OWN, AppAccess.HELPER) }
    }

    @Test
    fun `the host app cannot be blocked`() {
        engine.lock(LockPolicy())
        assertThrows(IllegalArgumentException::class.java) { engine.setAccess(OWN, AppAccess.BLOCKED) }
    }

    @Test
    fun `changing apps before the first lock is an error`() {
        assertThrows(IllegalStateException::class.java) { engine.setAccess(CALC, AppAccess.ALLOWED) }
    }

    @Test
    fun `allowing an app during a pause is saved without locking`() {
        engine.lock(LockPolicy())
        engine.unlock()
        assertEquals(LockState.Unlocked, engine.setAccess(CALC, AppAccess.ALLOWED))
        assertTrue(phone.allowed.isEmpty())
        engine.resume()
        assertEquals(setOf(OWN, CALC), phone.allowed)
    }

    @Test
    fun `a refused app list update is still undone by release`() {
        engine.lock(LockPolicy())
        phone.refuses = setOf(LockStep.ALLOWED_APPS)
        assertEquals(LockState.Failed(listOf(LockStep.ALLOWED_APPS)), engine.setAccess(CALC, AppAccess.ALLOWED))
        phone.refuses = emptySet()
        engine.release()
        assertTrue(phone.applied.isEmpty())
    }

    // unlock

    @Test
    fun `unlock keeps our home screen and uninstall protection`() {
        engine.lock(LockPolicy(camera = false))
        assertEquals(LockState.Unlocked, engine.unlock())
        assertEquals(setOf(LockStep.PERSISTENT_HOME, LockStep.BLOCK_UNINSTALL), phone.applied)
    }

    @Test
    fun `unlock reports a step that could not be removed`() {
        engine.lock(LockPolicy())
        phone.refuses = setOf(LockStep.ALLOWED_APPS)
        assertEquals(LockState.Failed(listOf(LockStep.ALLOWED_APPS)), engine.unlock())
    }

    // restore

    @Test
    fun `restore locks again after a restart`() {
        engine.lock(LockPolicy(allowedApps = setOf(CALC)))
        phone.applied.clear()
        restartProcess()
        assertEquals(LockState.FullLocked, engine.restore())
        assertEquals(setOf(OWN, CALC), phone.allowed)
    }

    @Test
    fun `restore keeps a pause when only the home screen was recreated`() {
        engine.lock(LockPolicy())
        engine.unlock()
        assertEquals(LockState.Unlocked, engine.restore())
        assertFalse(LockStep.ALLOWED_APPS in phone.applied)
    }

    @Test
    fun `resume ends a pause`() {
        engine.lock(LockPolicy())
        engine.unlock()
        assertEquals(LockState.FullLocked, engine.resume())
    }

    @Test
    fun `restore ends a pause after a restart`() {
        engine.lock(LockPolicy())
        engine.unlock()
        restartProcess()
        assertEquals(LockState.FullLocked, engine.restore())
    }

    @Test
    fun `restore finishes a lock that was waiting for the home role, even after a restart`() {
        phone.level = ControlLevel.NONE
        engine.lock(LockPolicy(allowedApps = setOf(CALC)))
        phone.level = ControlLevel.HOME_APP
        restartProcess()
        assertEquals(LockState.BasicOnly, engine.restore())
        assertEquals(setOf(CALC), store.lock.policy?.allowedApps)
    }

    @Test
    fun `restore does nothing when the phone was never locked`() {
        assertEquals(LockState.Unlocked, engine.restore())
        assertTrue(phone.applied.isEmpty())
    }

    // app permissions

    @Test
    fun `a permission choice is applied and kept through later locks`() {
        engine.lock(LockPolicy(allowedApps = setOf(CALC)))
        assertTrue(engine.setPermission(CALC, CAMERA, PermissionChoice.ALLOW))
        engine.setAccess(MAPS, AppAccess.ALLOWED)
        assertEquals(mapOf("$CALC $CAMERA" to PermissionChoice.ALLOW), phone.permissions)
    }

    @Test
    fun `release hands permissions back even after later changes and a restart`() {
        engine.lock(LockPolicy())
        engine.setPermission(CALC, CAMERA, PermissionChoice.DENY)
        engine.setAccess(CALC, AppAccess.ALLOWED)
        engine.unlock()
        restartProcess()
        engine.restore()
        engine.release()
        assertTrue(phone.permissions.isEmpty())
    }

    @Test
    fun `a refused permission choice falls back to ask`() {
        engine.lock(LockPolicy())
        engine.setPermission(CALC, CAMERA, PermissionChoice.DENY)
        phone.refusesPermission = PermissionChoice.ALLOW
        assertFalse(engine.setPermission(CALC, CAMERA, PermissionChoice.ALLOW))
        assertTrue(phone.permissions.isEmpty())
    }

    @Test
    fun `names that would corrupt the saved list are rejected`() {
        engine.lock(LockPolicy())
        for (name in listOf("", "a,b", "a b")) {
            assertThrows(IllegalArgumentException::class.java) { engine.setPermission(CALC, name, PermissionChoice.DENY) }
            assertThrows(IllegalArgumentException::class.java) { engine.setPermission(name, CAMERA, PermissionChoice.DENY) }
        }
    }

    @Test
    fun `permission choices need device owner`() {
        phone.level = ControlLevel.HOME_APP
        engine.lock(LockPolicy())
        assertFalse(engine.setPermission(CALC, CAMERA, PermissionChoice.ALLOW))
        assertTrue(phone.permissions.isEmpty())
    }

    @Test
    fun `a permission that cannot be handed back is reported and retried`() {
        engine.lock(LockPolicy())
        engine.setPermission(CALC, CAMERA, PermissionChoice.DENY)
        phone.permissionsBroken = true
        assertEquals(LockState.Failed(listOf(LockStep.APP_PERMISSIONS)), engine.release())
        phone.permissionsBroken = false
        restartProcess()
        assertEquals(LockState.Unlocked, engine.restore())
        assertTrue(phone.permissions.isEmpty())
    }

    // release

    @Test
    fun `release undoes everything and forgets the policy and PIN`() {
        engine.lock(LockPolicy(camera = false, usb = false))
        assertEquals(LockState.Unlocked, engine.release())
        assertTrue(phone.applied.isEmpty())
        assertFalse(pin.isSet)
        restartProcess()
        assertEquals(LockState.Unlocked, engine.restore())
    }

    @Test
    fun `release leaves a restriction the host app had set itself`() {
        phone.applied += LockStep.BLOCK_USB
        engine.lock(LockPolicy(usb = false))
        engine.release()
        assertEquals(setOf(LockStep.BLOCK_USB), phone.applied)
    }

    @Test
    fun `failed release names the step and finishes on the next restore`() {
        engine.lock(LockPolicy())
        phone.refuses = setOf(LockStep.BLOCK_UNINSTALL)
        assertEquals(LockState.Failed(listOf(LockStep.BLOCK_UNINSTALL)), engine.release())
        assertEquals(setOf(LockStep.BLOCK_UNINSTALL), phone.applied)
        assertTrue(pin.isSet)

        phone.refuses = emptySet()
        restartProcess()
        assertEquals(LockState.Unlocked, engine.restore())
        assertTrue(phone.applied.isEmpty())
    }

    @Test
    fun `release after a crash during lock undoes the steps that went through`() {
        phone.diesAt = LockStep.BLOCK_SAFE_BOOT
        assertThrows(ProcessDeath::class.java) { engine.lock(LockPolicy()) }
        assertTrue(LockStep.ALLOWED_APPS in phone.applied)

        phone.diesAt = null
        restartProcess()
        engine.release()
        assertTrue(phone.applied.isEmpty())
    }
}
