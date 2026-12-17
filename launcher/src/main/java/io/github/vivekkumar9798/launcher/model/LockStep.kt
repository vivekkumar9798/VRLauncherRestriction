package io.github.vivekkumar9798.launcher.model

/** One system change made by a full lock. Names are saved on disk, so do not rename them. */
public enum class LockStep {
    ALLOWED_APPS,
    SYSTEM_FEATURES,
    PERSISTENT_HOME,
    BLOCK_UNINSTALL,
    BLOCK_SAFE_BOOT,
    BLOCK_ADD_USER,
    BLOCK_FACTORY_RESET,
    BLOCK_CAMERA,
    BLOCK_BLUETOOTH,
    BLOCK_SCREENSHOTS,
    BLOCK_VOLUME,
    BLOCK_USB,

    /** Ordinary calls only. Android always lets emergency calls through. */
    BLOCK_CALLS,

    /** Grants this app READ_PHONE_STATE, so the home screen can lead back to a call in progress. */
    CALL_SCREEN,
    APP_PERMISSIONS,
}
