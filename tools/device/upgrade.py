#!/usr/bin/env python3
"""Installs the version people have now, saves a city, a bookmark, a wird and a setting, installs the new one over it and finds
them all, with the alarms set before the app is opened. Measures the first start of both on the same emulator.
usage: upgrade.py <old.apk> <out folder> <new.apk>
"""
import re
import statistics
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import APK, OUT, PKG, adb, digits, find, finish, nodes, page, prepare, problems, sh, shot, swipe, tap  # noqa: E402

NEW = sys.argv[3]
START = f"am start -W -n {PKG}/com.wadhakkir.MainActivity"
report = []


def starts(n=11):
    """Milliseconds from the tap to the first drawn page, from cold; the middle one of [n]."""
    times = []
    for _ in range(n):
        sh(f"am force-stop {PKG}")
        time.sleep(2)
        m = re.search(r"TotalTime: (\d+)", sh(START))
        if m:
            times.append(int(m.group(1)))
        time.sleep(3)
    return int(statistics.median(times[1:])) if len(times) > 1 else 0


def measure(name, apk):
    sh(f"cmd package compile --reset {PKG}")
    plain = starts()
    # What a phone does by itself in the first nights: it compiles the part of the app that its profile names.
    sh(f"am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE {PKG}/androidx.profileinstaller.ProfileInstallReceiver")
    time.sleep(3)
    sh(f"cmd package compile -f -m speed-profile {PKG}")
    ready = starts()
    line = f"{name}: start {plain} ms as installed, {ready} ms after the phone compiled the profile; APK {Path(apk).stat().st_size / 1e6:.1f} MB"
    print(line)
    report.append(line)


def written(words):
    return any(words in t for t, _, _ in nodes())


def alarms():
    return len(set(re.findall(rf"\*walarm\*:[^\s}}]*wadhakkir[^\s}}]*|{re.escape(PKG)}/[^\s}}]*Receiver", sh("dumpsys alarm"))))


def version():
    return tuple(int(n) for n in re.findall(r"versionName=(\d+)\.(\d+)\.(\d+)", sh(f"dumpsys package {PKG}"))[0])


def numbers():
    return [int(t.translate(digits)) for t, _, _ in nodes() if re.fullmatch(r"\d{1,3}", t.translate(digits))]


def kept():
    """What the three pages show of the data that was filled in."""
    page("prayer_tracker")
    times = [t.translate(digits) for t, _, _ in nodes() if re.fullmatch(r"\d{1,2}:\d\d", t.translate(digits))]
    found = {"the city": written("القاهرة") and bool(times), "the setting «٢٤ ساعة»": any(re.match(r"1[3-9]:|2\d:", t) for t in times)}
    page("quran_bookmarks")
    found["the bookmark"] = written("الإخلاص")
    if not found["the bookmark"] and version() >= (1, 2, 0):
        page("quran_marks")
        found["the bookmark"] = written("الإخلاص")
    page("daily_quran")
    found["the wird"] = max(numbers(), default=0)
    return found


def add_wird():
    page("daily_quran")
    at = find("إضافة", exact=True)
    for _ in range(3):
        if at:
            sh(f"input tap {at[0]} {at[1]}")
            time.sleep(1)


def write_city():
    sh("settings put secure stylus_handwriting_enabled 0")
    tap("ابحث عن مدينتك")
    time.sleep(2)
    sh("input text cairo")
    time.sleep(2)
    if "mInputShown=true" in sh("dumpsys input_method"):
        sh("input keyevent 4")
        time.sleep(2)


def open_word():
    page("quran_reader/112")
    for words in ("ٱللَّهُ", "أَحَدٌ"):
        at = find(words, wait=5)
        if at:
            sh(f"input tap {at[0]} {at[1]}")
            time.sleep(2)
            return


def fill_1_0():
    """The pages of 1.0.2."""
    page("prayer_tracker")
    tap("يدوي", exact=True)
    write_city()
    tap("القاهرة، مصر", exact=True)
    open_word()
    tap("حفظ الآية", exact=True)
    add_wird()
    page("settings")
    for _ in range(6):
        if find("٢٤ ساعة (", wait=2):
            break
        swipe(700)
    tap("٢٤ ساعة (")


