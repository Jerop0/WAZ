#!/usr/bin/env python3
"""Looks for a crash: every page, turned and turned back, without internet, without permissions, after a restart, over midnight, 500 rounds of
the widgets, and half an hour of random touches. Each crash and each «not responding» is reported with its first lines.
usage: PART=pages|widgets|touches stress.py <file.apk> <out folder>"""
import os
import re
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import OUT, PKG, adb, add_widgets, clock, first_opening, page, prepare, problems, sh, shot, widgets_page  # noqa: E402

PART = os.environ.get("PART", "pages")
MINUTES = int(os.environ.get("MINUTES", "30"))
ROUTES = (
    "today quran worship_hub posts ramadan settings prayer_tracker notifications notifications?late=true adhkar adhkar/morning adhkar/evening adhkar/sleep adhkar/hisn_25 "
    "hadith_list hadith_search hadith_types fasting fasting/secrets fasting/rules ramadan_posts accountability guide updates widgets my_wird dhikr_tap hijri_calendar daily_quran "
    "prayer_learning prayer_learning/prayer_pillars quran_surahs quran_search quran_marks quran_bookmarks quran_khatma quran_memorise quran_pause quran_references "
    "quran_voices/1 quran_hidden/2 quran_reader/1 quran_reader/2?ayah=142 quran_reader/114 mushaf?page=604 worship/names worship/intentions worship/group/0 worship/item/name_rahman "
    "purpose mytime availability reflections archived_goals archived_tasks learning_session goal_edit task_edit onboarding?only=true"
).split()
found = []


def look(where):
    """Counts what came since the last look, and begins the log again."""
    crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    log = adb("logcat", "-d").decode(errors="replace")
    for m in re.finditer(r"(FATAL EXCEPTION.*(?:\n.*){0,14})", crash):
        if f"Process: {PKG}" in m.group(1):
            found.append((where, "crash", m.group(1)))
    found.extend((where, "ANR", m.group(0)) for m in re.finditer(rf"ANR in {re.escape(PKG)}.*(?:\n.*){{0,6}}", log))
    # What failed and was caught: no crash, but worth knowing.
    for line in re.findall(r" E (Wa(?!keLock|llpaper)[A-Za-z]+ *: .*)", log):
        caught.add(re.sub(r"\d+", "#", line)[:200])
    (OUT / f"log-{len(list(OUT.glob('log-*')))}-{re.sub('[^a-z0-9]+', '-', where)}.txt").write_text(log)
    sh("logcat -b all -c")


caught = set()


def every_page(where, turned=False):
    for route in ROUTES:
        page(route)
        if turned:
            sh("settings put system user_rotation 1")
            time.sleep(1.5)
            sh("settings put system user_rotation 0")
            time.sleep(1)
        if not sh(f"pidof {PKG}").strip():
            shot(f"ended-{re.sub('[^a-z0-9]+', '-', route)}")
    look(where)


prepare(demo=False)
sh("logcat -G 8M; settings put system accelerometer_rotation 0; settings put system user_rotation 0")
first_opening()
look("the first opening")

if PART == "pages":
    every_page("every page, turned and turned back", turned=True)
    sh("svc wifi disable; svc data disable; cmd connectivity airplane-mode enable")
    every_page("every page without internet")
    sh("cmd connectivity airplane-mode disable; svc wifi enable; svc data enable")
    sh(f"am force-stop {PKG}; pm revoke {PKG} android.permission.POST_NOTIFICATIONS; pm revoke {PKG} android.permission.ACCESS_COARSE_LOCATION; appops set {PKG} SCHEDULE_EXACT_ALARM deny")
    every_page("every page without permissions")
elif PART == "widgets":
    add_widgets()
    look("adding the widgets")
    for n in range(500):
        # The alarm of every five minutes, a change of the date and a touch, in turns.
        name, action = (("DayChangeReceiver", "com.wadhakkir.action.WIDGETS_SOON"), ("DayChangeReceiver", "android.intent.action.DATE_CHANGED"), ("WidgetTouchReceiver", "dhikr"))[n % 3]
        sh(f"am broadcast -n {PKG}/com.wadhakkir.feature.hijri.data.{name} -a {action}")
        if n % 100 == 99:
            widgets_page()
            shot(f"widgets-{n + 1}")
    look("500 rounds of the widgets")
    day = sh("date +%Y-%m-%d").strip()
    clock(int(sh(f"date -d '{day} 23:59:40' +%s").strip()))
    time.sleep(40)
    page("today")
    shot("after-midnight")
    widgets_page()
    shot("home-after-midnight")
    look("midnight")
    # The phone itself starts again, and tells every app so.
    sh("stop; start")
    time.sleep(20)
    for _ in range(60):
        if sh("getprop sys.boot_completed").strip() == "1" and "package:" in sh("pm path android") and "mCurrentFocus=Window" in sh("dumpsys window"):
            break
        time.sleep(3)
    time.sleep(40)
    # The name of an alarm has our own names of actions, which the build of a push does not change.
    alarms = sum(1 for line in sh("dumpsys alarm").splitlines() if "walarm" in line and "wadhakkir" in line)
    print("alarms after the restart:", alarms)
    if not alarms:
        problems.append("no alarm was set again after the restart of the phone")
    widgets_page()
    shot("home-after-restart")
    page("today")
    look("the restart of the phone")
else:
    add_widgets()
    look("adding the widgets")
    end = time.time() + MINUTES * 60
    seed = 20270101
    events = 0
    while time.time() < end:
        page(ROUTES[seed % len(ROUTES)])
        with open(OUT / f"monkey-{seed}.txt", "wb") as out:
            subprocess.run(
                ["adb", "shell", f"monkey -p {PKG} -s {seed} --throttle 120 --pct-syskeys 0 --pct-appswitch 4 --pct-rotation 2 --ignore-crashes --ignore-timeouts --ignore-security-exceptions -v 900"],
                stdout=out, stderr=out, timeout=900,
            )
        seed += 7
        events += 900
        look(f"random touches {seed}")
    print(f"{events} random touches in {MINUTES} minutes")
    shot("after-the-touches")

crashes = [f for f in found if f[1] == "crash"]
(OUT / "found.txt").write_text("\n\n".join(f"{where} · {kind}\n{text}" for where, kind, text in found) or "nothing")
(OUT / "caught.txt").write_text("\n".join(sorted(caught)) or "nothing")
print(f"::notice title={PART}::{len(crashes)} crashes, {len(found) - len(crashes)} times not responding, {len(caught)} failures that were caught")
for where, kind, text in found[:10]:
    print(f"::error title={kind}: {where}::" + text[:900].replace("%", "%25").replace("\n", "%0A"))
for line in sorted(caught)[:10]:
    print("::warning title=Caught::" + line.replace("%", "%25"))
for p in problems:
    print(f"::error title=Emulator::{p}")
raise SystemExit(1 if found or problems else 0)
