#!/usr/bin/env python3
"""Pictures of the Mushaf and of every page around it, for the owner.   usage: quran_screens.py <file.apk> <out folder>"""
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import find, finish, first_opening, page, prepare, problems, sh, shot, swipe, tap  # noqa: E402

prepare()
sh("wm size 1080x2337; wm density 443; cmd uimode night no")
first_opening()
page("quran")
if not find("تابع القراءة", wait=30) and not find("ابدأ القراءة", wait=5):
    problems.append("the Quran tab did not open")
# The pages that the owner named, by the sura that stands on them.
for name, route in (("page-1", "quran_reader/1"), ("page-2", "quran_reader/2"), ("page-350", "quran_reader/24"), ("page-187", "quran_reader/9"),
                    ("page-507", "quran_reader/47"), ("page-604", "quran_reader/112")):
    page(route)
    time.sleep(2)
    shot(f"mushaf-{name}")
page("quran_reader/24")
time.sleep(2)
sh("input tap 760 900")
time.sleep(4)
shot("box-word")
if tap("المزيد", exact=True, wait=5):
    time.sleep(4)
    shot("box-full")
    for tab in ("السورة", "الصفحة", "الآية", "الكلمة"):
        if tap(tab, exact=True, wait=4):
            time.sleep(4)
            shot(f"box-{ {'السورة': 'surah', 'الصفحة': 'page', 'الآية': 'ayah', 'الكلمة': 'word-tab'}[tab] }")
for night, theme in (("no", "light"), ("yes", "dark")):
    sh(f"cmd uimode night {night}")
    time.sleep(3)
    for name, route in (("tab", "quran"), ("find", "quran_search"), ("marks", "quran_marks"), ("khatma", "quran_khatma"), ("memorise", "quran_memorise"),
                        ("voices", "quran_voices/350"), ("pause", "quran_pause"), ("references", "quran_references"), ("today", "today")):
        page(route)
        shot(f"{theme}-{name}")
        if name in ("voices", "khatma"):
            swipe()
            shot(f"{theme}-{name}-2")
page("quran_hidden/350")
shot("hidden")
page("quran_reader/24")
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
time.sleep(4)
shot("two-pages")
finish()