def fill_1_1():
    """The pages since 1.1.0."""
    page("prayer_tracker")
    write_city()
    tap("القاهرة", exact=True)
    open_word()
    # The box has this button, and since 1.2.0 the bar of the page below it too: the upper one belongs to the ayah.
    # In 1.1.0 the card under the page has the sign «حفظ: الآية …».
    at = min(((y, x) for t, x, y in nodes() if t == "فاصل" or t.startswith("حفظ: الآية")), default=None)
    if at:
        sh(f"input tap {at[1]} {at[0]}")
        time.sleep(1.5)
        # Since 1.2.0 a window asks for a name first.
        done = find("حفظ", exact=True, wait=3) if OLD >= (1, 2, 0) else None
        if done:
            sh(f"input tap {done[0]} {done[1]}")
            time.sleep(1.5)
    shot("up-0-bookmark")
    add_wird()
    page("settings")
    for _ in range(6):
        if find("الوقت", exact=True, wait=2):
            break
        swipe(700)
    tap("الوقت", exact=True)
    tap("٢٤ ساعة", exact=True)


prepare(demo=False)
# Without internet: our server offers the newest version to an older one, and that window would lie over the pages.
sh("svc wifi disable; svc data disable")
OLD = version()
name = ".".join(map(str, OLD))
print("updating from", name)

# Its own first opening is skipped, and the city chosen on its prayer page.
sh(START)
time.sleep(6)
# 1.0.2 has one button for all of it; since 1.1.0 «تخطي» passes one of the four steps, and a setup that was left half-way comes again.
at = find("تخطَّ الإعداد الآن", exact=True, wait=6)
if at:
    sh(f"input tap {at[0]} {at[1]}")
    time.sleep(3)
for _ in range(6):
    at = find("تخطي", exact=True, wait=3)
    if not at:
        break
    sh(f"input tap {at[0]} {at[1]}")
    time.sleep(2)
# As a person who comes back: what was not finished in the old version would be asked there too, and says nothing about the update.
sh(f"am force-stop {PKG}")
sh(START)
time.sleep(5)
if written("أين تصلي؟") and find("تخطي", exact=True, wait=2):
    problems.append(f"the test did not finish the first opening of {name}; this says nothing about the update")
    finish()
(fill_1_0 if OLD < (1, 1, 0) else fill_1_1)()
before = kept()
print("before the update:", before)
shot("up-1-before")
# Without its data the old version proves nothing about the update: the test ends here and says so.
missing = [what for what, there in before.items() if not there or what == "the wird" and there < 3]
if missing:
    problems.append(f"the test did not fill in {', '.join(missing)} in {name}; this says nothing about the update")
    finish()
measure(name, APK)

adb("install", "-r", NEW, check=True)
time.sleep(15)
left = alarms()
print("alarms before the first opening of the new version:", left)
if left == 0:
    problems.append("no alarm was set again after the update")
sh(START)
time.sleep(8)
shot("up-5-first-opening")
if written("أين تصلي؟"):
    problems.append("the whole first opening came after an update")
if OLD < (1, 1, 0):
    if not written("كم تنبيهًا تريد؟"):
        problems.append("the two steps about the alerts did not come after the update")
    for words in ("التالي", "تم"):
        tap(words, exact=True)
    time.sleep(3)
shot("up-6-today")
if written("أين تصلي؟"):
    problems.append("the city was lost")
after = kept()
print("after the update:", after)
shot("up-7-after")
problems += [f"{what} was lost" for what in before if what != "the wird" and not after[what]]
if after["the wird"] != before["the wird"]:
    problems.append(f"the wird was {before['the wird']} and is {after['the wird']}")
measure("the new version", NEW)
(OUT / "start-times.txt").write_text("\n".join(report))
# A log needs a sign-in, an annotation does not.
print("::notice title=Start and size::" + "%0A".join(report))
finish()
