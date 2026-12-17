package io.github.vivekkumar9798.launcher.model

public enum class LinkResult {
    OPENED,

    /** Only apps that are not allowed can open this link. */
    BLOCKED,

    /** No installed app can open this link. */
    NO_APP,
}
