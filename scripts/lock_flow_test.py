#!/usr/bin/env python3
"""Drives the sample app through the whole lock on an emulator. Refuses physical phones.

Usage: scripts/lock_flow_test.py emulator-5554 [screenshot folder] [--basic]
--basic, after the folder, runs only the setup and Basic mode part.
Build first: ./gradlew :app:assembleDebug
"""
import os, re, subprocess, sys, time

SERIAL = sys.argv[1] if len(sys.argv) > 1 else ""
SHOTS = sys.argv[2] if len(sys.argv) > 2 else None
ADB = os.path.join(os.environ.get("ANDROID_HOME", os.path.expanduser("~/Library/Android/sdk")), "platform-tools/adb")
APP = "com.vrlauncherrestriction"
LIB = "io.github.vivekkumar9798.launcher"
ADMIN = f"{APP}/{LIB}.admin.LauncherAdminReceiver"
CLOCK = "com.google.android.deskclock"
APK = os.path.join(os.path.dirname(__file__), "../app/build/outputs/apk/debug/app-debug.apk")
failures = []


def adb(*args):
    return subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True, text=True, timeout=180)


def sh(command):
    done = adb("shell", command)
    return (done.stdout + done.stderr).strip()


def check(name, passed, detail=""):
    print(("PASS  " if passed else "FAIL  ") + name + ("" if passed else f"  [{detail}]"), flush=True)
    if not passed:
        failures.append(name)


def until(condition, seconds=20):
    end = time.time() + seconds
    while time.time() < end:
        if condition():
            return True
        time.sleep(0.7)
    return False


def locked():
    return "mLockTaskModeState=LOCKED" in sh("dumpsys activity activities | grep mLockTaskModeState")


def front():
    return sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity|ResumedActivity:'")


def screen():
    """The UI on screen, or "" if the dump failed. A failed dump must not leave an old file to read."""
    sh("rm -f /data/local/tmp/ui.xml")
    if "dumped" not in sh("uiautomator dump /data/local/tmp/ui.xml"):
        return ""
    xml = sh("cat /data/local/tmp/ui.xml")
    # Slow emulators show "System UI isn't responding" and the like, mostly after a reboot. Waiting is
    # what a user would do. The dialog belongs to another app, so it is noted, not counted as a failure.
    if "t responding" in xml and 'text="Wait"' in xml:
        print("NOTE  dismissed: " + ", ".join(re.findall(r'text="([^"]*t responding)"', xml)), flush=True)
        x1, y1, x2, y2 = map(int, re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml).groups())
        sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
        time.sleep(1)
        return ""
    return xml


def find(key):
    for node in re.findall(r"<node [^>]*>", screen()):
        if f'resource-id="{key}"' in node or re.search(rf'text="{key if key.endswith(".*") else re.escape(key)}"', node, re.I):
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(key, hold=False):
    where = []
    if not until(lambda: where.append(find(key)) or where[-1]):
        check(f"find '{key}' on screen", False, front())
        return
    x, y = where[-1]
    sh(f"input swipe {x} {y} {x} {y} 1200" if hold else f"input tap {x} {y}")
    time.sleep(0.8)


def shot(name):
    if SHOTS:
        with open(os.path.join(SHOTS, f"{name}.png"), "wb") as out:
            out.write(subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True).stdout)


def wait_for_boot():
    adb("wait-for-device")
    until(lambda: sh("getprop sys.boot_completed") == "1", 180)
    sh("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")


def effective_restrictions():
    """The restrictions in force for user 0. The rest of the dump lists guest defaults such as no_sms."""
    dump = sh("dumpsys user")
    return dump.split("Effective restrictions:", 1)[-1].split("Can have profile", 1)[0]


def open_settings():
    sh("am start -a android.settings.SETTINGS")
    return until(lambda: "com.android.settings" in front(), 5)


