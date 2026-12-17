# VRLauncher

An Android library that turns a phone into a locked device: only the apps you allow can run. Add the `launcher` module, call one line, and the phone locks.

```kotlin
// In onCreate of your first Activity
VRLauncher.lock(this)                                   // only your app
VRLauncher.lock(this, "com.google.android.calculator")  // your app and one more
```

The library brings its own home screen, admin PIN, admin panel, setup screen and deep links. You add nothing to your manifest. Framework Views only; the one runtime dependency is kotlinx-coroutines-core.

## See it in action

All clips and screenshots are from the sample app in this repo, running on an Android 15 emulator. A white circle shows each tap.

| One line locks the phone | Admin panel | Safe screen after crashes |
|:---:|:---:|:---:|
| <img src="docs/gifs/one_line_lock.gif" width="240" /> | <img src="docs/gifs/admin_panel.gif" width="240" /> | <img src="docs/gifs/safe_screen.gif" width="240" /> |
| The first call asks for an admin PIN, then the phone locks. The notification panel does not open, and only allowed apps are on the home screen. | Press and hold the shield, enter the PIN, allow YouTube, and switch the camera off and on. YouTube appears on the home screen at once. | The home screen crashes three times. A simple screen with only the PIN takes over, the phone stays locked, and "Try again" brings the home screen back. |

| Basic mode setup | Deep links | Emergency call |
|:---:|:---:|:---:|
| <img src="docs/gifs/basic_mode_setup.gif" width="240" /> | <img src="docs/gifs/deep_links.gif" width="240" /> | <img src="docs/gifs/emergency_call.gif" width="240" /> |
| Without Device Owner, setup lists what is missing and offers Basic mode. The home screen then says the phone is not fully locked. | The admin link asks for the PIN. An open link starts an allowed app, and a link to Settings shows "This app is not allowed". | The emergency dialer opens while the phone is locked. |

| Home | Admin: apps | Admin: features | App permissions | Setup checklist | Basic mode | Safe screen |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/home.png" width="110" /> | <img src="docs/screenshots/admin-apps.png" width="110" /> | <img src="docs/screenshots/admin-features.png" width="110" /> | <img src="docs/screenshots/admin-permissions.png" width="110" /> | <img src="docs/screenshots/setup.png" width="110" /> | <img src="docs/screenshots/basic-mode.png" width="110" /> | <img src="docs/screenshots/safe-screen.png" width="110" /> |

## Two modes

| | Full lock | Basic mode |
|---|---|---|
| Needs | Device Owner (one-time setup) | The "Default home app" popup |
| Other apps | Blocked by Android itself (Lock Task mode) | Hidden from the home screen, but can still be opened |
| Settings, Recents, notification panel | Blocked | Still available |
| Status bar and navigation bar | Hidden on our screens and in your app | Visible |
| Android | 9 (API 28) or later | 7 (API 24) or later |

Basic mode is never shown as locked. The home screen always says "This phone is not fully locked".

## Making the app Device Owner

No line of code can do this. Android requires a one-time setup.

**USB, for development.** Remove every account from the phone, then:

```
adb shell dpm set-device-owner com.your.app/io.github.vivekkumar9798.launcher.admin.LauncherAdminReceiver
```

Make your debug build `android:testOnly="true"` (see `app/src/debug/AndroidManifest.xml`), so that `adb shell dpm remove-active-admin ...` can undo it without a factory reset.

**QR code, for real users.** Factory reset the phone, tap the welcome screen six times and scan a provisioning QR code. The library answers Android's provisioning questions (`ProvisioningActivity`). This has not been tested yet: Play Protect may block an app that is not on Google's list during setup.

If the app is not Device Owner, `lock()` shows a setup screen that lists what is missing and offers Basic mode. If the app becomes Device Owner later, the next screen that opens turns Basic mode into Full lock.

## What Full lock does

| Item | Default | How |
|---|---|---|
| Apps not on the list, Settings, Play Store | Blocked | `setLockTaskPackages` |
| Recents and notification panel | Blocked | `setLockTaskFeatures` |
| Home button | Returns to our home screen | `LOCK_TASK_FEATURE_HOME` |
| Power menu and screen lock | Work | `GLOBAL_ACTIONS`, `KEYGUARD` |
| Another launcher, uninstalling the app | Blocked | Persistent preferred home, `setUninstallBlocked` |
| Safe mode, new users, factory reset from Settings | Blocked | User restrictions |
| Ordinary phone calls | Blocked until the admin allows the phone app | `DISALLOW_OUTGOING_CALLS` |
| Emergency calls | Always work | An "Emergency call" button on the home screen. During a call it becomes "Return to call" |
| `READ_PHONE_STATE` for this app | Granted during Full lock, handed back on removal | `setPermissionGrantState`, only to see that a call is in progress |
| Camera, Bluetooth, screenshots, volume, USB file transfer | Allowed, each with a switch | Policy options |

