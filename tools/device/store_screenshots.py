#!/usr/bin/env python3
"""Takes the Google Play screenshots of a signed release APK on an emulator, and checks its real notifications.

Installs the APK, goes through the first opening with Cairo, moves the emulator's clock to just before Asr, and waits for the
reminder and for the Adhan alert that the app itself sends. The screen is 1080x1920, because Play refuses a picture that is
more than twice as high as it is wide.   usage: store_screenshots.py <file.apk> <out folder>
"""
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from notice_screens import AT, BEFORE, alarm, clear_all  # noqa: E402
from emulator import OUT, PKG, adb, add_widgets, clock, find, finish, first_opening, nodes, open_word, page, prepare, problems, sh, shot, swipe, tap, time_of_asr, wait_notification, widgets_page  # noqa: E402

prepare()
# An ordinary afternoon, whenever the pictures are taken: two prayers are over and can be marked.
sh("date 010513302027.00; am broadcast -a android.intent.action.TIME_SET")
first_opening()

page("prayer_tracker")
shot("check-prayer-times")
asr, at = time_of_asr()
print("Asr:", asr)

# The eight pictures of the store: 7 is from the notification below. 6 comes last of all: the counter of a widget and of the lock screen moves
# every second, and while anything moves the phone does not say what is written on its screen.
page("today")
shot("1-today")
page("worship_hub")
for prayer in ("الفجر", "الظهر"):
    tap(prayer, exact=True, wait=5)
shot("2-worship")
open_word(2, 142, 1)
shot("3-word-meaning")
page("quran_reader/18")
shot("4-mushaf")
page("adhkar/morning")
shot("5-adhkar")
page("settings")
shot("8-settings")
for name, route in (("check-names", "worship/names"), ("check-hadith", "hadith_list"), ("check-fasting", "fasting"), ("check-ramadan", "ramadan")):
    page(route)
    shot(name)

# The app's own notifications around Asr.
if asr:
    sh("input keyevent 3")
    clear_all()
    clock((alarm(BEFORE) or at - 5 * 60) - 15)
    if wait_notification("صلاة العصر", 90):
        print("the reminder before Asr came")
        sh("cmd statusbar expand-notifications")
        time.sleep(3)
        shot("check-reminder-before")
        if not find("عرض المنشور", exact=True, wait=2):
            tap("Expand", exact=True, wait=5)
        shot("check-reminder-open")
        if tap("عرض المنشور", wait=5):
            time.sleep(3)
            shot("7-reading-window")
            if find("إغلاق", exact=True, wait=5) is None:
                problems.append("the reading window did not open")
            tap("إغلاق", exact=True)
        sh("cmd statusbar collapse")
    else:
        problems.append("no reminder before Asr")
    # The alert at the prayer time in the short form: three whole sentences.
    page("notifications")
    if find("القصير", exact=True, wait=3) is None:
        swipe(700)
    tap("القصير", exact=True)
    sh("input keyevent 3")
    clear_all()
    clock(at - 25)
    if wait_notification("حان وقت صلاة العصر", 90):
        print("the alert at Asr came")
        sh("cmd statusbar expand-notifications")
        time.sleep(3)
        for _ in range(2):  # the older reminder may still be open above it
            if find("﴾ [", wait=3):
                break
            tap("Expand", exact=True, wait=3)
        shot("check-adhan-short")
        rows = [t for t, _, _ in nodes() if t.count("\n") == 3 and "﴾ [" in t]
        print("the short form:", rows[0].replace("\n", " / ") if rows else None)
        if not rows:
            problems.append("the alert at Asr was not in the short form")
        sh("cmd statusbar collapse")
    else:
        problems.append("no alert at Asr")
else:
    problems.append("the time of Asr was not read")


def film_of_the_adhan():
    """What Google asks to see for the foreground service: the choice, the prayer time, the notification, and its button that stops the sound."""
    page("notifications")
    tap("الصوت عند دخول الوقت", exact=True)
    film = subprocess.Popen(["adb", "shell", "screenrecord --bit-rate 4000000 --time-limit 170 /sdcard/adhan.mp4"])
    time.sleep(2)
    for _ in range(4):
        if find("الأذان كاملًا", exact=True, wait=2):
            break
        swipe(500)
    tap("الأذان كاملًا", exact=True)
    time.sleep(2)
    sh("input keyevent 3")
    time.sleep(2)
    # The reminder before it is let past first, so that the Adhan stands alone.
    first, due = alarm(BEFORE), alarm(AT)
    if first and first < due:
        clock(first - 5)
        wait_notification("صلاة", 60)
        time.sleep(3)
        clear_all()
    if not due:
        problems.append("no alarm of an Adhan for the film")
    clock(due - 12)
    if not wait_notification("حان وقت صلاة", 60):
        problems.append("the Adhan of the film did not come")
    sh("cmd statusbar expand-notifications")
    time.sleep(8)
    if "AdhanPlaybackService" not in sh(f"dumpsys activity services {PKG}"):
        problems.append("the service of the Adhan did not run")
    shot("check-adhan-playing")
    if not find("إيقاف الأذان", exact=True, wait=3):
        tap("Expand", exact=True, wait=3)
    tap("إيقاف الأذان", exact=True)
    time.sleep(4)
    if "isForeground=true" in sh(f"dumpsys activity services {PKG}/com.wadhakkir.feature.prayer.data.AdhanPlaybackService"):
        problems.append("the button did not stop the Adhan")
    sh("pkill -INT screenrecord")
    film.wait(timeout=30)
    time.sleep(2)
    adb("pull", "/sdcard/adhan.mp4", str(OUT / "adhan.mp4"), check=True)


film_of_the_adhan()
sh("date 010513302027.00; am broadcast -a android.intent.action.TIME_SET")
time.sleep(4)
add_widgets()
widgets_page()
shot("6-widgets")

finish()