def type_pin(pin):
    until(lambda: find("1"))
    for digit in pin:
        tap(digit)
    tap(f"{APP}:id/vrlauncher_done")


def enter_pin(pin):
    tap(f"{APP}:id/vrlauncher_admin", hold=True)
    type_pin(pin)


def create_pin():
    type_pin("1234")
    until(lambda: find("Repeat the PIN"))
    type_pin("1234")


def home():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(1.5)


def api():
    return int(sh("getprop ro.build.version.sdk"))


def shown(window):
    if "isVisible=" in window:
        return "isVisible=true" in window
    return "isReadyForDisplay()=true" in window  # Android 7 has no isVisible.


def bars():
    """The system bars that are visible now, for example {'statusBars'}."""
    if api() < 31:
        windows = re.split(r"\n  Window #", sh("dumpsys window windows"))
        return {name for name in ("StatusBar", "NavigationBar0", "NavigationBar")
                for window in windows if f" {name}}}:" in window.split("\n")[0] and shown(window)}
    found = re.findall(r"type=(statusBars|navigationBars)[^\n]*?visible=true", sh("dumpsys window displays"))
    return set(found)


def bars_hidden():
    return until(lambda: not bars(), 6)


def panel_opens():
    """Swipes down from both top corners and asks the system to open the panel."""
    opened = False
    for action in ("input swipe 300 5 300 1300 300", "input swipe 900 5 900 1300 300", "cmd statusbar expand-settings"):
        sh(action)
        time.sleep(1.5)
        opened = opened or re.search("NotificationShade|StatusBar", sh("dumpsys window | grep mCurrentFocus")) is not None
        sh("cmd statusbar collapse")
        time.sleep(0.7)
    return opened


def restrictions():
    return sh("dumpsys user | grep -E 'no_safe_boot|no_add_user|no_factory_reset|no_outgoing_calls'")


VIDEO = "com.google.android.youtube"


def link(path):
    sh(f"am start -a android.intent.action.VIEW -d '{APP}://launcher/{path}'")
    time.sleep(2.5)


def open_link(uri):
    """Calls openLink() in the host app and returns its result."""
    adb("logcat", "-c")
    sh(f"am start -n {APP}/.OpenLinkActivity -d '{uri}'")
    found = []
    until(lambda: found.extend(re.findall(rf"OpenLink\s*: {re.escape(uri)} = (\w+)", sh("logcat -d -s OpenLink"))) or found, 8)
    time.sleep(1.5)
    return found[-1] if found else None


def camera_permission():
    return sh(f"dumpsys package {VIDEO} | grep 'android.permission.CAMERA: granted'")


def search_video():
    tap(f"{APP}:id/vrlauncher_search")
    sh("input text youtube")
    until(lambda: find("YouTube"))


