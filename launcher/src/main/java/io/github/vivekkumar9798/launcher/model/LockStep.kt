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

    /** Installing apps, from the Play Store or from files. Also stops Play Store updates. */
    BLOCK_INSTALL_APPS,

    /** Uninstalling any app. This app is protected by [BLOCK_UNINSTALL] in every lock. */
    BLOCK_UNINSTALL_APPS,
    BLOCK_WIFI_SETTINGS,
    BLOCK_MOBILE_NETWORK_SETTINGS,
    BLOCK_HOTSPOT,
    BLOCK_AIRPLANE_MODE,

    /** Turns location off and keeps it off. */
    BLOCK_LOCATION,
    BLOCK_SMS,
    BLOCK_DATE_TIME,
    BLOCK_SD_CARD,
}
