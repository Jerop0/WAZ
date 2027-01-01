#!/usr/bin/env python3
"""Pictures of the Mushaf and of every page around it, for the owner.   usage: quran_screens.py <file.apk> <out folder>"""
import json
import shutil
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import OUT, PKG, adb, box_of, find, finish, first_opening, page, prepare, problems, sh, shot, swipe, tap  # noqa: E402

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

# The texts that our server gives, so that the pictures do not wait for it; then no internet, as on a phone that kept them.
TEXTS = Path(__file__).resolve().parent / "quran_texts"
QURAN = json.loads((Path(__file__).resolve().parents[2] / "app/src/main/assets/quran/quran_hafs20.json").read_text())
HOME = f"/data/data/{PKG}/files/quran_texts"


def keep_texts(without=()):
    sh(f"am force-stop {PKG}; rm -rf {HOME} /data/local/tmp/quran_texts")
    here = OUT / "texts"
    shutil.rmtree(here, ignore_errors=True)
    shutil.copytree(TEXTS, here)
    works = json.loads((here / "works.json").read_text())
    works["works"] = [w for w in works["works"] if w["work"] not in without]
    (here / "works.json").write_text(json.dumps(works, ensure_ascii=False))
    for book in without:
        shutil.rmtree(here / book)
    adb("push", str(here), "/data/local/tmp/quran_texts")
    shutil.rmtree(here)
    sh(f"cp -r /data/local/tmp/quran_texts {HOME}; chown -R $(stat -c %u:%g /data/data/{PKG}/files) {HOME}; restorecon -R {HOME}")


def open_word(surah, ayah, steps=0):
    """Touches the first word of an ayah, then goes on with the arrow."""
    page(f"quran_reader/{surah}?ayah={ayah}")
    time.sleep(2)
    at = box_of(" ".join(w for w in QURAN[str(surah)][ayah - 1].split(" ")[:3] if w != "۞")[:12], f"، الآية {ayah}")
    if at is None:
        problems.append(f"ayah {surah}:{ayah} is not on the page")
        return
    sh(f"input tap {at[2] - 45} {(at[1] + at[3]) // 2}")
    time.sleep(2)
    for _ in range(steps):
        tap("الكلمة التالية", exact=True, wait=4)


sh("svc wifi disable; svc data disable; cmd connectivity airplane-mode enable")
keep_texts()
for night, theme in (("no", "light"), ("yes", "dark")):
    sh(f"cmd uimode night {night}")
    time.sleep(2)
    open_word(2, 142, 1)
    shot(f"word-{theme}-meaning")
    for part, name in (("الإعراب", "eerab"), ("التصريف", "tasreef"), ("القراءات", "qeraat")):
        if tap(part, exact=True, wait=4):
            shot(f"word-{theme}-{name}")
    open_word(1, 4)
    if tap("القراءات", exact=True, wait=4):
        shot(f"word-{theme}-readings")
        tap("الكلمة التالية", exact=True, wait=4)
        shot(f"word-{theme}-readings-next")
    open_word(7, 111, 1)
    if tap("القراءات", exact=True, wait=4):
        shot(f"word-{theme}-many-readings")
    open_word(112, 1)
    shot(f"word-{theme}-ikhlas")
    open_word(114, 1)
    shot(f"word-{theme}-no-internet")
open_word(2, 142, 1)
if tap("المزيد", exact=True, wait=4) and tap("الكلمة", exact=True, wait=4):
    shot("word-full-meaning")
    if tap("القراءات", exact=True, wait=4):
        shot("word-full-qeraat")
sh("cmd uimode night no; settings put system font_scale 2.0")
open_word(2, 142, 1)
shot("word-200-meaning")
sh("wm density 540")
time.sleep(3)
open_word(2, 142, 1)
shot("word-200-small")
sh("settings put system font_scale 1.0; wm density 443")
# Without the book of all words: a phrase, then the meaning of the ayah with the words that have an entry, then an ayah without any.
keep_texts(without=["maani"])
sh("cmd uimode night no")
open_word(24, 2)
shot("word-only-seraj")
for step in range(2, 7):
    tap("الكلمة التالية", exact=True, wait=4)
    shot(f"word-only-seraj-{step}")
open_word(112, 1)
shot("word-only-seraj-ikhlas")
sh("cmd connectivity airplane-mode disable; svc wifi enable; svc data enable")
(OUT / "done.txt").write_text("done")
finish()