def admin_panel_and_links():
    """Starts with the admin menu open and ends on the home screen, with the app list as it was."""
    tap("Apps and restrictions")
    check("admin panel opens", until(lambda: "AdminActivity" in front()), front())
    check("both bars are hidden in the admin panel", bars_hidden(), bars())
    until(lambda: find("Clock"))
    shot("admin-apps")
    search_video()
    tap(f"{APP}:id/vrlauncher_switch")
    tap(f"{APP}:id/vrlauncher_row_title")
    check("both bars are hidden after the keyboard closes", bars_hidden(), bars())
    shot("admin-app")
    tap("Permissions")
    shot("admin-permissions")
    for _ in range(4):
        if find("Take pictures and videos.*"):
            break
        sh("input swipe 500 1400 500 700 600")
        time.sleep(0.8)
    tap("Take pictures and videos.*")
    tap("Always deny")
    check("a permission can be fixed to deny", until(lambda: "POLICY_FIXED" in camera_permission(), 6), camera_permission())
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1)
    sh("input keyevent KEYCODE_BACK") if find("Search apps") is None and find(f"{APP}:id/vrlauncher_tab_features") is None else None
    tap(f"{APP}:id/vrlauncher_tab_features")
    tap("Bluetooth")
    check("a feature can be switched off", until(lambda: "no_bluetooth" in sh("dumpsys user"), 6))
    shot("admin-features")
    tap("Bluetooth")
    check("a feature can be switched on again", until(lambda: not re.search(r"no_bluetooth\b", sh("dumpsys user")), 6))
    for _ in range(6):
        if find("SMS"):
            break
        sh("input swipe 500 1600 500 600 600")
        time.sleep(0.8)
    shot("admin-features-more")
    tap("SMS")
    check("a newer feature can be switched off", until(lambda: re.search(r"no_sms\b", effective_restrictions()), 6))
    tap("SMS")
    check("a newer feature can be switched on again", until(lambda: not re.search(r"no_sms\b", effective_restrictions()), 6))
    home()
    check("a newly allowed app is on the home screen", until(lambda: find("YouTube"), 8))
    check("the phone is still locked", locked())

    link(f"open?app={VIDEO}")
    check("open link starts an allowed app", until(lambda: VIDEO in front(), 8), front())
    home()
    result = open_link("vnd.youtube:abc")
    check("openLink opens an allowed app", result == "OPENED" and until(lambda: VIDEO in front(), 8), f"{result} {front()}")
    home()
    result = open_link("https://example.com")
    check("openLink blocks a link for a blocked browser", result == "BLOCKED" and "chrome" not in front(), f"{result} {front()}")
    result = open_link("nosuchscheme:abc")
    check("openLink reports that no app can open a link", result == "NO_APP", result)
    link("open?app=com.android.settings")
    check("open link does not start a blocked app", "com.android.settings" not in front(), front())
    for path in ("unlock", "release", "allow?app=bad", "home/admin"):
        link(path)
    check("unknown links change nothing", locked() and find("1") is None, front())
    link("admin")
    check("admin link asks for the PIN", until(lambda: find("Enter the admin PIN") is not None) and find("Apps and restrictions") is None)
    home()
    sh("input keyevent KEYCODE_BACK")
    sh(f"am start -n {APP}/{LIB}.ui.AdminActivity")
    time.sleep(2)
    check("admin screen cannot be opened from outside", "AdminActivity" not in front(), front())

    enter_pin("1234")
    tap("Apps and restrictions")
    search_video()
    tap(f"{APP}:id/vrlauncher_switch")
    home()
    check("a blocked app leaves the home screen", find("YouTube") is None)
    link(f"allow?app={VIDEO}")
    until(lambda: find("Enter the admin PIN"))
    check("allow link changes nothing before the PIN", find("Allow this app") is None)
    type_pin("1234")
    tap("Allow this app")
    check("allow link adds the app after the PIN", until(lambda: find("YouTube"), 8))


def prepare():
    if not SERIAL.startswith("emulator-") or "1" not in (sh("getprop ro.kernel.qemu"), sh("getprop ro.boot.qemu")):
        sys.exit("Give the serial of a running emulator")
    wait_for_boot()
    print("Android API", sh("getprop ro.build.version.sdk"))


