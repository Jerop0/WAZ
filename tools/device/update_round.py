#!/usr/bin/env python3
"""A real round of the updater: a newer build on a test server reaches the installed app and replaces it, with its data.

First the server offers a file with a wrong hash: the app must refuse it and stay as it is. Then it offers the right one.
usage: update_round.py <old.apk> <out folder> <new.apk>
"""
import hashlib
import json
import re
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import emulator  # noqa: E402

emulator.PKG = PKG = "com.wadhakkir.debug"
from emulator import APK, adb, find, page, problems, sh, shot, tap  # noqa: E402

DATA = Path(sys.argv[3]).read_bytes()
GOOD = hashlib.sha256(DATA).hexdigest()
offer = {"sha256": "0" * 64}
seen = []


class Server(BaseHTTPRequestHandler):
    def do_GET(self):
        seen.append((self.path, self.headers.get("Range"), self.headers.get("User-Agent")))
        if self.path.startswith("/api/v1/app/latest"):
            body = json.dumps({"versionCode": 900000, "versionName": "9.0.0", "minSdk": 26, "size": len(DATA), "sha256": offer["sha256"],
                               "url": "http://10.0.2.2:8099/api/v1/app/file/900000", "notesAr": ["سطر أول", "سطر ثانٍ"]}).encode()
            self.answer(200, body, "application/json")
        elif self.path == "/api/v1/app/file/900000":
            m = re.fullmatch(r"bytes=(\d+)-", self.headers.get("Range") or "")
            start = int(m.group(1)) if m else 0
            body = DATA[start:]
            # The very first download breaks in the middle: the app must continue it, not begin again.
            if len([s for s in seen if s[0].startswith("/api/v1/app/file")]) == 1:
                self.answer(200, body, "application/vnd.android.package-archive", send=len(body) // 2)
            else:
                self.answer(206 if start else 200, body, "application/vnd.android.package-archive")
        else:
            self.answer(404, b"", "text/plain")

    def answer(self, status, body, kind, send=None):
        self.send_response(status)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body if send is None else body[:send])
        if send is not None:
            self.close_connection = True

    def log_message(self, *args):
        print("server:", *args[1:])


def version():
    m = re.search(r"versionCode=(\d+)", sh(f"dumpsys package {PKG}"))
    return int(m.group(1)) if m else 0


def alarms():
    return len(set(re.findall(rf"\*walarm\*:[^\s}}]*wadhakkir[^\s}}]*|{re.escape(PKG)}/[^\s}}]*Receiver", sh("dumpsys alarm"))))


def wait_text(words, seconds):
    return find(words, wait=seconds) is not None


threading.Thread(target=ThreadingHTTPServer(("0.0.0.0", 8099), Server).serve_forever, daemon=True).start()
adb("wait-for-device")
adb("root")
time.sleep(3)
adb("wait-for-device")
sh("settings put global hide_error_dialogs 1; settings put global auto_time 0; cmd alarm set-timezone Africa/Cairo")
# A quarter past two in the morning: far from every prayer.
sh("date 123002152026.00; am broadcast -a android.intent.action.TIME_SET")
adb("install", APK, check=True)
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS; appops set {PKG} SCHEDULE_EXACT_ALARM allow; appops set {PKG} REQUEST_INSTALL_PACKAGES allow")
old = version()
print("installed:", old)

emulator.first_opening()
if not wait_text("نسخة جديدة جاهزة", 40):
    problems.append("the sheet did not come on the first opening")
shot("0-sheet-first")
tap("لاحقًا", exact=True)
page("adhkar/morning")
sh("input tap 540 1200; input tap 540 1200")
time.sleep(2)

page("updates")
shot("1-updates")
tap("ابحث عن تحديث", exact=True)
if not wait_text("لم نثبّت النسخة الجديدة", 180):
    problems.append("a file with a wrong hash was not refused")
shot("2-refused")
if version() != old:
    problems.append("a file with a wrong hash was installed")

offer["sha256"] = GOOD
tap("ابحث عن تحديث", exact=True)
if not wait_text("جاهزة", 180):
    problems.append("the new version did not become ready")
shot("3-ready")
if version() != old:
    problems.append("installed while the app was open")
sh("input keyevent 3")
end = time.time() + 150
while version() == old and time.time() < end:
    time.sleep(3)