## API

```kotlin
val launcher = VRLauncher.get(context)

launcher.lock(activity, LockPolicy(
    allowedApps = setOf("com.google.android.calculator"),
    helperApps = setOf("com.google.android.gms"),   // may run, not shown
    camera = false,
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

`VRLauncher.lock(activity, ...)` uses its list only the first time. After that the saved policy wins, so changes the admin made on the phone are kept.

## Screens

- **Setup:** creates the admin PIN (4 to 12 digits). Without Device Owner it shows a checklist and offers Basic mode.
- **Home:** allowed apps, clock, battery, and the lock state. Back does nothing.
- **Admin:** press and hold the shield in the top corner, then enter the PIN. Allow, hide or block apps, set app permissions, switch features, pause or remove the lock.
- **Safe screen:** if the home screen crashes three times within a minute, a simple screen with only the PIN, "Try again" and "Remove the lock" takes its place. A restart of the phone gives the normal home screen another chance.

The PIN is stored as a PBKDF2 hash. After 5 wrong tries the wait starts at 30 seconds and doubles up to 1 hour, also across restarts. **There is no way around a forgotten PIN:** the phone must be factory reset from recovery mode.

## Deep links

The scheme is your application ID, so two apps with this library do not clash.

| Link | What it does | PIN |
|---|---|---|
| `com.your.app://launcher/home` | Opens the home screen | No |
| `com.your.app://launcher/open?app=PACKAGE` | Opens the app, only if it is allowed | No |
| `com.your.app://launcher/admin` | Opens the admin menu | Yes |
| `com.your.app://launcher/allow?app=PACKAGE` | Asks the admin to confirm, then allows the app | Yes |

Any app or web page can send these links. No link can unlock, remove or change the lock without the PIN, and invalid links are ignored.

## Known limits

- The lock does not filter content inside an allowed app. If a browser is allowed, the web is open.
- Android lets its own phone app open even in Lock Task mode. Ordinary calls from it are blocked, but its screens (call log, contacts) can be seen if another app opens it.
- The library declares `READ_PHONE_STATE`, used only for "Return to call". To drop it, add `<uses-permission android:name="android.permission.READ_PHONE_STATE" tools:node="remove" />` to your app's manifest; the lock still works, but after pressing Home during a call there is no way back to the call screen until it ends.
- Crashes that are not Java exceptions (native crashes, "app not responding") are not counted for the safe screen. A crash while your `Application` starts cannot be caught by any screen.
- Only tested on emulators. Phones from Realme, Xiaomi, Samsung and others may behave differently.

## Testing

```
./gradlew :launcher:testDebugUnitTest                # engine, storage, PIN, links, crash guard
scripts/device-owner-tests.sh emulator-5554          # every restriction is applied and undone
./gradlew :app:assembleDebug && scripts/lock_flow_test.py emulator-5554 [screenshot folder]
```

Both scripts refuse anything that is not an emulator, because they take over the device. `lock_flow_test.py` drives the sample app through the whole lock: setup, Full lock, reboot, admin panel, deep links, emergency dialer, safe screen, pause, removal and Basic mode. It opens the emergency dialer but never places an emergency call. `call_return_test.py` checks "Return to call": it registers 5550100 as a test emergency number in the emulator (the modem is simulated), calls it, presses Home, returns to the call and ends it.

### Tested on

All on emulators (Google APIs images, x86_64). The "full flow" is `lock_flow_test.py`; "device tests" is `device-owner-tests.sh`.

| Android | Full flow | Device tests | Notes |
|---|---|---|---|
| 15 (API 35) | 83 of 83 | 7 of 7 | Also checked: ordinary calls fail, and a call to a test emergency number connects and shows the call screen while locked |
| 11 (API 30) | 83 of 83 | 7 of 7 | |
| 9 (API 28) | 79 of 79 | 7 of 7 | Turning Basic mode into Full lock checked by hand, because adb cannot remove that admin afterwards on Android 9 |
| 7 (API 24) | Basic mode only, 18 of 18 | Not run | Full lock needs Android 9 |

Unit tests: 74, all passing.

Not tested yet: real phones, QR setup and Play Protect, Android 8, 10, 12 to 14 and 16 or later, and the speed of the PIN check on a real phone (about 3 seconds on these emulators).