def main():
    stock_restrictions = restrictions()
    stock_home = home_app().splitlines()[-1].split("/")[0]
    adb("install", "-r", "-t", APK)
    if api() >= 33:
        # Otherwise YouTube's first-run notification prompt covers it, and the checks that it opened fail.
        sh(f"pm grant {VIDEO} android.permission.POST_NOTIFICATIONS")
    home()
    check("installing does not replace the home app", LIB not in front(), front())
    check("set device owner", until(lambda: sh(f"dpm set-device-owner {ADMIN}").startswith("Success"), 90))

    sh(f"am start -n {APP}/.MainActivity")
    create_pin()
    check("one line locks the phone", until(locked))
    check("host app stays in front", until(lambda: f"{APP}/.MainActivity" in front()), front())
    check("Settings does not open", not open_settings(), front())
    check("both bars are hidden in the host app", bars_hidden(), bars())
    check("status bar panel does not open in the host app", not panel_opens())
    home()
    check("Home opens our home screen", "LauncherHomeActivity" in front(), front())
    shot("2-home")
    check("both bars are hidden on home", bars_hidden(), bars())
    check("status bar panel does not open on home", not panel_opens())
    sh("input swipe 540 1910 540 900 900")
    time.sleep(1.5)
    check("navigation bar swipe does not open Recents", "LauncherHomeActivity" in front(), front())
    sh("input keyevent KEYCODE_APP_SWITCH")
    time.sleep(1.5)
    check("Recents does not open", "LauncherHomeActivity" in front(), front())
    sh("input keyevent KEYCODE_BACK")
    check("Back does nothing on home", "LauncherHomeActivity" in front(), front())
    tap("Clock")
    check("an allowed app opens", until(lambda: CLOCK in front()), front())
    check("still locked inside the allowed app", locked())
    home()

    adb("reboot")
    time.sleep(8)
    wait_for_boot()
    check("locked again after a reboot", until(locked, 90), front())
    check("our home screen is in front after a reboot", until(lambda: "LauncherHomeActivity" in front()), front())
    events = sh("logcat -d -b events | grep -E 'wm_create_activity|ssm_user_unlocked'")
    check("the phone's own launcher never opens after a reboot", f"{stock_home}/" not in events, stock_home)
    order = [line for line in events.splitlines() if "LauncherHomeActivity" in line or "ssm_user_unlocked" in line]
    check("our home screen opens before the storage is unlocked",
          bool(order) and "LauncherHomeActivity" in order[0], "\n".join(order[:2]))
    # Right after a reboot the emulator is busy for a minute; the home screen is in front but slow to draw.
    until(lambda: find(f"{APP}:id/vrlauncher_admin"), 120)

    enter_pin("9999")
    until(lambda: find("Wrong PIN."), 30)  # Hashing the PIN takes seconds on an emulator.
    check("a wrong PIN opens nothing", find("Pause the lock") is None and locked())
    check("both bars stay hidden behind the PIN pad", bars_hidden(), bars())
    sh("input keyevent KEYCODE_BACK")
    enter_pin("1234")
    admin_panel_and_links()
    emergency_and_crashes()
    enter_pin("1234")
    tap("Pause the lock")
    check("pause ends the lock", until(lambda: not locked()))
    shot("3-paused")
    check("both bars are back while paused", until(lambda: len(bars()) == 2, 6), bars())
    check("status bar panel opens while paused", panel_opens())
    check("Settings opens while paused", open_settings(), front())
    home()
    tap("Lock again")
    check("lock again works", until(locked), front())
    check("both bars are hidden again", bars_hidden(), bars())

    enter_pin("1234")
    tap("Remove the lock")
    tap(f"{APP}:id/vrlauncher_confirm")  # The title has the same text as the button.
    check("remove ends the lock", until(lambda: not locked()))
    home()
    check("the phone's own home app is back", LIB not in front(), front())
    check("app permission is handed back", "POLICY_FIXED" not in camera_permission(), camera_permission())
    check("restrictions are gone", restrictions() == stock_restrictions, restrictions())
    check("Settings opens after removal", open_settings(), front())
    sh(f"dpm remove-active-admin {ADMIN}")


STOCK_HOME = ""
HOME_POPUP = "permissioncontroller"  # Before Android 10 it is a Settings page. See basic_mode.


def home_app():
    return sh("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")


def refuse_home_popup():
    if api() >= 29:
        tap("Cancel")
        return
    # Android 9 and older make a newly enabled home screen the default at once, and on the emulator its
    # Settings page does not take another choice. So the other launcher is chosen the way Settings would.
    sh(f"cmd package set-home-activity {STOCK_HOME}")
    for _ in range(3):
        if APP in front():
            break
        sh("input keyevent KEYCODE_BACK")
        time.sleep(1.5)