print("after leaving the app:", version())
if version() != 900000:
    problems.append("the new version was not installed by itself")
    sh("cmd statusbar expand-notifications")
    time.sleep(2)
    shot("4-not-installed")
    sh("cmd statusbar collapse")
else:
    time.sleep(12)
    # MY_PACKAGE_REPLACED: the alarms are there before the app is opened again.
    sh("dumpsys alarm > /sdcard/alarms.txt")
    left = alarms()
    print("alarms after the update:", left)
    if left == 0:
        problems.append("no alarm was set again after the update")
    page("today")
    if not wait_text("ما الجديد", 20):
        problems.append("«ما الجديد» was not shown")
    shot("5-whats-new")
    tap("حسنًا", exact=True)
    sh(f"am force-stop {PKG}")
    page("today")
    if find("ما الجديد", wait=4):
        problems.append("«ما الجديد» came twice")
    if find("تخطي", exact=True, wait=2):
        problems.append("the first opening came again: the data was lost")
    shot("6-after")
    # The second round: the way of a person who opens the app and presses «حدّث الآن».
    adb("install", "-r", "-d", APK, check=True)
    sh("date 123102202026.00; am broadcast -a android.intent.action.TIME_SET")

    def opened():
        """As from the home screen, and not from a notification."""
        sh(f"am force-stop {PKG}")
        sh(f"am start -W -n {PKG}/com.wadhakkir.MainActivity")
        time.sleep(4)

    if version() != old:
        problems.append("the older build could not be put back for the second round")
    opened()
    if not wait_text("نسخة جديدة جاهزة", 40):
        problems.append("the sheet did not come")
    shot("7-sheet")
    tap("لاحقًا", exact=True)
    time.sleep(2)
    if find("حدّث الآن", exact=True, wait=2) or not find("حدّث", exact=True, wait=6):
        problems.append("after «لاحقًا» only the card should be there")
    shot("8-card")
    opened()
    if find("حدّث الآن", exact=True, wait=6):
        problems.append("the sheet came again on the same day")
    page("updates")
    if not find("حدّث الآن إلى 9.0.0", exact=True, wait=8):
        problems.append("the page does not offer the version that was put off")
    shot("9-page")
    tap("حدّث الآن إلى 9.0.0", exact=True)
    if not find("حدّث الآن", exact=True, wait=6):
        problems.append("the button of the page does not open the sheet")
    tap("لاحقًا", exact=True)
    page("today")
    sh("cmd uimode night yes")
    time.sleep(3)
    shot("9-card-dark")
    # The next day, without the permission to install.
    sh(f"date 010102202027.00; am broadcast -a android.intent.action.TIME_SET; appops set {PKG} REQUEST_INSTALL_PACKAGES deny")
    opened()
    if not wait_text("حدّث الآن", 40):
        problems.append("the sheet did not come on the next day")
    shot("10-sheet-dark")
    tap("حدّث الآن", exact=True)
    if not wait_text("افتح صفحة السماح", 10):
        problems.append("the permission was not explained in the sheet")
    shot("11-permission")
    tap("افتح صفحة السماح", exact=True)
    time.sleep(4)
    shot("12-android-page")
    sh(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow")
    sh("input keyevent 4")
    end = time.time() + 180
    for n in range(100):
        if n == 1:
            shot("13-progress")
        if version() != old or time.time() > end:
            break
        time.sleep(1)
    print("after «حدّث الآن»:", version())
    if version() != 900000:
        problems.append("«حدّث الآن» did not install while the app was open")
        shot("14-not-installed")
    time.sleep(6)
    sh("cmd statusbar expand-notifications")
    time.sleep(2)
    shot("15-done-notice")
    sh("cmd statusbar collapse; cmd uimode night no")
    opened()
    if not wait_text("ما الجديد", 20):
        problems.append("«ما الجديد» was not shown after «حدّث الآن»")
    shot("16-whats-new")
print("asked:", *seen, sep="\n  ")
if not any(r for p, r, _ in seen if p.startswith("/api/v1/app/file") and r):
    problems.append("the broken download was not continued")
if any(a != "wadhakkir" for _, _, a in seen):
    problems.append("a request says something about the phone")
emulator.finish()
