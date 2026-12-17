package io.github.vivekkumar9798.launcher.link

import io.github.vivekkumar9798.launcher.model.LockPolicy

/** A link such as `com.your.app://launcher/open?app=com.example.scanner`. */
internal sealed interface LauncherLink {
    data object Home : LauncherLink
    data class Open(val packageName: String) : LauncherLink
    data object Admin : LauncherLink
    data class Allow(val packageName: String) : LauncherLink

    companion object {
        /** Anyone can send a link, so anything unexpected gives null. */
        fun parse(path: String?, app: String?): LauncherLink? {
            val packageName = app?.takeIf(LockPolicy::isPackageName)
            return when (path) {
                "/home" -> Home
                "/open" -> packageName?.let(::Open)
                "/admin" -> Admin
                "/allow" -> packageName?.let(::Allow)
                else -> null
            }
        }
    }
}

/** What to do with a link to something outside the launcher. */
internal sealed interface LinkTarget {
    data class Open(val packageName: String) : LinkTarget
    data object Blocked : LinkTarget
    data object NoApp : LinkTarget

    companion object {
        /** [handlers] can open the link, and [preferred] is the user's default among them, if any. */
        fun choose(handlers: List<String>, preferred: String?, allowed: Set<String>): LinkTarget {
            val usable = handlers.filter { it in allowed }
            return when {
                handlers.isEmpty() -> NoApp
                usable.isEmpty() -> Blocked
                else -> Open(preferred?.takeIf { it in usable } ?: usable.first())
            }
        }
    }
}
