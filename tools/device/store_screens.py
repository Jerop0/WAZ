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
from emulator import PKG, add_widgets, clock, find, finish, page, prepare, sh, shot, swipe, tap, widgets_page  # noqa: E402

# The pictures are taken in four parts side by side: PART=1 dark, large and small; 2 light; 3 «الآن», the widgets and the lock screen; 4 the notifications.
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
    ("today", "today"), ("quran-tab", "quran"), ("worship", "worship_hub"), ("posts", "posts"), ("ramadan", "ramadan"), ("settings", "settings"),
    ("alerts", "notifications"), ("prayer", "prayer_tracker"), ("adhkar", "adhkar"), ("adhkar-read", "adhkar/morning"), ("hadith", "hadith_list"),
    ("hadith-search", "hadith_search"), ("hadith-types", "hadith_types"), ("fasting", "fasting"), ("fasting-secrets", "fasting/secrets"),
    ("accountability", "accountability"), ("guide", "guide"), ("updates", "updates"), ("quran-list", "quran_surahs"), ("quran", "quran_reader/18"),
    ("names", "worship/names"), ("name", "worship/item/name_rahman"), ("quran-search", "quran_search"), ("quran-bookmarks", "quran_bookmarks"), ("calendar", "hijri_calendar"),
    ("evidence", "prayer_learning/prayer_pillars"), ("own-adhkar", "my_wird"), ("tasbih", "tasbih"), ("widgets", "widgets"), ("khatma", "quran_khatma"), ("intentions", "worship/group/1"),
]
for theme, night in ((("dark", "yes"),) if PART in ("", "1") else ()) + ((("light", "no"),) if PART in ("", "2") else ()):
    sh(f"cmd uimode night {night}")
    time.sleep(3)
    for name, route in PAGES:
        page(route)
        shot(f"{theme}-{name}")
        if name in ("today", "worship", "posts", "adhkar", "alerts", "guide", "ramadan", "name", "settings", "fasting", "evidence"):
            swipe()
            shot(f"{theme}-{name}-2")
if PART in ("", "1"):
    # Large text, and the phone turned: nothing may be cut.
    CHECKED = ("tasbih", "today", "quran", "worship_hub", "posts", "ramadan", "adhkar", "adhkar/morning", "hadith_list", "notifications", "worship/item/name_rahman", "prayer_tracker", "fasting", "prayer_learning/prayer_pillars", "widgets")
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
    for name in ("today", "adhkar/morning", "tasbih"):
        page(name)
        shot("turned-" + name.replace("/", "-"))
if PART in ("1", "2"):
    finish()
if PART == "4":
    notices()
    finish()
sh("cmd uimode night no")
sh("settings put system user_rotation 0")
time.sleep(3)
# After الفجر the next time is sunrise: the morning of the approved picture, 1 January 2027, 06:13 in Cairo.
clock(1798776780)
page("today")
shot("dawn-today")
# «الآن» at four hours of a day, and the search of the settings.
for hour, name in (("0700", "morning"), ("1230", "noon"), ("1630", "evening"), ("2200", "night")):
    sh(f"date 0101{hour}2027.00; am broadcast -a android.intent.action.TIME_SET")
    time.sleep(3)
    page("worship_hub")
    shot(f"worship-{name}")
tap("العصر", exact=True, wait=4)
shot("worship-marked")
page("settings")
if tap("ابحث في الإعدادات", wait=5):
    sh("input text 24")
    time.sleep(2)
    shot("settings-search")
clock(1798776780)
add_widgets()
shot("widgets-added")
for letters in ("1.0", "1.3"):
    for night in ("no", "yes"):
        sh(f"settings put system font_scale {letters}; cmd uimode night {night}")
        time.sleep(3)
        widgets_page()
        shot(f"home-{'dark' if night == 'yes' else 'light'}-{letters}")
sh("settings put system font_scale 1.0")
time.sleep(3)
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
if PART != "3":
    notices()
finish()
