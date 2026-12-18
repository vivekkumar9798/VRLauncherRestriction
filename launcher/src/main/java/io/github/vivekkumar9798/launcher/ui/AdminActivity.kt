package io.github.vivekkumar9798.launcher.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.transition.TransitionManager
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.Toast
import io.github.vivekkumar9798.launcher.R
import io.github.vivekkumar9798.launcher.VRLauncher
import io.github.vivekkumar9798.launcher.databinding.VrlauncherAdminScreenBinding
import io.github.vivekkumar9798.launcher.databinding.VrlauncherSwitchRowBinding
import io.github.vivekkumar9798.launcher.engine.AppAccess
import io.github.vivekkumar9798.launcher.model.LockState
import io.github.vivekkumar9798.launcher.model.PermissionChoice
import io.github.vivekkumar9798.launcher.model.PolicyFeature
import kotlin.concurrent.thread

/** Choose the allowed apps, their permissions and the phone's features. Opened after the PIN, and closed on leaving. */
internal class AdminActivity : Activity() {
    private class App(val packageName: String, val label: String, val icon: Drawable)

    private val launcher by lazy { VRLauncher.get(this) }
    private val binding by lazy { VrlauncherAdminScreenBinding.inflate(layoutInflater) }
    private var apps = emptyList<App>()
    private var shown = emptyList<App>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!launcher.adminSession) return finish()
        setContentView(binding.root)
        binding.vrlauncherBack.setOnClickListener { finish() }
        binding.vrlauncherTabApps.setOnClickListener { showPage(features = false) }
        binding.vrlauncherTabFeatures.setOnClickListener { showPage(features = true) }
        binding.vrlauncherAppList.adapter = adapter
        binding.vrlauncherSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: Editable) = filter()
        })
        showPage(features = false)
        addFeatures()
        loadApps()
    }

    /** Coming back needs the PIN again. */
    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        launcher.adminSession = false
        finish()
    }

    private fun showPage(features: Boolean) {
        TransitionManager.beginDelayedTransition(binding.root)
        binding.vrlauncherTabApps.isSelected = !features
        binding.vrlauncherTabFeatures.isSelected = features
        binding.vrlauncherAppsPage.visibility = if (features) View.GONE else View.VISIBLE
        binding.vrlauncherFeaturesPage.visibility = if (features) View.VISIBLE else View.GONE
        if (features) {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(binding.root.windowToken, 0)
        }
    }

    // Apps

    private fun loadApps() = thread {
        val launchable = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val names = packageManager.queryIntentActivities(launchable, 0).map { it.activityInfo.packageName } +
            launcher.policy.helperApps + PLAY_SERVICES
        val loaded = (names.toSet() - packageName).mapNotNull { name ->
            try {
                val info = packageManager.getApplicationInfo(name, 0)
                App(name, info.loadLabel(packageManager).toString(), info.loadIcon(packageManager))
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }.sortedWith(compareBy({ launcher.accessTo(it.packageName) }, { it.label.lowercase() }))
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            apps = loaded
            binding.vrlauncherLoading.visibility = View.GONE
            filter()
        }
    }

    private fun filter() {
        val query = binding.vrlauncherSearch.text.toString().trim()
        shown = apps.filter { it.label.contains(query, ignoreCase = true) }
        val isEmpty = shown.isEmpty() && binding.vrlauncherLoading.visibility == View.GONE
        binding.vrlauncherEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
    }

    private fun setAccess(app: App, access: AppAccess) {
        reportFailure(launcher.setAccess(app.packageName, access))
        adapter.notifyDataSetChanged()
    }

    private fun showApp(app: App) {
        val current = launcher.accessTo(app.packageName)
        val sheet = Sheet(this, app.label)
        for ((access, label) in listOf(
            AppAccess.ALLOWED to R.string.vrlauncher_set_allowed,
            AppAccess.HELPER to R.string.vrlauncher_set_helper,
            AppAccess.BLOCKED to R.string.vrlauncher_set_blocked,
        )) sheet.choice(getString(label), access == current) { setAccess(app, access) }
        if (launcher.isDeviceOwner) {
            sheet.row(R.drawable.vrlauncher_ic_shield, getString(R.string.vrlauncher_permissions)) { showPermissions(app) }
        }
        sheet.show()
    }

    // Permissions

    private fun showPermissions(app: App) {
        val permissions = runtimePermissions(app)
        val message = if (permissions.isEmpty()) R.string.vrlauncher_permissions_none
        else R.string.vrlauncher_permissions_message
        val sheet = Sheet(this, app.label, getString(message))
        for ((permission, label) in permissions) {
            val choice = launcher.permissionChoice(app.packageName, permission)
            sheet.row(R.drawable.vrlauncher_ic_shield, "$label\n${getString(choice.label)}") {
                showChoices(app, permission, label, choice)
            }
        }
        sheet.show()
    }

    private fun showChoices(app: App, permission: String, label: String, current: PermissionChoice) {
        val sheet = Sheet(this, app.label, label)
        for (choice in PermissionChoice.entries) {
            sheet.choice(getString(choice.label), choice == current) {
                if (!launcher.setPermission(app.packageName, permission, choice)) {
                    toast(getString(R.string.vrlauncher_permission_refused))
                }
                showPermissions(app)
            }
        }
        sheet.show()
    }

    private val PermissionChoice.label: Int
        get() = when (this) {
            PermissionChoice.ASK -> R.string.vrlauncher_permission_ask
            PermissionChoice.ALLOW -> R.string.vrlauncher_permission_allow
            PermissionChoice.DENY -> R.string.vrlauncher_permission_deny
        }

    /** Permission names and labels, only for those Android asks the user about. */
    private fun runtimePermissions(app: App): List<Pair<String, String>> {
        val requested = packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions
        return requested.orEmpty().mapNotNull { name ->
            try {
                val info = packageManager.getPermissionInfo(name, 0)
                @Suppress("DEPRECATION") // getProtection needs API 28.
                val isRuntime = info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE ==
                    PermissionInfo.PROTECTION_DANGEROUS
                if (isRuntime) name to info.loadLabel(packageManager).toString().replaceFirstChar(Char::titlecase) else null
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }.sortedBy { it.second }
    }

    // Features

    private fun addFeatures() {
        for (feature in PolicyFeature.entries) {
            val row = VrlauncherSwitchRowBinding.inflate(layoutInflater, binding.vrlauncherFeatures, false)
            fun show() {
                val isOn = feature.isOn(launcher.policy)
                row.vrlauncherSwitch.isChecked = isOn
                row.vrlauncherRowDetail.setText(
                    when {
                        !launcher.isDeviceOwner -> R.string.vrlauncher_features_need_owner
                        isOn -> R.string.vrlauncher_access_allowed
                        else -> R.string.vrlauncher_access_blocked
                    },
                )
            }
            row.vrlauncherRowIcon.setImageResource(feature.icon)
            row.vrlauncherRowIcon.setPadding(dp(8), dp(8), dp(8), dp(8))
            row.vrlauncherRowTitle.setText(feature.label)
            row.vrlauncherSwitch.isClickable = false
            row.vrlauncherSwitch.isEnabled = launcher.isDeviceOwner
            row.root.isEnabled = launcher.isDeviceOwner
            row.root.setOnClickListener {
                reportFailure(launcher.update { policy -> feature.set(policy, !feature.isOn(policy)) })
                show()
            }
            show()
            binding.vrlauncherFeatures.addView(
                row.root,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(10) },
            )
        }
    }

    private val PolicyFeature.icon: Int
        get() = when (this) {
            PolicyFeature.CAMERA -> R.drawable.vrlauncher_ic_camera
            PolicyFeature.BLUETOOTH -> R.drawable.vrlauncher_ic_bluetooth
            PolicyFeature.SCREENSHOTS -> R.drawable.vrlauncher_ic_screenshot
            PolicyFeature.VOLUME -> R.drawable.vrlauncher_ic_volume
            PolicyFeature.USB -> R.drawable.vrlauncher_ic_usb
            PolicyFeature.INSTALL_APPS -> R.drawable.vrlauncher_ic_install
            PolicyFeature.UNINSTALL_APPS -> R.drawable.vrlauncher_ic_delete
            PolicyFeature.WIFI_SETTINGS -> R.drawable.vrlauncher_ic_wifi
            PolicyFeature.MOBILE_NETWORK_SETTINGS -> R.drawable.vrlauncher_ic_signal
            PolicyFeature.HOTSPOT -> R.drawable.vrlauncher_ic_hotspot
            PolicyFeature.AIRPLANE_MODE -> R.drawable.vrlauncher_ic_airplane
            PolicyFeature.LOCATION -> R.drawable.vrlauncher_ic_location
            PolicyFeature.SMS -> R.drawable.vrlauncher_ic_sms
            PolicyFeature.DATE_TIME -> R.drawable.vrlauncher_ic_clock
            PolicyFeature.SD_CARD -> R.drawable.vrlauncher_ic_sd_card
        }

    private val PolicyFeature.label: Int
        get() = when (this) {
            PolicyFeature.CAMERA -> R.string.vrlauncher_feature_camera
            PolicyFeature.BLUETOOTH -> R.string.vrlauncher_feature_bluetooth
            PolicyFeature.SCREENSHOTS -> R.string.vrlauncher_feature_screenshots
            PolicyFeature.VOLUME -> R.string.vrlauncher_feature_volume
            PolicyFeature.USB -> R.string.vrlauncher_feature_usb
            PolicyFeature.INSTALL_APPS -> R.string.vrlauncher_feature_install_apps
            PolicyFeature.UNINSTALL_APPS -> R.string.vrlauncher_feature_uninstall_apps
            PolicyFeature.WIFI_SETTINGS -> R.string.vrlauncher_feature_wifi_settings
            PolicyFeature.MOBILE_NETWORK_SETTINGS -> R.string.vrlauncher_feature_mobile_network_settings
            PolicyFeature.HOTSPOT -> R.string.vrlauncher_feature_hotspot
            PolicyFeature.AIRPLANE_MODE -> R.string.vrlauncher_feature_airplane_mode
            PolicyFeature.LOCATION -> R.string.vrlauncher_feature_location
            PolicyFeature.SMS -> R.string.vrlauncher_feature_sms
            PolicyFeature.DATE_TIME -> R.string.vrlauncher_feature_date_time
            PolicyFeature.SD_CARD -> R.string.vrlauncher_feature_sd_card
        }

    private fun reportFailure(state: LockState) {
        if (state is LockState.Failed) toast(getString(R.string.vrlauncher_failed, state.steps.joinToString()))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, reused: View?, parent: ViewGroup): View {
            val row = if (reused == null) VrlauncherSwitchRowBinding.inflate(layoutInflater, parent, false)
            else VrlauncherSwitchRowBinding.bind(reused)
            val app = shown[position]
            val access = launcher.accessTo(app.packageName)
            row.vrlauncherRowIcon.setImageDrawable(app.icon)
            row.vrlauncherRowTitle.text = app.label
            row.vrlauncherRowDetail.setText(
                when (access) {
                    AppAccess.ALLOWED -> R.string.vrlauncher_access_allowed
                    AppAccess.HELPER -> R.string.vrlauncher_access_helper
                    AppAccess.BLOCKED -> R.string.vrlauncher_access_blocked
                },
            )
            row.vrlauncherSwitch.contentDescription = app.label
            row.vrlauncherSwitch.setOnCheckedChangeListener(null)
            row.vrlauncherSwitch.isChecked = access == AppAccess.ALLOWED
            row.vrlauncherSwitch.setOnCheckedChangeListener { _, isOn ->
                setAccess(app, if (isOn) AppAccess.ALLOWED else AppAccess.BLOCKED)
            }
            row.root.setOnClickListener { showApp(app) }
            return row.root
        }
    }

    private companion object {
        /** Has no launcher icon, but Maps and sign-in screens depend on it. */
        const val PLAY_SERVICES = "com.google.android.gms"
    }
}
