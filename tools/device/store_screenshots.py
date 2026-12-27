#!/usr/bin/env python3
"""Takes the Google Play screenshots of a signed release APK on an emulator, and checks its real notifications.

Installs the APK, chooses Cairo by hand, switches the alerts on, moves the emulator's clock to just before Asr, and waits for the
reminder and for the Adhan alert that the app itself sends. The screen is 1080x1920, because Play refuses a picture that is
more than twice as high as it is wide.   usage: store_screenshots.py <file.apk> <out folder>
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.wadhakkir"
APK, OUT = sys.argv[1], Path(sys.argv[2])
OUT.mkdir(parents=True, exist_ok=True)
problems = []


def adb(*args, check=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=120)
    if check and r.returncode:
        raise SystemExit(f"adb {args[0]} failed: {r.stderr.decode(errors='replace')}")
    return r.stdout


def sh(cmd):
    return adb("shell", cmd).decode(errors="replace")


def nodes():
    """Everything written on the screen: (text, x, y)."""
    for _ in range(4):
        raw = adb("exec-out", "uiautomator dump /dev/tty").decode(errors="replace")
        m = re.search(r"<hierarchy.*</hierarchy>", raw, re.S)
        if m:
            out = []
            for n in ET.fromstring(m.group(0)).iter("node"):
                x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n.get("bounds")))
                for text in {n.get("text"), n.get("content-desc")} - {""}:
                    out.append((text, (x1 + x2) // 2, (y1 + y2) // 2))
            return out
        time.sleep(2)
    return []


def find(text, exact=False, wait=15):
    end = time.time() + wait
    while True:
        for t, x, y in nodes():
            if t == text or (not exact and text in t):
                return x, y
        if time.time() > end:
            return None
        time.sleep(1)


def tap(text, exact=False, wait=15):
    at = find(text, exact, wait)
    if at is None:
        problems.append(f"not on the screen: {text}")
        return False
    sh(f"input tap {at[0]} {at[1]}")
    time.sleep(1.5)
    return True


def page(route):
    sh(f"am start -W --activity-single-top --activity-clear-top -n {PKG}/.MainActivity --es open_route '{route}'")
    time.sleep(4)


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap -p"))
    print("picture:", name)


def swipe(up=900):
    sh(f"input swipe 540 1500 540 {1500 - up} 500")
    time.sleep(1.5)


def clock(epoch):
    """Sets the clock and lets the running app hear of it, as when a user changes the time."""
    sh(f"date @{epoch}")
    sh("am broadcast -a android.intent.action.TIME_SET")
    time.sleep(4)


def wait_notification(words, seconds):
    end = time.time() + seconds
    while time.time() < end:
        dump = sh("dumpsys notification --noredact")
        mine = [r for r in dump.split("NotificationRecord(") if f"pkg={PKG}" in r[:300]]
        if any(words in r for r in mine):
            return True
        time.sleep(3)
    return False


adb("wait-for-device")
adb("root")
time.sleep(3)
adb("wait-for-device")
sh("settings put global hide_error_dialogs 1; am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
sh("wm size 1080x1920; wm density 420; settings put global auto_time 0; settings put global auto_time_zone 0")
sh("cmd alarm set-timezone Africa/Cairo")
print("zone:", sh("getprop persist.sys.timezone").strip(), "| root:", sh("id -u").strip())
adb("install", APK, check=True)
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS; appops set {PKG} SCHEDULE_EXACT_ALARM allow; dumpsys deviceidle whitelist +{PKG}")
for extra in ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e fully true",
              "network -e mobile hide", "notifications -e visible false"):
    sh("settings put global sysui_demo_allowed 1")
    sh(f"am broadcast -a com.android.systemui.demo -e command {extra}")

# A city by hand, without the location permission.
page("prayer_tracker")
tap("يدوي", exact=True)
sh("settings put secure stylus_handwriting_enabled 0")
tap("ابحث عن مدينتك")
time.sleep(2)
sh("input text cairo")
time.sleep(2)
if "mInputShown=true" in sh("dumpsys input_method"):
    sh("input keyevent 4")  # the keyboard lies over the list
    time.sleep(2)
if not tap("القاهرة، مصر", exact=True):
    shot("check-city")
    print("on the screen:", " | ".join(t for t, _, _ in nodes()))
page("adhan_settings")
tap("التذكير قبل الصلاة وبعدها")
if find("تنبيه الأذان عند دخول الوقت", wait=3) is None:
    swipe()
tap("تنبيه الأذان عند دخول الوقت")

page("prayer_tracker")
shot("2-prayer-times")
# The time of Asr as the page writes it: the first time below its name.
digits = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")
seen = nodes()
asr_y = next((y for t, x, y in seen if t == "العصر"), None)
times = [(abs(y - asr_y), t.translate(digits)) for t, x, y in seen if re.fullmatch(r"\d\d:\d\d", t.translate(digits))] if asr_y else []
asr = min(times)[1] if times else None
print("Asr:", asr)

page("today")
for _ in range(4):  # the welcome card about the notifications goes away with its own button
    if find("تم", exact=True, wait=2):
        tap("تم", exact=True)
        break
    swipe(700)
page("prayer_tracker")
page("today")
swipe(-900)
shot("1-today")
for name, route in (("4-names", "worship/names"), ("5-adhkar", "adhkar/morning"), ("6-quran", "quran_reader/18"), ("7-fasting", "fasting"), ("8-ramadan", "ramadan")):
    page(route)
    shot(name)
page("notifications")
for _ in range(4):
    if find("مختصر", exact=True, wait=2):
        break
    swipe(500)
y = (find("مختصر", exact=True, wait=2) or (0, 500))[1]
if y > 420:
    sh(f"input swipe 540 1500 540 {1500 - (y - 380)} 900")
    time.sleep(1.5)
shot("9-notification-forms")

# The app's own notifications around Asr.
if asr:
    day = sh("date +%Y-%m-%d").strip()
    at = int(sh(f"date -d '{day} {asr}:00' +%s").strip() or 0)
    sh("input keyevent 3")
    clock(at - 10 * 60 - 25)
    if wait_notification("صلاة العصر", 90):
        print("the reminder before Asr came")
        sh("cmd statusbar expand-notifications")
        time.sleep(3)
        shot("check-reminder-before")
        tap("Expand", exact=True, wait=5)
        shot("check-reminder-open")
        if tap("عرض المنشور", wait=5):
            time.sleep(3)
            shot("3-reading-window")
            if find("إغلاق", exact=True, wait=5) is None:
                problems.append("the reading window did not open")
            tap("إغلاق", exact=True)
        sh("cmd statusbar collapse")
    else:
        problems.append("no reminder before Asr")
    # The alert at the prayer time in the short form: three rows.
    page("notifications")
    for _ in range(4):
        if find("مختصر", exact=True, wait=2):
            break
        swipe(500)
    tap("مختصر", exact=True)
    sh("input keyevent 3")
    clock(at - 25)
    if wait_notification("حان وقت صلاة العصر", 90):
        print("the alert at Asr came")
        sh("cmd statusbar expand-notifications")
        time.sleep(3)
        for _ in range(2):  # the older reminder may still be open above it
            if find("النية:", wait=3):
                break
            tap("Expand", exact=True, wait=3)
        shot("check-adhan-short")
        rows = [t for t, _, _ in nodes() if "النية:" in t and "الاسم:" in t and "الصلاة:" in t]
        print("the short form:", rows[0].replace("\n", " / ") if rows else None)
        if not rows:
            problems.append("the alert at Asr was not in the short form")
        sh("cmd statusbar collapse")
    else:
        problems.append("no alert at Asr")
else:
    problems.append("the time of Asr was not read")

crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
(OUT / "crash.txt").write_text(crash)
(OUT / "logcat.txt").write_bytes(adb("logcat", "-d"))
if PKG in crash:
    problems.append("the app crashed")
for p in problems:
    print(f"::error title=Store screenshots::{p}")
raise SystemExit(1 if problems else 0)
