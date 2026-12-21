package io.github.vivekkumar9798.launcher.ui

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import io.github.vivekkumar9798.launcher.R
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.databinding.VrlauncherAppBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherHomeBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherSafeBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherStartingBinding
import io.github.vivekkumar9798.launcher.model.LockState
import io.github.vivekkumar9798.launcher.store.PinResult
import kotlin.concurrent.thread

/** The home screen: allowed apps only, with the admin menu behind a long press and the PIN. */
internal class LauncherHomeActivity : Activity() {
    private val launcher by lazy { VRLauncher.get(this) }
    private val binding by lazy { VrlauncherHomeBinding.inflate(layoutInflater) }
    private var apps = emptyList<ResolveInfo>()
    private var sheet: Sheet? = null

    /** Set when the normal home screen keeps crashing. Nothing else of this class runs then. */
    private var safe: VrlauncherSafeBinding? = null

    /**
     * Set after a restart until the user's storage is unlocked. The lock, the PIN and the crash count are
     * saved there, so nothing that touches [launcher] may run until then.
     */
    private var starting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!getSystemService(UserManager::class.java).isUserUnlocked) return showStartingScreen()
        launcher.isHomeOpen = true
        if (launcher.crashGuard.isLooping) return showSafeScreen()
        setContentView(binding.root)
        launcher.restore()
        val date = DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEMMMMd")
        binding.vrlauncherDate.apply { format12Hour = date; format24Hour = date }
        binding.vrlauncherClock.apply {
            alpha = 0f
            translationY = -24 * resources.displayMetrics.density
            animate().alpha(1f).translationY(0f).setDuration(450).setInterpolator(DecelerateInterpolator()).start()
        }
        binding.vrlauncherAdmin.setOnLongClickListener { askPin(::showAdminMenu); true }
        binding.vrlauncherLockAgain.setOnClickListener { lockAgain() }
        binding.vrlauncherEmergency.setOnClickListener { callButtonClicked() }
        binding.vrlauncherApps.apply {
            adapter = appAdapter
            setOnItemClickListener { _, tile, position, _ -> open(apps[position], tile) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {}
        }
        handleRequest(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (safe == null && !starting) handleRequest(intent)
    }

    override fun onDestroy() {
        sheet?.dismiss()
        if (starting) unregisterReceiver(unlockReceiver)
        super.onDestroy()
    }

    /**
     * Shown after a restart, before the storage is unlocked. Android can then only open a home screen that
     * supports direct boot, so without this screen the phone's own launcher would open, unlocked.
     * Device Owner policies survive a restart, so lock task mode can start at once.
     */
    private fun showStartingScreen() {
        starting = true
        val screen = VrlauncherStartingBinding.inflate(layoutInflater)
        setContentView(screen.root)
        window.setSystemBarsHidden(true)
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
            screen.vrlauncherStartingEmergency.visibility = View.VISIBLE
            screen.vrlauncherStartingEmergency.setOnClickListener { openEmergencyDialer() }
        }
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_UNLOCKED))
        // The storage may have been unlocked before the receiver was registered.
        if (getSystemService(UserManager::class.java).isUserUnlocked) return recreate()
        if (getSystemService(DevicePolicyManager::class.java).isLockTaskPermitted(packageName)) {
            // Posted, because Android refuses lock task mode before the activity is on screen.
            window.decorView.post {
                try {
                    startLockTask()
                } catch (_: RuntimeException) {
                    // Not in front yet. The normal home screen enters lock task mode once the storage is unlocked.
                }
            }
        }
    }

    /** Sent by Android only. */
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = recreate()
    }

    @Deprecated("Back does nothing on a home screen")
    @Suppress("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() = Unit

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            binding.vrlauncherBattery.apply {
                text = getString(R.string.vrlauncher_battery, level * 100 / scale)
                setIcon(if (charging) R.drawable.vrlauncher_ic_charging else R.drawable.vrlauncher_ic_battery)
            }
        }
    }

    /** Delivered only while this app holds READ_PHONE_STATE, which a full lock grants. */
    private val callReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = updateCallButton()
    }

    override fun onStart() {
        super.onStart()
        if (starting) return
        launcher.isHomeOpen = true
        registerReceiver(callReceiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
        if (safe != null) return
        // Sent by Android only, and it repeats the last value at once.
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStop() {
        if (starting) return super.onStop()
        unregisterReceiver(callReceiver)
        if (safe == null) unregisterReceiver(batteryReceiver)
        launcher.isHomeOpen = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (!starting) refresh()
    }

    private fun refresh() {
        launcher.updateSystemBars(this)
        updateCallButton()
        if (safe != null) return
        val visible = launcher.visibleApps
        val launchable = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(launchable, 0)
            .filter { it.activityInfo.packageName in visible }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        appAdapter.notifyDataSetChanged()

        val state = launcher.state.value
        val notice = when (state) {
            LockState.BasicOnly -> getString(R.string.vrlauncher_basic_only)
            is LockState.Failed -> getString(R.string.vrlauncher_failed, state.steps.joinToString())
            else -> if (launcher.isPaused) getString(R.string.vrlauncher_paused) else null
        }
        TransitionManager.beginDelayedTransition(binding.root)
        binding.vrlauncherStatus.text = notice
        binding.vrlauncherNotice.visibility = if (notice == null) View.GONE else View.VISIBLE
        binding.vrlauncherLockAgain.visibility = if (launcher.isPaused) View.VISIBLE else View.GONE
        val (icon, label) = when {
            state == LockState.FullLocked -> R.drawable.vrlauncher_ic_lock to R.string.vrlauncher_state_locked
            launcher.isPaused -> R.drawable.vrlauncher_ic_pause to R.string.vrlauncher_state_paused
            else -> R.drawable.vrlauncher_ic_unlock to R.string.vrlauncher_state_open
        }
        binding.vrlauncherState.apply {
            setText(label)
            setIcon(icon)
        }
    }

    private fun TextView.setIcon(icon: Int) {
        val size = (18 * resources.displayMetrics.density).toInt()
        val drawable = context.getDrawable(icon)?.apply { setBounds(0, 0, size, size) }
        setCompoundDrawablesRelative(drawable, null, null, null)
    }

    private fun open(app: ResolveInfo, tile: View) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.activityInfo.packageName, app.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val grow = ActivityOptions.makeClipRevealAnimation(tile, 0, 0, tile.width, tile.height)
        try {
            startActivity(intent, grow.toBundle())
        } catch (_: RuntimeException) {
            toast(getString(R.string.vrlauncher_cannot_open))
        }
    }

    private fun lockAgain() {
        launcher.resumeLock(this)
        refresh()
    }

    private fun askPin(onCorrect: () -> Unit) {
        val pad = PinPadView(this)
        val sheet = openSheet(getString(R.string.vrlauncher_admin), getString(R.string.vrlauncher_pin_enter))
            .add(pad)
            .secure()
            .show()
        pad.checkPin(sheet::setMessage) {
            sheet.dismiss()
            onCorrect()
        }
    }

    private fun PinPadView.checkPin(showMessage: (String) -> Unit, onCorrect: () -> Unit) {
        onDone = { pin ->
            busy = true
            thread {
                val result = launcher.pin.verify(pin)
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    busy = false
                    if (result == PinResult.Correct) {
                        onCorrect()
                    } else {
                        reject()
                        showMessage(rejection(result))
                    }
                }
            }
        }
    }

    /** Uses as little as possible, because something on the normal home screen is broken. */
    private fun showSafeScreen() {
        val screen = VrlauncherSafeBinding.inflate(layoutInflater)
        safe = screen
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(screen.root)
        try {
            launcher.restore()
        } catch (_: RuntimeException) {
            // This may be what crashed. The admin can still remove the lock below.
        }
        screen.vrlauncherSafePad.checkPin(screen.vrlauncherSafeMessage::setText) {
            screen.vrlauncherSafePad.visibility = View.GONE
            screen.vrlauncherSafeMessage.setText(R.string.vrlauncher_safe_choose)
            screen.vrlauncherSafeActions.visibility = View.VISIBLE
        }
        screen.vrlauncherSafeRetry.setOnClickListener {
            launcher.crashGuard.clear()
            recreate()
        }
        screen.vrlauncherSafeRemove.setOnClickListener { confirmRemove() }
        screen.vrlauncherSafeEmergency.setOnClickListener { callButtonClicked() }
        updateCallButton()
    }

    private fun needsEmergencyButton() =
        launcher.isFullyLocked && packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    private val callButton: TextView
        get() = safe?.vrlauncherSafeEmergency ?: binding.vrlauncherEmergency

    /** False without READ_PHONE_STATE, which the host app may have removed. */
    private fun isInCall(): Boolean =
        checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            getSystemService(TelecomManager::class.java)?.isInCall == true

    /** During a call the emergency button leads back to it, because Home hides the call screen. */
    private fun updateCallButton() {
        val inCall = needsEmergencyButton() && isInCall()
        callButton.apply {
            visibility = if (needsEmergencyButton()) View.VISIBLE else View.GONE
            setText(if (inCall) R.string.vrlauncher_return_to_call else R.string.vrlauncher_emergency)
            isSelected = inCall
        }
    }

    private fun callButtonClicked() {
        try {
            if (isInCall()) return getSystemService(TelecomManager::class.java).showInCallScreen(false)
        } catch (_: SecurityException) {
            // The permission went away after the check. The dialer below still works.
        }
        openEmergencyDialer()
    }

    /** Android keeps the emergency dialer open to everyone, even in lock task mode. It has no public name. */
    private fun openEmergencyDialer() {
        for (action in listOf("com.android.phone.EmergencyDialer.DIAL", Intent.ACTION_DIAL)) {
            try {
                return startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: RuntimeException) {
                // Not on this phone. Try the next one.
            }
        }
        toast(getString(R.string.vrlauncher_cannot_open))
    }

    private fun rejection(result: PinResult): String = when {
        result is PinResult.Wrong && result.waitMillis > 0 -> waitText(result.waitMillis)
        result is PinResult.Wait -> waitText(result.remainingMillis)
        else -> getString(R.string.vrlauncher_pin_wrong)
    }

    private fun waitText(millis: Long): String {
        val seconds = ((millis + 999) / 1000).toInt()
        return resources.getQuantityString(R.plurals.vrlauncher_pin_wait, seconds, seconds)
    }

    private fun showAdminMenu() {
        val sheet = openSheet(getString(R.string.vrlauncher_admin))
            .row(R.drawable.vrlauncher_ic_apps, getString(R.string.vrlauncher_manage)) {
                launcher.adminSession = true
                startActivity(Intent(this, AdminActivity::class.java))
            }
        if (launcher.isFullyLocked) {
            sheet.row(R.drawable.vrlauncher_ic_pause, getString(R.string.vrlauncher_pause)) { launcher.unlock(); refresh() }
        }
        if (!launcher.isDeviceOwner) {
            sheet.row(R.drawable.vrlauncher_ic_lock, getString(R.string.vrlauncher_setup_full)) {
                startActivity(Intent(this, SetupActivity::class.java))
            }
        }
        sheet.row(R.drawable.vrlauncher_ic_unlock, getString(R.string.vrlauncher_remove), ::confirmRemove).show()
    }

    /** Runs what a deep link asked for. The PIN always comes first. */
    private fun handleRequest(intent: Intent) {
        val app = intent.getStringExtra(EXTRA_APP)
        when (intent.getStringExtra(EXTRA_REQUEST)) {
            REQUEST_ADMIN -> askPin(::showAdminMenu)
            REQUEST_ALLOW -> if (app != null) askPin { confirmAllow(app) }
        }
        // Handled once: rotating the screen or pressing Home must not ask again.
        intent.removeExtra(EXTRA_REQUEST)
    }

    private fun confirmAllow(app: String) {
        val label = try {
            packageManager.getApplicationInfo(app, 0).loadLabel(packageManager)
        } catch (_: PackageManager.NameNotFoundException) {
            return toast(getString(R.string.vrlauncher_cannot_open))
        }
        openSheet(getString(R.string.vrlauncher_link_allow_title, label), getString(R.string.vrlauncher_link_allow_message))
            .button(R.string.vrlauncher_link_allow) { if (app != packageName) launcher.allowApp(app); refresh() }
            .show()
    }

    /** Only one sheet at a time, however many links arrive. */
    private fun openSheet(title: String, message: String? = null): Sheet {
        sheet?.dismiss()
        return Sheet(this, title, message).also { sheet = it }
    }

    private fun confirmRemove() {
        openSheet(getString(R.string.vrlauncher_remove), getString(R.string.vrlauncher_remove_message))
            .button(R.string.vrlauncher_remove, ::remove)
            .show()
    }

    private fun remove() {
        val result = launcher.release()
        if (result is LockState.Failed) {
            safe?.vrlauncherSafeMessage?.text = getString(R.string.vrlauncher_failed, result.steps.joinToString())
            return refresh()
        }
        launcher.crashGuard.clear()
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private val appAdapter = object : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, reused: View?, parent: ViewGroup): View {
            val item = if (reused == null) VrlauncherAppBinding.inflate(layoutInflater, parent, false)
            else VrlauncherAppBinding.bind(reused)
            item.vrlauncherIcon.setImageDrawable(apps[position].loadIcon(packageManager))
            item.vrlauncherLabel.text = apps[position].loadLabel(packageManager)
            return item.root
        }
    }

    internal companion object {
        const val EXTRA_REQUEST = "io.github.vivekkumar9798.launcher.REQUEST"
        const val EXTRA_APP = "io.github.vivekkumar9798.launcher.APP"
        const val REQUEST_ADMIN = "admin"
        const val REQUEST_ALLOW = "allow"
    }
}