def accept_home_popup():
    tap("Use Basic mode")
    until(lambda: HOME_POPUP in front(), 8)
    if HOME_POPUP == "settings" and until(lambda: find("Home app"), 4):
        tap("Home app")  # Android 9 and older open the list of default apps first.
    tap("VRLauncherRestriction")
    # After an earlier choice Android opens its Settings page instead, where one tap is enough.
    if until(lambda: find("Set as default"), 3):
        tap("Set as default")
    check("the app is the default home app", until(lambda: APP in home_app(), 6))
    for _ in range(3):  # Android 9 and older leave two Settings pages open.
        if "settings" not in front():
            break
        sh("input keyevent KEYCODE_BACK")
        time.sleep(1.5)


SAFE = "The home screen stopped working"


def crash_home(times):
    sh(f"run-as {APP} sh -c 'mkdir -p files; echo {times} > files/crash-home'")
    sh(f"am start -n {APP}/.MainActivity")
    time.sleep(2)
    home()


def emergency_and_crashes():
    """Starts and ends locked on the home screen. Opens the emergency dialer but never calls."""
    check("ordinary calls are blocked", "no_outgoing_calls" in sh("dumpsys user"))
    tap("Emergency call")
    check("the emergency dialer opens while locked", until(lambda: "EmergencyDialer" in front(), 8) and locked(), front())
    shot("6-emergency")
    home()
    check("Home leaves the emergency dialer", "LauncherHomeActivity" in front(), front())

    crash_home(1)
    time.sleep(5)
    home()
    check("one crash brings back the normal home screen", until(lambda: find("Clock"), 10) and find(SAFE) is None, front())
    check("still locked after a crash", until(locked, 8))
    time.sleep(60)
    crash_home(3)
    for _ in range(4):  # Android may wait for Home to be pressed after a crash.
        if until(lambda: find(SAFE), 6):
            break
        home()
    check("three crashes open the safe screen", find(SAFE) is not None, front())
    check("the safe screen is locked", until(locked, 8) and not open_settings(), front())
    check("both bars are hidden on the safe screen", bars_hidden(), bars())
    check("the safe screen offers an emergency call", find("Emergency call") is not None)
    home()
    link("admin")
    check("the safe screen stays until the PIN is entered", find(SAFE) is not None and find("Try again") is None)
    type_pin("9999")
    until(lambda: find("Wrong PIN."), 30)
    check("a wrong PIN does not open the safe screen's actions", find("Try again") is None)
    type_pin("1234")
    tap("Try again")
    check("Try again brings back the home screen", until(lambda: find("Clock"), 10) and find(SAFE) is None and locked(), front())


