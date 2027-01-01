#!/usr/bin/env python3
"""A picture of every new screen, dark and light, to compare with the design and for the owner's report. The size is that of the
design, 390 dp wide.   usage: store_screens.py <file.apk> <out folder>
"""
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from notice_screens import notices  # noqa: E402
from emulator import PKG, clock, find, finish, page, prepare, sh, shot, swipe, tap  # noqa: E402

# The pictures are taken in two parts side by side: PART=1 dark, large and small; PART=2 light, the widgets and the notifications.
PART = os.environ.get("PART", "")
prepare()
sh("wm size 1080x2337; wm density 443")
sh("cmd uimode night yes")

# The four steps of the first opening, then the same choices for all pictures.
sh(f"am start -W -n {PKG}/com.wadhakkir.MainActivity")
time.sleep(6)
tap("القاهرة", exact=True, wait=40)
shot("dark-setup-1")
for n in (2, 3, 4):
    tap("التالي", exact=True)
    shot(f"dark-setup-{n}")
if find("ادخل إلى التطبيق", exact=True, wait=5):
    tap("ادخل إلى التطبيق", exact=True)
else:
    tap("ليس الآن", exact=True)
time.sleep(3)

PAGES = [
    ("today", "today"), ("quran-tab", "quran"), ("worship", "worship_hub"), ("posts", "posts"), ("ramadan", "ramadan"), ("more", "more"), ("settings", "settings"),
    ("alerts", "notifications"), ("prayer", "prayer_tracker"), ("adhkar", "adhkar"), ("adhkar-read", "adhkar/morning"), ("hadith", "hadith_list"),
    ("hadith-search", "hadith_search"), ("hadith-types", "hadith_types"), ("fasting", "fasting"), ("fasting-secrets", "fasting/secrets"),
    ("accountability", "accountability"), ("guide", "guide"), ("updates", "updates"), ("quran-list", "quran_surahs"), ("quran", "quran_reader/18"),
    ("names", "worship/names"), ("name", "worship/item/name_rahman"), ("quran-search", "quran_search"), ("quran-bookmarks", "quran_bookmarks"), ("calendar", "hijri_calendar"),
    ("evidence", "prayer_learning/prayer_pillars"), ("widgets", "widgets"), ("khatma", "quran_khatma"), ("intentions", "worship/group/1"),
]
for theme, night in ((("dark", "yes"),) if PART != "2" else ()) + ((("light", "no"),) if PART != "1" else ()):
    sh(f"cmd uimode night {night}")
    time.sleep(3)
    for name, route in PAGES:
        page(route)
        shot(f"{theme}-{name}")
        if name in ("today", "worship", "posts", "adhkar", "alerts", "guide", "ramadan", "name", "settings", "fasting", "evidence"):
            swipe()
            shot(f"{theme}-{name}-2")
if PART != "2":
    # Large text, and the phone turned: nothing may be cut.
    CHECKED = ("today", "quran", "worship_hub", "posts", "ramadan", "adhkar", "adhkar/morning", "hadith_list", "notifications", "worship/item/name_rahman", "prayer_tracker", "fasting", "prayer_learning/prayer_pillars", "widgets")
    sh("settings put system font_scale 2.0")
    time.sleep(3)
    for name in CHECKED:
        page(name)
        shot("large-" + name.replace("/", "-"))
    # A small phone, 320 dp wide.
    sh("settings put system font_scale 1.0; wm size 720x1280; wm density 360")
    time.sleep(4)
    for name in CHECKED:
        page(name)
        shot("small-" + name.replace("/", "-"))
    sh("wm size 1080x2337; wm density 443")
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
    time.sleep(3)
    for name in ("today", "adhkar/morning"):
        page(name)
        shot("turned-" + name.replace("/", "-"))
if PART == "1":
    finish()
sh("settings put system user_rotation 0")
time.sleep(3)
# After الفجر the next time is sunrise: the morning of the approved picture, 1 January 2027, 06:13 in Cairo.
clock(1798776780)
page("today")
shot("dawn-today")
# The three widgets, each with one press in the app and one in the phone's own window.
for _ in range(3):
    page("widgets")
    if not find("أضف", exact=True, wait=3):
        break
    tap("أضف", exact=True)
    for words in ("Add to home screen", "Add automatically", "ADD AUTOMATICALLY", "Add"):
        at = find(words, exact=True, wait=3)
        if at:
            sh(f"input tap {at[0]} {at[1]}")
            break
    time.sleep(4)
page("widgets")
if find("شاشة القفل", exact=True, wait=3):
    tap("شاشة القفل", exact=True)
time.sleep(2)
shot("widgets-added")
for night in ("no", "yes"):
    sh(f"cmd uimode night {night}; input keyevent KEYCODE_HOME")
    time.sleep(4)
    shot(f"home-{'dark' if night == 'yes' else 'light'}")
sh("input swipe 900 1100 100 1100 300")
time.sleep(2)
shot("home-second-page")
sh("locksettings set-disabled false; input keyevent KEYCODE_SLEEP")
time.sleep(3)
sh("input keyevent KEYCODE_WAKEUP")
time.sleep(3)
shot("lock-screen")
# A phone may hide the silent ones there; the same with that setting of the phone switched on.
sh("settings put secure lock_screen_show_notifications 1; settings put secure lock_screen_show_silent_notifications 1; input keyevent KEYCODE_SLEEP")
time.sleep(4)
sh("input keyevent KEYCODE_WAKEUP")
time.sleep(5)
shot("lock-screen-silent-shown")
sh("wm dismiss-keyguard; cmd uimode night no")
time.sleep(2)
notices()
finish()
