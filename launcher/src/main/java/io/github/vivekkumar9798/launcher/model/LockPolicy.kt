package io.github.vivekkumar9798.launcher.model

/** What may run and what stays usable while the phone is locked. The host app itself is always allowed. */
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
) {
    init {
        (allowedApps + helperApps).forEach {
            require(isPackageName(it)) { "Not a valid package name: '$it'" }
        }
    }

    internal companion object {
        fun isPackageName(name: String): Boolean = PACKAGE_NAME.matches(name)

        private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}
