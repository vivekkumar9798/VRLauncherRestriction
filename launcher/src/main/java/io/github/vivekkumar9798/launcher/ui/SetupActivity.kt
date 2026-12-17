package io.github.vivekkumar9798.launcher.ui

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.transition.TransitionManager
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import io.github.vivekkumar9798.launcher.R
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.admin.LauncherAdminReceiver
import io.github.vivekkumar9798.launcher.databinding.VrlauncherCheckRowBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherSetupBinding
import io.github.vivekkumar9798.launcher.model.LockState
import kotlin.concurrent.thread

/** Creates the admin PIN. Without Device Owner it then shows what is missing, and offers Basic mode. */
internal class SetupActivity : Activity() {
    private val launcher by lazy { VRLauncher.get(this) }

    private val binding by lazy { VrlauncherSetupBinding.inflate(layoutInflater) }
    private val pad get() = binding.vrlauncherPad
    private var firstPin: String? = null

    /** Android may not show the popup again after a refusal, so the next try opens Settings. */
    private var refused = false

    /** True while Android's home app page in Settings is open. */
    private var inSettings = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(binding.root)
        pad.onDone = ::onPin
        val shield = binding.vrlauncherShield
        shield.scaleX = 0f
        shield.scaleY = 0f
        shield.animate().scaleX(1f).scaleY(1f).setDuration(500).setInterpolator(OvershootInterpolator()).start()
        binding.vrlauncherFullHelp.setOnClickListener { explainFullLock() }
        refused = savedInstanceState?.getBoolean(KEY_REFUSED) == true
        inSettings = savedInstanceState?.getBoolean(KEY_IN_SETTINGS) == true
        if (launcher.pin.isSet) {
            launcher.continueSetup()
            showChecks()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_REFUSED, refused)
        outState.putBoolean(KEY_IN_SETTINGS, inSettings)
    }

    override fun onResume() {
        super.onResume()
        if (inSettings) {
            inSettings = false
            if (launcher.continueSetup() is LockState.SetupNeeded) homeNotChosen() else finish()
            return
        }
        // The computer may have made the app Device Owner, or Settings changed the home app, in the meantime.
        if (binding.vrlauncherChecks.visibility == View.VISIBLE) showChecks()
    }

    private fun onPin(pin: String) {
        val first = firstPin
        when {
            first == null && pin.length < 4 -> {
                pad.reject()
                show(R.string.vrlauncher_setup_title, R.string.vrlauncher_pin_length)
            }
            first == null -> {
                firstPin = pin
                pad.clear()
                show(R.string.vrlauncher_pin_repeat, R.string.vrlauncher_pin_repeat_message)
            }
            first != pin -> {
                firstPin = null
                pad.reject()
                show(R.string.vrlauncher_setup_title, R.string.vrlauncher_pin_mismatch)
            }
            else -> save(pin)
        }
    }

    private fun show(title: Int, message: Int) {
        binding.vrlauncherTitle.setText(title)
        binding.vrlauncherMessage.setText(message)
    }

    private fun save(pin: String) {
        pad.busy = true
        thread {
            if (!launcher.pin.isSet) launcher.pin.create(pin)
            runOnUiThread { if (!isDestroyed) proceed() }
        }
    }

    private fun proceed() {
        if (launcher.continueSetup() is LockState.SetupNeeded) showChecks() else finish()
    }

    private fun showChecks() {
        val state = launcher.state.value
        if (launcher.isFullyLocked) return finish()
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        TransitionManager.beginDelayedTransition(binding.root)
        pad.visibility = View.GONE
        binding.vrlauncherChecks.visibility = View.VISIBLE
        binding.vrlauncherMessage.minLines = 0
        val isHome = state == LockState.BasicOnly
        show(
            R.string.vrlauncher_checks_title,
            if (isHome) R.string.vrlauncher_checks_basic else R.string.vrlauncher_checks_message,
        )
        check(binding.vrlauncherCheckPin, true, R.string.vrlauncher_check_pin, R.string.vrlauncher_check_pin_done)
        check(
            binding.vrlauncherCheckFull, false, R.string.vrlauncher_check_full,
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) R.string.vrlauncher_check_full_old
            else R.string.vrlauncher_check_full_missing,
        )
        check(
            binding.vrlauncherCheckHome, isHome, R.string.vrlauncher_check_home,
            if (isHome) R.string.vrlauncher_check_home_done else R.string.vrlauncher_check_home_missing,
        )
        binding.vrlauncherFullHelp.visibility =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) View.GONE else View.VISIBLE
        binding.vrlauncherUseBasic.setText(if (isHome) R.string.vrlauncher_done else R.string.vrlauncher_use_basic)
        binding.vrlauncherUseBasic.setOnClickListener { if (isHome) finish() else requestHome() }
    }

    private fun check(row: VrlauncherCheckRowBinding, done: Boolean, title: Int, detail: Int) {
        row.vrlauncherCheckIcon.setImageResource(if (done) R.drawable.vrlauncher_ic_check else R.drawable.vrlauncher_ic_warning)
        row.vrlauncherCheckTitle.setText(title)
        row.vrlauncherCheckDetail.setText(detail)
    }

    private fun explainFullLock() {
        val receiver = ComponentName(this, LauncherAdminReceiver::class.java).flattenToString()
        Sheet(this, getString(R.string.vrlauncher_setup_full), getString(R.string.vrlauncher_full_help, receiver)).show()
    }

    @Suppress("DEPRECATION")
    private fun requestHome() {
        launcher.setHomeEnabled(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !refused) {
            val request = getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)
            return startActivityForResult(request, REQUEST_HOME)
        }
        // Settings opens in its own task and answers at once, so the answer means nothing. The choice is
        // checked when the user comes back instead, and our home screen stays selectable until then.
        inSettings = true
        try {
            // In its own task: after a choice Android opens Home, and the Settings pages must not stay on top of
            // this app.
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: RuntimeException) {
            inSettings = false
            homeNotChosen()
        }
    }

    private fun homeNotChosen() {
        refused = true
        launcher.setHomeEnabled(false)
        showChecks()
    }

    @Deprecated("Platform API, used to avoid a dependency on androidx.activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_HOME) return
        if (launcher.continueSetup() is LockState.SetupNeeded) homeNotChosen() else finish()
    }

    private companion object {
        const val REQUEST_HOME = 1
        const val KEY_REFUSED = "refused"
        const val KEY_IN_SETTINGS = "inSettings"
    }
}
