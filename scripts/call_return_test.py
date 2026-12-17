#!/usr/bin/env python3
"""Checks "Return to call" during a full lock on an emulator. Refuses physical phones.

Usage: scripts/call_return_test.py emulator-5554
Build first: ./gradlew :app:assembleDebug

The call goes to 5550100, which this script registers as an emergency number in the emulator's test mode and
removes at the end. The emulator's modem is simulated, so no real call is made. Never run this on a phone.
"""
import re, sys, time

import lock_flow_test as flow
from lock_flow_test import APP, ADMIN, APK, check, create_pin, find, front, home, locked, sh, tap, until

TEST_NUMBER = "5550100"
DIGITS = "zero one two three four five six seven eight nine".split()


def tap_node(pattern):
    for node in re.findall(r"<node [^>]*>", flow.screen()):
        if re.search(pattern, node):
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            return True
    return False


def in_call():
    return "mCallState=0" not in sh("dumpsys telephony.registry | grep mCallState")


def run():
    flow.prepare()
    if flow.api() < 28:
        sys.exit("Full lock needs Android 9 or later")
    sh("input keyevent KEYCODE_WAKEUP")
    flow.adb("install", "-r", "-t", APK)
    until(lambda: sh(f"dpm set-device-owner {ADMIN}").startswith("Success"), 60)
    sh(f"am start -n {APP}/.MainActivity")
    create_pin()
    check("the phone is locked", until(locked))
    check("the lock grants READ_PHONE_STATE", "READ_PHONE_STATE: granted=true" in sh(f"dumpsys package {APP}"))
    home()
    check("without a call the button says Emergency call", find("Emergency call") is not None)

    sh(f"cmd phone emergency-number-test-mode -a {TEST_NUMBER}")
    tap("Emergency call")
    time.sleep(2)
    for digit in TEST_NUMBER:
        tap_node(rf'resource-id="[^"]*:id/{DIGITS[int(digit)]}"')
    tap_node(r'resource-id="[^"]*:id/floating_action_button"')
    check("the test emergency call starts", until(in_call, 10))
    until(lambda: "InCallActivity" in front(), 8)

    home()
    check("during the call the button says Return to call", until(lambda: find("Return to call"), 8), front())
    tap("Return to call")
    check("Return to call opens the call screen", until(lambda: "InCallActivity" in front(), 6), front())
    tap_node(r'(content-desc|text)="(End call|Hang up)"')
    check("the call ends", until(lambda: not in_call(), 8))
    home()
    check("after the call the button says Emergency call again", until(lambda: find("Emergency call"), 8))


if __name__ == "__main__":
    try:
        run()
    finally:
        if flow.SERIAL.startswith("emulator-"):
            if in_call():
                tap_node(r'(content-desc|text)="(End call|Hang up)"')
            sh(f"cmd phone emergency-number-test-mode -r {TEST_NUMBER}")
            flow.clean_up()
    flow.finish()
