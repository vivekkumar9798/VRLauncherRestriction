package io.github.vivekkumar9798.launcher.model

/** What happens when an allowed app needs a runtime permission. */
public enum class PermissionChoice {
    /** Android's normal popup. The user decides. */
    ASK,

    /** Granted without a popup. The user cannot change it. */
    ALLOW,

    /** Refused without a popup. The user cannot change it. */
    DENY,
}
