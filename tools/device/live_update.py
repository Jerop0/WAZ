#!/usr/bin/env python3
"""After a version was sent to everyone: an older signed version looks for it on our real server, gets it, installs it and keeps its data.
usage: live_update.py <old.apk> <out folder> <versionCode that must arrive>
"""
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import PKG, find, finish, first_opening, page, prepare, problems, sh, shot, tap  # noqa: E402

WANTED = int(sys.argv[3])


def version():
    m = re.search(r"versionCode=(\d+)", sh(f"dumpsys package {PKG}"))
    return int(m.group(1)) if m else 0


prepare(demo=False)
sh(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow")
# A quarter past two in the morning of today: far from every prayer, and a day on which the certificate of the server is valid.
sh(f"date {sh('date +%m%d').strip()}0215{sh('date +%Y').strip()}.00; am broadcast -a android.intent.action.TIME_SET")
old = version()
first_opening()
if find("لاحقًا", exact=True, wait=10):
    shot("0-sheet")
    tap("لاحقًا", exact=True)
page("updates")
shot("1-before")
tap("ابحث عن تحديث", exact=True)
if not find("جاهزة", wait=240):
    problems.append("the new version did not become ready")
shot("2-ready")
sh("input keyevent 3")
end = time.time() + 180
while version() == old and time.time() < end:
    time.sleep(3)
new = version()
print(f"{old} -> {new}")
if new != WANTED:
    problems.append(f"the phone has {new} and not {WANTED}")
    sh("cmd statusbar expand-notifications")
    time.sleep(2)
    shot("3-not-installed")
    finish()
time.sleep(12)
if not re.search(r"wadhakkir", sh("dumpsys alarm")):
    problems.append("no alarm was set again after the update")
page("today")
if not find("ما الجديد", wait=20):
    problems.append("«ما الجديد» was not shown")
shot("3-whats-new")
tap("حسنًا", exact=True)
page("prayer_tracker")
if not find("القاهرة", wait=8):
    problems.append("the city was lost")
shot("4-city")
page("worship_hub")
if not find("صلوات اليوم", exact=True, wait=8):
    problems.append("this is not the new «عبادتي»")
shot("5-worship")
finish()
