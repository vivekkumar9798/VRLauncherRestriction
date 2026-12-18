package io.github.vivekkumar9798.launcher.model

/**
 * One switch of [LockPolicy] and the step that blocks it. The single list that the engine, the saved
 * file, the JSON format and the admin screen all read, so a new switch is added in one place.
 *
 * [key] is saved on disk and written in JSON, so do not rename it.
 */
internal enum class PolicyFeature(
    val key: String,
    val step: LockStep,
    val isOn: (LockPolicy) -> Boolean,
    val set: (LockPolicy, Boolean) -> LockPolicy,
) {
    CAMERA("camera", LockStep.BLOCK_CAMERA, { it.camera }, { p, on -> p.copy(camera = on) }),
    BLUETOOTH("bluetooth", LockStep.BLOCK_BLUETOOTH, { it.bluetooth }, { p, on -> p.copy(bluetooth = on) }),
    SCREENSHOTS("screenshots", LockStep.BLOCK_SCREENSHOTS, { it.screenshots }, { p, on -> p.copy(screenshots = on) }),
    VOLUME("volume", LockStep.BLOCK_VOLUME, { it.volume }, { p, on -> p.copy(volume = on) }),
    USB("usb", LockStep.BLOCK_USB, { it.usb }, { p, on -> p.copy(usb = on) }),
    INSTALL_APPS("installApps", LockStep.BLOCK_INSTALL_APPS, { it.installApps }, { p, on -> p.copy(installApps = on) }),
    UNINSTALL_APPS(
        "uninstallApps", LockStep.BLOCK_UNINSTALL_APPS, { it.uninstallApps }, { p, on -> p.copy(uninstallApps = on) },
    ),
    WIFI_SETTINGS(
        "wifiSettings", LockStep.BLOCK_WIFI_SETTINGS, { it.wifiSettings }, { p, on -> p.copy(wifiSettings = on) },
    ),
    MOBILE_NETWORK_SETTINGS(
        "mobileNetworkSettings",
        LockStep.BLOCK_MOBILE_NETWORK_SETTINGS,
        { it.mobileNetworkSettings },
        { p, on -> p.copy(mobileNetworkSettings = on) },
    ),
    HOTSPOT("hotspot", LockStep.BLOCK_HOTSPOT, { it.hotspot }, { p, on -> p.copy(hotspot = on) }),
    AIRPLANE_MODE(
        "airplaneMode", LockStep.BLOCK_AIRPLANE_MODE, { it.airplaneMode }, { p, on -> p.copy(airplaneMode = on) },
    ),
    LOCATION("location", LockStep.BLOCK_LOCATION, { it.location }, { p, on -> p.copy(location = on) }),
    SMS("sms", LockStep.BLOCK_SMS, { it.sms }, { p, on -> p.copy(sms = on) }),
    DATE_TIME("dateTime", LockStep.BLOCK_DATE_TIME, { it.dateTime }, { p, on -> p.copy(dateTime = on) }),
    SD_CARD("sdCard", LockStep.BLOCK_SD_CARD, { it.sdCard }, { p, on -> p.copy(sdCard = on) }),
}
