<p align="center">
  <img src="docs/banner.svg" alt="VRLauncher: lock an Android phone to approved apps with one line of code" width="100%" />
</p>

<p align="center">
  <a href="https://jitpack.io/#vivekkumar9798/VRLauncherRestriction"><img src="https://jitpack.io/v/vivekkumar9798/VRLauncherRestriction.svg" alt="JitPack" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Full%20lock-Android%209%2B-FF9466" alt="Full lock on Android 9+" />
  <img src="https://img.shields.io/badge/Kotlin-explicit%20API-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/kiosk%20mode-Device%20Owner-14545C" alt="Kiosk mode with Device Owner" />
  <img src="https://img.shields.io/badge/unit%20tests-82%20passing-2EA043" alt="82 unit tests passing" />
  <img src="https://img.shields.io/badge/flow%20checks-85%2F85-2EA043" alt="85 of 85 flow checks" />
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#demo">Demo</a> ·
  <a href="#modes">Modes</a> ·
  <a href="#api">API</a> ·
  <a href="#deep-links">Deep links</a> ·
  <a href="#testing">Testing</a> ·
  <a href="#known-limits">Limits</a>
</p>

---

**VRLauncher** is an Android **kiosk mode** and **lockdown launcher** library: it turns a phone into a locked device where only the apps you allow can run. It uses Android's own **Device Owner** and **Lock Task mode** (the same tools MDM and COSU kiosks use), so it suits kiosks, shop and delivery devices, exam phones, kids' phones and single-purpose company devices. Add the `launcher` module, call one line, and the phone locks. The library brings its own home screen, admin PIN, admin panel, setup screen and deep links. You add nothing to your manifest.

<table>
<tr>
<td width="50%" valign="top">

### ✨ Why VRLauncher

- 🔒 **One line** to lock: `VRLauncher.lock(this)`
- 🛡️ **Real lockdown** with Device Owner and Lock Task mode
- 🏠 **Own home screen** with clock, battery and allowed apps
- 🔑 **Admin PIN** with growing waits after wrong tries
- 🎛️ **Admin panel** for apps, app permissions and 15 feature switches
- 📄 **Policy as JSON** to give many phones the same setup
- 🔗 **Deep links** that never bypass the PIN
- 🚑 **Safe screen** if the home screen keeps crashing
- 📞 **Emergency calls** always work, with "Return to call"

</td>
<td width="50%" valign="top">

### ⚡ In one line

```kotlin
// In onCreate of your first Activity
VRLauncher.lock(this)

// Your app and one more
VRLauncher.lock(this, "com.google.android.calculator")
```

Framework Views only. Runtime dependencies: `kotlinx-coroutines-core` and the tiny ViewBinding runtime. Minimum SDK 24.

</td>
</tr>
</table>

<a id="quick-start"></a>

## ⚡ Quick start

1. Add JitPack to `settings.gradle.kts`:

   ```kotlin
   dependencyResolutionManagement {
       repositories {
           google()
           mavenCentral()
           maven("https://jitpack.io")
       }
   }
   ```

2. Add the dependency to your app module:

   ```kotlin
   dependencies {
       implementation("com.github.vivekkumar9798:VRLauncherRestriction:v0.3.0")
   }
   ```

   <details>
   <summary>Or use the module from source</summary>

   Copy the `launcher` folder into your project, add `include(":launcher")` to `settings.gradle.kts`, and use `implementation(project(":launcher"))`.

   </details>

3. Call `VRLauncher.lock(this)` in your first Activity. The first call asks for an admin PIN.

