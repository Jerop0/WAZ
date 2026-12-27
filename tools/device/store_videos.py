#!/usr/bin/env python3
"""Records the two short videos that Google Play asks for, one for each foreground service, from a signed release APK.

adhan.mp4: the user switches the Adhan on and chooses the full recording; it starts at the prayer time with a notification, and
the button in it stops it. focus.mp4: the user starts a focus session, its countdown runs in a notification, and he ends it.
The emulator records no sound.   usage: store_videos.py <file.apk> <out folder>
"""
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import OUT, adb, choose_city, clock, find, finish, page, prepare, problems, sh, swipe, tap, time_of_asr, wait_notification  # noqa: E402


class Recording:
    """The screen, from here until the end of the block (180 seconds at most)."""

    def __init__(self, name):
        self.name = name

    def __enter__(self):
        self.run = subprocess.Popen(["adb", "shell", f"screenrecord --bit-rate 4000000 --time-limit 180 /sdcard/{self.name}.mp4"])
        time.sleep(3)

    def __exit__(self, *_):
        time.sleep(3)
        sh("pkill -INT screenrecord")
        self.run.wait(timeout=30)
        time.sleep(3)
        adb("pull", f"/sdcard/{self.name}.mp4", str(OUT / f"{self.name}.mp4"))
        size = (OUT / f"{self.name}.mp4").stat().st_size if (OUT / f"{self.name}.mp4").exists() else 0
        print("video:", self.name, size)
        if size < 50_000:
            problems.append(f"no video: {self.name}")


prepare(demo=False)
choose_city()
page("prayer_tracker")
asr, at = time_of_asr()
print("Asr:", asr)

if asr:
    clock(at - 120)
    page("settings")
    with Recording("adhan"):
        tap("تنبيهات الصلاة", exact=True)
        tap("تنبيه الأذان عند دخول الوقت")
        for _ in range(4):
            if find("أذان كامل", exact=True, wait=2):
                break
            swipe(700)
        tap("أذان كامل", exact=True)
        time.sleep(2)
        sh("input keyevent 3")
        clock(at - 8)
        if wait_notification("إيقاف الأذان", 60):
            print("the full Adhan is playing")
            sh("cmd statusbar expand-notifications")
            time.sleep(6)
            if find("إيقاف الأذان", wait=3) is None:
                tap("Expand", exact=True, wait=3)
            tap("إيقاف الأذان", wait=5)
            time.sleep(3)
            if "AdhanPlaybackService" in sh("dumpsys activity services com.wadhakkir"):
                problems.append("the stop button did not stop the Adhan")
            sh("cmd statusbar collapse")
        else:
            problems.append("the full Adhan did not start")
else:
    problems.append("the time of Asr was not read")

page("focus")
with Recording("focus"):
    for _ in range(4):
        if find("ابدأ التركيز", exact=True, wait=2):
            break
        swipe(600)
    tap("ابدأ التركيز", exact=True)
    time.sleep(4)
    sh("input keyevent 3")
    time.sleep(1)
    sh("cmd statusbar expand-notifications")
    time.sleep(5)
    if find("إنهاء", exact=True, wait=3) is None:
        tap("Expand", exact=True, wait=3)
    if "FocusForegroundService" not in sh("dumpsys activity services com.wadhakkir"):
        problems.append("the focus session has no service")
    tap("إنهاء", exact=True, wait=5)
    time.sleep(4)
    sh("cmd statusbar collapse")
    if "FocusForegroundService" in sh("dumpsys activity services com.wadhakkir"):
        problems.append("the focus service did not stop")

finish()
