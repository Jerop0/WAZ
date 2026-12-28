#!/usr/bin/env python3
"""Takes the Google Play screenshots of a signed release APK on an emulator, and checks its real notifications.

Installs the APK, goes through the first opening with Cairo, moves the emulator's clock to just before Asr, and waits for the
reminder and for the Adhan alert that the app itself sends. The screen is 1080x1920, because Play refuses a picture that is
more than twice as high as it is wide.   usage: store_screenshots.py <file.apk> <out folder>
"""
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import clock, find, finish, first_opening, nodes, page, prepare, problems, sh, shot, swipe, tap, time_of_asr, wait_notification  # noqa: E402

prepare()
first_opening()

page("prayer_tracker")
shot("2-prayer-times")
asr, at = time_of_asr()
print("Asr:", asr)

page("today")
shot("1-today")
for name, route in (("4-names", "worship/names"), ("5-adhkar", "adhkar/morning"), ("5-hadith", "hadith_list"), ("6-quran", "quran_reader/18"), ("7-fasting", "fasting"), ("8-ramadan", "ramadan")):
    page(route)
    shot(name)
page("notifications")
tap("شكل الإشعار", exact=True)
swipe(400)
shot("9-notification-forms")

# The app's own notifications around Asr.
if asr:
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
    tap("شكل الإشعار", exact=True)
    if find("مختصر", exact=True, wait=3) is None:
        swipe(400)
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

finish()