4. For Full lock, make the app Device Owner once (see [Making the app Device Owner](#device-owner)). Without it, the library offers Basic mode.

<a id="demo"></a>

## 🎬 See it in action

All clips and screenshots come from the sample app in this repo on an Android 15 emulator. A white circle shows each tap.

<table>
<tr>
<th>🔒 One line locks the phone</th>
<th>🎛️ Admin panel</th>
<th>🚑 Safe screen after crashes</th>
</tr>
<tr>
<td align="center"><img src="docs/gifs/one_line_lock.gif" width="240" /></td>
<td align="center"><img src="docs/gifs/admin_panel.gif" width="240" /></td>
<td align="center"><img src="docs/gifs/safe_screen.gif" width="240" /></td>
</tr>
<tr>
<td valign="top">The first call asks for an admin PIN, then the phone locks. The notification panel does not open, and only allowed apps are on the home screen.</td>
<td valign="top">Press and hold the shield, enter the PIN, allow YouTube, and switch the camera off and on. YouTube appears on the home screen at once.</td>
<td valign="top">The home screen crashes three times. A simple screen with only the PIN takes over, the phone stays locked, and "Try again" brings the home screen back.</td>
</tr>
<tr>
<th>🏠 Basic mode setup</th>
<th>🔗 Deep links</th>
<th>📞 Emergency call</th>
</tr>
<tr>
<td align="center"><img src="docs/gifs/basic_mode_setup.gif" width="240" /></td>
<td align="center"><img src="docs/gifs/deep_links.gif" width="240" /></td>
<td align="center"><img src="docs/gifs/emergency_call.gif" width="240" /></td>
</tr>
<tr>
<td valign="top">Without Device Owner, setup lists what is missing and offers Basic mode. The home screen then says the phone is not fully locked.</td>
<td valign="top">The admin link asks for the PIN. An open link starts an allowed app, and a link to Settings shows "This app is not allowed".</td>
<td valign="top">The emergency dialer opens while the phone is locked.</td>
</tr>
</table>

<details>
<summary><b>📸 All screens</b></summary>
<br />

| Home | Admin: apps | Admin: features | App permissions | Setup checklist | Basic mode | Safe screen |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/home.png" width="110" /> | <img src="docs/screenshots/admin-apps.png" width="110" /> | <img src="docs/screenshots/admin-features.png" width="110" /> | <img src="docs/screenshots/admin-permissions.png" width="110" /> | <img src="docs/screenshots/setup.png" width="110" /> | <img src="docs/screenshots/basic-mode.png" width="110" /> | <img src="docs/screenshots/safe-screen.png" width="110" /> |

</details>

<a id="how-it-works"></a>

## 🧭 How it works

```mermaid
flowchart LR
    A["VRLauncher.lock(this)"] --> B{"Admin PIN set?"}
    B -- No --> C["Create PIN"] --> D
    B -- Yes --> D{"Device Owner?"}
    D -- "Yes, Android 9+" --> E["🔒 Full lock<br/>Lock Task + restrictions"]
    D -- No --> F["Setup checklist"]
    F -- "Use Basic mode" --> G["🏠 Basic mode<br/>default home app"]
    F -- "Becomes Device Owner later" --> E
```

<a id="modes"></a>

## 🔀 Two modes

| | 🔒 Full lock | 🏠 Basic mode |
|---|---|---|
| Needs | Device Owner (one-time setup) | The "Default home app" popup |
| Other apps | Blocked by Android itself (Lock Task mode) | Hidden from the home screen, but can still be opened |
| Settings, Recents, notification panel | Blocked | Still available |
| Status bar and navigation bar | Hidden on our screens and in your app | Visible |
| Android | 9 (API 28) or later | 7 (API 24) or later |

> [!NOTE]
> Basic mode is never shown as locked. The home screen always says "This phone is not fully locked".

<a id="device-owner"></a>

## 🛠️ Making the app Device Owner

No line of code can do this. Android requires a one-time setup.

<details open>
<summary><b>USB, for development</b></summary>
<br />

Remove every account from the phone, then:

```bash
adb shell dpm set-device-owner com.your.app/io.github.vivekkumar9798.launcher.admin.LauncherAdminReceiver
```

Make your debug build `android:testOnly="true"` (see `app/src/debug/AndroidManifest.xml`), so that `adb shell dpm remove-active-admin ...` can undo it without a factory reset.

</details>

<details>
<summary><b>QR code, for real users (not tested yet)</b></summary>
<br />

Factory reset the phone, tap the welcome screen six times and scan a provisioning QR code. The library answers Android's provisioning questions (`ProvisioningActivity`). Play Protect may block an app that is not on Google's list during setup.

</details>

If the app is not Device Owner, `lock()` shows a setup screen that lists what is missing and offers Basic mode. If the app becomes Device Owner later, the next screen that opens turns Basic mode into Full lock.

<a id="full-lock"></a>

## 🛡️ What Full lock does

| Item | Default | How |
|---|---|---|
| Apps not on the list, Settings, Play Store | ⛔ Blocked | `setLockTaskPackages` |
| Recents and notification panel | ⛔ Blocked | `setLockTaskFeatures` |
| Home button | 🏠 Returns to our home screen | `LOCK_TASK_FEATURE_HOME` |
| Power menu and screen lock | ✅ Work | `GLOBAL_ACTIONS`, `KEYGUARD` |
| Another launcher, uninstalling the app | ⛔ Blocked | Persistent preferred home, `setUninstallBlocked` |
| Phone's own launcher right after a restart | ⛔ Never opens | Home screen supports direct boot, lock task starts before the storage is unlocked |
| Safe mode, new users, factory reset from Settings | ⛔ Blocked | User restrictions |
| Ordinary phone calls | ⛔ Blocked until the admin allows the phone app | `DISALLOW_OUTGOING_CALLS` |
| Emergency calls | ✅ Always work | "Emergency call" button; during a call it becomes "Return to call" |
| `READ_PHONE_STATE` for this app | Granted during Full lock, handed back on removal | `setPermissionGrantState`, only to see that a call is in progress |
| Camera, Bluetooth, screenshots, volume, USB file transfer | 🎚️ Allowed, each with a switch | Policy options |
| Installing and uninstalling apps, Wi-Fi and mobile network settings, hotspot, airplane mode, location, SMS, date and time, SD card | 🎚️ Allowed, each with a switch | Policy options, as user restrictions |

<a id="api"></a>

## 📚 API

```kotlin
val launcher = VRLauncher.get(context)

launcher.lock(activity, LockPolicy(
    allowedApps = setOf("com.google.android.calculator"),
    helperApps = setOf("com.google.android.gms"),   // may run, not shown
    camera = false,
    installApps = false,    // also stops Play Store updates
    sms = false,
))
launcher.allowApp("com.example.app")
launcher.blockApp("com.example.app")
launcher.setPermission("com.example.scanner", Manifest.permission.CAMERA, PermissionChoice.ALLOW)
launcher.openLink(activity, uri)    // OPENED, BLOCKED or NO_APP
launcher.unlock()                   // pause until resumeLock() or a restart
launcher.resumeLock(activity)
launcher.release()                  // remove everything, including the PIN

launcher.state.collect { state -> } // Unlocked, FullLocked, BasicOnly, SetupNeeded(reason), Failed(steps)
```

<details>
<summary>All feature switches</summary>

Each is `true` (usable) by default and works only as Device Owner.

| Switch | When `false` | Android restriction |
|---|---|---|
| `camera` | Camera off | `setCameraDisabled` |
| `bluetooth` | Bluetooth off | `DISALLOW_BLUETOOTH` |
| `screenshots` | Screenshots and screen recording blocked | `setScreenCaptureDisabled` |
| `volume` | Volume cannot be changed | `DISALLOW_ADJUST_VOLUME` |
| `usb` | No USB file transfer | `DISALLOW_USB_FILE_TRANSFER` |
| `installApps` | No installs, from the Play Store or files, and no Play Store updates | `DISALLOW_INSTALL_APPS` |
| `uninstallApps` | No app can be uninstalled | `DISALLOW_UNINSTALL_APPS` |
| `wifiSettings` | Wi-Fi networks cannot be changed | `DISALLOW_CONFIG_WIFI` |
| `mobileNetworkSettings` | Mobile network settings cannot be changed | `DISALLOW_CONFIG_MOBILE_NETWORKS` |
| `hotspot` | No hotspot or tethering | `DISALLOW_CONFIG_TETHERING` |
| `airplaneMode` | Airplane mode cannot be turned on | `DISALLOW_AIRPLANE_MODE` |
| `location` | Location off and cannot be turned on | `DISALLOW_SHARE_LOCATION` |
| `sms` | No SMS | `DISALLOW_SMS` |
| `dateTime` | Date, time and time zone cannot be changed | `DISALLOW_CONFIG_DATE_TIME` |
| `sdCard` | SD cards and other removable storage are not mounted | `DISALLOW_MOUNT_PHYSICAL_MEDIA` |

There is no microphone switch on purpose: Android's restriction mutes the microphone, and emergency calls would have no sound.

</details>

### 📄 Policy as JSON

Save the policy of one phone and give it to others, from a file, a QR code or your own server:

```kotlin
val json: String? = launcher.exportPolicy()       // includes the admin's changes on the phone; null before the first lock
launcher.importPolicy(activity, json)             // replaces the policy and locks

val policy = LockPolicy.fromJson(json)            // or work with the policy itself
val text = policy.toJson()
```

```json
{
  "version": 1,
  "allowedApps": ["com.google.android.calculator"],
  "helperApps": ["com.google.android.gms"],
  "features": { "camera": false, "installApps": false, "sms": false }
}
```

Switches that are left out stay usable. Unknown keys, a wrong `version` or a bad package name throw `IllegalArgumentException` and change nothing, so a typo such as `"camra": false` is never ignored. The PIN is not part of the JSON.

<details>
<summary>Turning direct boot off for the home screen</summary>

Only if your `Application.onCreate` cannot run before the storage is unlocked. Add to your app's manifest:

```xml
<activity
    android:name="io.github.vivekkumar9798.launcher.ui.LauncherHomeActivity"
    android:directBootAware="false"
    tools:replace="android:directBootAware" />
```

After a restart the phone's own launcher then opens first. The library reopens its home screen when Android reports that the phone has started (`BOOT_COMPLETED`); that path is not tested on an emulator, because the Pixel launcher hands over by itself.

</details>

> [!TIP]
> `VRLauncher.lock(activity, ...)` uses its list only the first time. After that the saved policy wins, so changes the admin made on the phone are kept.

<a id="screens"></a>

## 📱 Screens

| Screen | What it does |
|---|---|
| **Setup** | Creates the admin PIN (4 to 12 digits). Without Device Owner it shows a checklist and offers Basic mode. |
| **Home** | Allowed apps, clock, battery and the lock state. Back does nothing. |
| **Admin** | Press and hold the shield in the top corner, then enter the PIN. Allow, hide or block apps, set app permissions, switch features, pause or remove the lock. |
| **Safe screen** | If the home screen crashes three times within a minute, a simple screen with only the PIN, "Try again" and "Remove the lock" takes its place. A restart gives the normal home screen another chance. |

> [!WARNING]
> The PIN is stored as a PBKDF2 hash. After 5 wrong tries the wait starts at 30 seconds and doubles up to 1 hour, also across restarts. **There is no way around a forgotten PIN:** the phone must be factory reset from recovery mode.

<a id="deep-links"></a>

## 🔗 Deep links

The scheme is your application ID, so two apps with this library do not clash.

| Link | What it does | PIN |
|---|---|:---:|
| `com.your.app://launcher/home` | Opens the home screen | ➖ |
| `com.your.app://launcher/open?app=PACKAGE` | Opens the app, only if it is allowed | ➖ |
| `com.your.app://launcher/admin` | Opens the admin menu | 🔑 |
| `com.your.app://launcher/allow?app=PACKAGE` | Asks the admin to confirm, then allows the app | 🔑 |

Any app or web page can send these links. No link can unlock, remove or change the lock without the PIN, and invalid links are ignored.

<a id="testing"></a>

## 🧪 Testing

```bash
./gradlew :launcher:testDebugUnitTest                # engine, storage, PIN, links, crash guard
scripts/device-owner-tests.sh emulator-5554          # every restriction is applied and undone
./gradlew :app:assembleDebug && scripts/lock_flow_test.py emulator-5554 [screenshot folder]
scripts/call_return_test.py emulator-5554            # "Return to call" with a test emergency number
```

> [!CAUTION]
> The scripts refuse anything that is not an emulator, because they take over the device. `lock_flow_test.py` opens the emergency dialer but never places an emergency call. `call_return_test.py` registers 5550100 as a test emergency number in the emulator (the modem is simulated), calls it, presses Home, returns to the call and ends it.

`lock_flow_test.py` drives the sample app through the whole lock: setup, Full lock, reboot, admin panel, deep links, emergency dialer, safe screen, pause, removal and Basic mode.

### ✅ Tested on

All on emulators (Google APIs images, x86_64).

| Android | Full flow | Device tests | Notes |
|---|:---:|:---:|---|
| 15 (API 35) | 🟢 83 / 83 | 🟢 7 / 7 | Ordinary calls fail; "Return to call" checked, 8 / 8 |
| 11 (API 30) | 🟢 83 / 83 | 🟢 7 / 7 | |
| 9 (API 28) | 🟢 79 / 79 | 🟢 7 / 7 | Basic mode to Full lock checked by hand: adb cannot remove that admin afterwards on Android 9 |
| 7 (API 24) | 🟢 18 / 18, Basic mode only | ➖ | Full lock needs Android 9 |
| 16 (API 36) | 🟢 85 / 85 | 🟢 8 / 8 | Includes the 10 newer switches and turning SMS off and on from the admin panel. "System UI isn't responding" shows after a reboot on this emulator; the script taps "Wait" |

Unit tests: 82, all passing.

> [!NOTE]
> The full flow and the Android 9, 11 and 7 rows were run before "Return to call" was added. Not tested yet: real phones, QR setup and Play Protect, Android 8, 10, 12 to 14 and 17, the 10 newer switches on Android 9 to 15, and the speed of the PIN check on a real phone (about 3 seconds on these emulators).

<a id="known-limits"></a>

## ⚠️ Known limits

- The lock does not filter content inside an allowed app. If a browser is allowed, the web is open.
- Android lets its own phone app open even in Lock Task mode. Ordinary calls from it are blocked, but its screens (call log, contacts) can be seen if another app opens it.
- The library declares `READ_PHONE_STATE`, used only for "Return to call". To drop it, add `<uses-permission android:name="android.permission.READ_PHONE_STATE" tools:node="remove" />` to your app's manifest. The lock still works, but after pressing Home during a call there is no way back to the call screen until it ends.
- Crashes that are not Java exceptions (native crashes, "app not responding") are not counted for the safe screen. A crash while your `Application` starts cannot be caught by any screen.
- After a restart the phone's own launcher would open first, because before the storage is unlocked Android only starts screens that support direct boot. The home screen supports direct boot, so Android opens it at once: it shows "The phone is starting" with an emergency call button, already in lock task mode, and turns into the normal home screen when the storage is unlocked. This means your `Application.onCreate` also runs before the storage is unlocked. If it reads `SharedPreferences`, files or a database there, move that work later, or turn direct boot off for the home screen (see below); the phone's own launcher then shows for a few seconds after a restart.
- Only tested on emulators. Phones from Realme, Xiaomi, Samsung and others may behave differently.

<a id="layout"></a>

## 📂 Project layout

```
launcher/   the library: engine, Android platform, screens, deep links, storage
app/        sample app; its debug build adds test helpers
scripts/    emulator-only test scripts
docs/       plan, GIFs, screenshots and banner
```

<p align="center"><sub>Built with Kotlin and framework Views · No ads, no tracking, no network access</sub></p>

<p align="center"><sub>Keywords: Android kiosk mode, kiosk launcher, lockdown launcher, Device Owner, Lock Task mode, COSU, single app mode, app whitelist, MDM, parental control</sub></p>
