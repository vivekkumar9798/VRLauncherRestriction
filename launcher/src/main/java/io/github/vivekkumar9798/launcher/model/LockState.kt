package io.github.vivekkumar9798.launcher.model

public sealed interface LockState {
    /** No lock is active, or the admin has paused it. */
    public data object Unlocked : LockState

    /** Device Owner: every restriction in the policy is applied. */
    public data object FullLocked : LockState

    /** Only the default home app. The user can still leave, so never show this as locked. */
    public data object BasicOnly : LockState

    public data class SetupNeeded(val reason: SetupReason) : LockState

    /** These steps could not be applied or removed. The other steps went through. */
    public data class Failed(val steps: List<LockStep>) : LockState
}

public enum class SetupReason {
    PIN_MISSING,

    /** The app is neither Device Owner nor the default home app. */
    HOME_NOT_SET,
}
