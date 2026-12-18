package io.github.vivekkumar9798.launcher.model

/**
 * What may run and what stays usable while the phone is locked. The host app itself is always allowed.
 *
 * Each switch is true when the feature stays usable. They work only when the app is Device Owner.
 * Save a policy with [toJson] and load it on another phone with [fromJson].
 */
public data class LockPolicy(
    /** Package names shown on the home screen. */
    val allowedApps: Set<String> = emptySet(),
    /** Packages that allowed apps depend on. They may run but are not shown on the home screen. */
    val helperApps: Set<String> = emptySet(),
    val camera: Boolean = true,
    val bluetooth: Boolean = true,
    val screenshots: Boolean = true,
    val volume: Boolean = true,
    val usb: Boolean = true,
    /** Installing apps, from the Play Store or from files. When false, Play Store updates stop too. */
    val installApps: Boolean = true,
    /** Uninstalling apps. This app can never be uninstalled while locked, whatever this says. */
    val uninstallApps: Boolean = true,
    /** Changing Wi-Fi networks. Wi-Fi that is already set up keeps working. */
    val wifiSettings: Boolean = true,
    /** Changing mobile network settings, such as roaming and access point names. */
    val mobileNetworkSettings: Boolean = true,
    /** Turning on the hotspot and other tethering. */
    val hotspot: Boolean = true,
    /** Turning airplane mode on. */
    val airplaneMode: Boolean = true,
    /** When false, location is turned off and cannot be turned on. */
    val location: Boolean = true,
    /** Sending and receiving SMS. */
    val sms: Boolean = true,
    /** Changing the date, time and time zone. */
    val dateTime: Boolean = true,
    /** Using SD cards and other removable storage. */
    val sdCard: Boolean = true,
) {
    init {
        (allowedApps + helperApps).forEach {
            require(isPackageName(it)) { "Not a valid package name: '$it'" }
        }
    }

    /** This policy as JSON, in the format [fromJson] reads. Every switch is written out. */
    public fun toJson(): String = PolicyJson.write(this)

    public companion object {
        /**
         * Reads a policy written by [toJson].
         *
         * Switches that are left out stay usable. Unknown keys are refused rather than skipped, so a typo
         * such as `"camra": false` cannot leave the camera on without anyone noticing.
         *
         * @throws IllegalArgumentException if the text is not a valid policy.
         */
        @JvmStatic
        public fun fromJson(json: String): LockPolicy = PolicyJson.read(json)

        internal fun isPackageName(name: String): Boolean = PACKAGE_NAME.matches(name)

        private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}