def basic_mode():
    """Setup and Basic mode, on a phone where the app is not Device Owner."""
    global HOME_POPUP
    HOME_POPUP = "permissioncontroller" if api() >= 29 else "settings"
    sh(f"dpm remove-active-admin {ADMIN}")  # Start clean, even after an interrupted run.
    adb("uninstall", APP)
    global STOCK_HOME
    stock_home = STOCK_HOME = home_app().split()[-1]
    sh(f"cmd package set-home-activity {stock_home}")  # Like a real phone, where a default was chosen.
    adb("install", "-r", "-t", APK)
    sh(f"pm clear {APP}")
    adb("logcat", "-b", "crash", "-c")
    sh(f"am start -n {APP}/.MainActivity")
    create_pin()
    check("setup shows what is missing", until(lambda: find("Use Basic mode"), 10) and find("Full lock") is not None, front())
    shot("4-setup")
    if api() < 28:
        check("setup says Full lock needs Android 9", find("Not available. Needs Android 9 or later.") is not None and
              find("How to set up Full lock") is None)
    else:
        tap("How to set up Full lock")
        check("setup explains Full lock", until(lambda: "dpm set-device-owner" in screen(), 6))
        shot("4-full-lock-help")
        sh("input keyevent KEYCODE_BACK")

    tap("Use Basic mode")
    until(lambda: HOME_POPUP in front(), 8)
    shot("4-home-role")
    refuse_home_popup()
    check("refusing the popup returns to setup", until(lambda: "SetupActivity" in front(), 6), front())
    for path in ("home", "admin", f"open?app={CLOCK}"):
        link(path)
    check("links do not crash an unfinished setup", APP not in sh("logcat -d -b crash"))
    home()
    check("refusing keeps the phone's own home app", LIB not in front(), front())

    sh(f"am start -n {APP}/.MainActivity")
    tap("Use Basic mode")
    accepted = until(lambda: "permissioncontroller" in front() or "settings" in front(), 8)
    check("the home app can still be chosen after a refusal", accepted, front())
    sh("input keyevent KEYCODE_BACK")
    sh(f"am force-stop {APP}; am start -n {APP}/.MainActivity")
    accept_home_popup()
    time.sleep(2)
    home()
    check("basic mode: our home screen opens", "LauncherHomeActivity" in front(), front())
    check("basic mode shows the allowed app", find("Clock") is not None)
    check("basic mode says it is not locked", find("This phone is not fully locked. The app is only the home screen.") is not None)
    check("basic mode: the phone is not locked", not locked())
    check("basic mode: both bars are visible", len(bars()) == 2, bars())
    shot("5-basic")
    enter_pin("1234")
    check("basic mode does not offer to pause a lock", until(lambda: find("Apps and restrictions"), 8) and find("Pause the lock") is None)
    tap("Set up Full lock")
    check("the admin menu opens setup", until(lambda: "SetupActivity" in front(), 6), front())
    shot("5-setup-again")
    home()

    sh(f"cmd package set-home-activity {stock_home}")
    if api() >= 29:
        sh(f"cmd role add-role-holder android.app.role.HOME {stock_home.split('/')[0]}")
    time.sleep(2)
    sh(f"am start -n {APP}/.MainActivity")
    check("setup opens again when another home app was chosen", until(lambda: "SetupActivity" in front() and find("Use Basic mode"), 10), front())
    accept_home_popup()
    time.sleep(2)
    if api() < 29:
        # Before Android 10, adb makes an admin added this late a non-test admin, which adb can then never
        # remove without a factory reset. Checked once on Android 9 by hand: Basic mode became Full lock.
        home()
        remove_basic_mode()
        return
    check("Device Owner can be added to Basic mode", until(lambda: sh(f"dpm set-device-owner {ADMIN}").startswith("Success"), 60))
    home()
    sh(f"am start -n {APP}/.MainActivity")
    check("Basic mode becomes Full lock without another setup", until(locked, 10), front())
    home()
    check("the home screen says it is locked", until(lambda: find("Locked"), 6))
    sh(f"dpm remove-active-admin {ADMIN}")
    time.sleep(3)
    home()
    check("without Device Owner it never says locked", until(lambda: find("Locked") is None and not locked(), 8), front())
    remove_basic_mode()


def remove_basic_mode():
    enter_pin("1234")
    tap("Remove the lock")
    tap(f"{APP}:id/vrlauncher_confirm")
    time.sleep(2)
    home()
    check("basic mode: removal brings back the phone's home app", LIB not in front(), front())
    check("no crash", APP not in sh("logcat -d -b crash"))


def clean_up():
    if SERIAL.startswith("emulator-"):
        sh(f"dpm remove-active-admin {ADMIN}")
        adb("uninstall", APP)


def finish():
    print(f"{len(failures)} failed" if failures else "All passed")
    sys.exit(bool(failures))


if __name__ == "__main__":
    try:
        prepare()
        if "--basic" not in sys.argv and api() >= 28:
            main()
        basic_mode()
    finally:
        clean_up()
    finish()
