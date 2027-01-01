#!/usr/bin/env python3
"""Pictures of the Mushaf and of every page around it, for the owner.   usage: quran_screens.py <file.apk> <out folder>"""
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import OUT, PKG, find, finish, first_opening, open_word, page, prepare, problems, sh, shot, swipe, tap  # noqa: E402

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
WORDS = ((760, 900), (540, 1020), (320, 1150), (860, 1270))


def word(at):
    """Touches a word of the page and waits for its small box."""
    page("quran_reader/24")
    time.sleep(2)
    sh(f"input tap {at[0]} {at[1]}")
    time.sleep(3)


# The four soft colours, a bookmark with a name and a note, as a person makes them.
for at, colour in zip(WORDS, ("أخضر", "أصفر", "أزرق", "وردي")):
    word(at)
    if tap("تلوين", exact=True, wait=6):
        shot("mark-colour-choice") if colour == "أخضر" else None
        tap(colour, exact=True, wait=6)
word((640, 780))
if tap("فاصل", exact=True, wait=6) and tap("اسم الفاصل (اختياري)", wait=5):
    sh("input text Noor")
    tap("حفظ", exact=True)
word((640, 780))
if tap("تعليق", exact=True, wait=6) and tap("تعليقك", wait=5):
    sh("input text note")
    tap("حفظ", exact=True)
page("quran_reader/24")
time.sleep(2)
shot("mushaf-colours")
word(WORDS[0])
shot("box-word")
if tap("المزيد", exact=True, wait=5):
    time.sleep(4)
    shot("box-full")
    for tab, name in (("السورة", "surah"), ("الصفحة", "page"), ("الآية", "ayah"), ("الكلمة", "word-tab")):
        if tap(tab, exact=True, wait=4):
            time.sleep(4)
            shot(f"box-{name}")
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
page("quran_marks")
for chip, name in (("ألواني", "colours"), ("تعليقاتي", "notes")):
    if tap(chip, exact=True, wait=5):
        shot(f"dark-marks-{name}")
page("quran_search")
if tap("كلمة، سورة", wait=6):
    sh("input text alhamd")
    time.sleep(4)
    shot("dark-find-results")
page("quran_memorise")
if tap("من رقم", exact=True, wait=6):
    sh("input text 78")
    tap("إلى رقم", exact=True)
    sh("input text 114")
    sh("input keyevent 4")
    if tap("ابدأ الاختبار", exact=True, wait=6):
        time.sleep(2)
        shot("dark-quiz")
page("quran_hidden/350")
shot("hidden")
page("quran_reader/24")
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
time.sleep(4)
shot("two-pages")
for route, name in (("quran_reader/1", "first"), ("quran_reader/112", "last")):
    page(route)
    time.sleep(3)
    shot(f"two-pages-{name}")
sh("settings put system user_rotation 0")
time.sleep(4)
shot("turned-back")

# ---- the strip of the tajweed colours, the moon, and the box of a word -----------------------------------------------
sh("cmd uimode night no")
page("quran_reader/24")
if tap("المزيد", exact=True, wait=6):
    tap("أظهر ألوان التجويد", exact=True, wait=5)
time.sleep(3)
shot("strip-shown")
if tap("أخفِ", exact=True, wait=5):
    shot("strip-hidden")
if tap("الألوان", exact=True, wait=5):
    shot("strip-again")
    tap("الألوان", exact=True, wait=5)
if tap("ورق الليل", exact=True, wait=5):
    shot("strip-night-hidden")
    tap("الألوان", exact=True, wait=5)
    shot("strip-night-shown")
    tap("ورق النهار", exact=True, wait=5)
    shot("strip-day-again")
sh("wm density 540")  # 320 dp wide
time.sleep(4)
shot("strip-small-phone")
sh("wm density 443")
time.sleep(3)
if tap("المزيد", exact=True, wait=6):
    tap("أخفِ ألوان التجويد", exact=True, wait=5)

# The books of the words lie in the app: a new app that never had internet says the meaning of every word at once.
sh(f"cmd connectivity airplane-mode enable; svc wifi disable; svc data disable; am force-stop {PKG}; rm -rf /data/data/{PKG}/files/quran_texts")
for night, theme in (("no", "light"), ("yes", "dark")):
    sh(f"cmd uimode night {night}")
    time.sleep(2)
    for surah, ayah, steps, says in ((2, 13, 11, "ضعاف العقول"), (2, 142, 1, "ضعاف العقول"), (4, 5, 2, "من يتصرفون عن جهل"), (27, 20, 3, "اسم يستفهم به"), (36, 22, 0, "اسم يستفهم به")):
        open_word(surah, ayah, steps)
        if find(says, wait=5) is None:
            problems.append(f"{surah}:{ayah}: the box does not say «{says}» without internet")
        if find("معنى الآية", wait=1):
            problems.append(f"{surah}:{ayah}: the meaning of the ayah stands in the place of the word")
        shot(f"word-{theme}-{surah}-{ayah}")
    open_word(2, 142, 1)
    for part, name in (("الإعراب", "eerab"), ("التصريف", "tasreef"), ("القراءات", "qeraat")):
        if tap(part, exact=True, wait=4):
            shot(f"word-{theme}-{name}")
    open_word(7, 111, 1)
    if tap("القراءات", exact=True, wait=4):
        shot(f"word-{theme}-many-readings")
open_word(2, 142, 1)
if tap("المزيد", exact=True, wait=4):
    for tab, name in (("الكلمة", "word"), ("الآية", "ayah"), ("السورة", "surah")):
        if tap(tab, exact=True, wait=4):
            shot(f"full-no-internet-{name}")
            if find("تعذّر التحميل", wait=1):
                problems.append(f"an empty book is shown on «{tab}»")
sh("cmd uimode night no; settings put system font_scale 1.3")
open_word(2, 142, 1)
shot("word-130-meaning")
sh("settings put system font_scale 2.0; wm density 540")
time.sleep(3)
open_word(2, 142, 1)
shot("word-200-small")
sh("settings put system font_scale 1.0; wm density 443")
sh("cmd connectivity airplane-mode disable; svc wifi enable; svc data enable")
(OUT / "done.txt").write_text("done")
finish()
