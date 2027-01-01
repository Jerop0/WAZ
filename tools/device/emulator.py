"""Drives a release APK on an emulator the way a person does: taps on what is written on the screen, and a clock that is
moved. Shared by the scripts beside it; all are called with <file.apk> <out folder> first."""
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = os.environ.get("WAZ_PKG", "com.wadhakkir")  # com.wadhakkir.debug for the build of a push
APK, OUT = sys.argv[1], Path(sys.argv[2])
OUT.mkdir(parents=True, exist_ok=True)
problems = []


def adb(*args, check=False):
    for last in (False, False, True):
        try:
            r = subprocess.run(["adb", *args], capture_output=True, timeout=120)
            break
        except subprocess.TimeoutExpired:
            # The line to the emulator hangs now and then, not the app: begin it again. A phone that stays silent is still a failure.
            if last:
                raise
            print("no answer to adb", args[0], "- the line is begun again")
            for again in ("kill-server", "start-server", "wait-for-device"):
                subprocess.run(["adb", again], capture_output=True, timeout=120)
    if check and r.returncode:
        raise SystemExit(f"adb {args[0]} failed: {r.stderr.decode(errors='replace')}")
    return r.stdout


def sh(cmd):
    return adb("shell", cmd).decode(errors="replace")


digits = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")


def nodes():
    """Everything written on the screen: (text, x, y)."""
    for _ in range(4):
        raw = adb("exec-out", "uiautomator dump /dev/tty").decode(errors="replace")
        m = re.search(r"<hierarchy.*</hierarchy>", raw, re.S)
        if m:
            out = []
            for n in ET.fromstring(m.group(0)).iter("node"):
                x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n.get("bounds")))
                for text in {n.get("text"), n.get("content-desc")} - {""}:
                    out.append((text, (x1 + x2) // 2, (y1 + y2) // 2))
            return out
        time.sleep(2)
    return []


def box_of(beginning, ending):
    """The place (left, top, right, bottom) of what a screen reader reads out with these first and last words. The pages beside the open one
    are there too, outside the screen."""
    raw = ""
    for _ in range(4):
        raw = adb("exec-out", "uiautomator dump /dev/tty").decode(errors="replace")
        m = re.search(r"<hierarchy.*</hierarchy>", raw, re.S)
        for n in ET.fromstring(m.group(0)).iter("node") if m else []:
            said = n.get("content-desc", "")
            box = tuple(map(int, re.findall(r"-?\d+", n.get("bounds"))))
            if said.startswith(beginning) and said.endswith(ending) and box[2] - box[0] > 20 and box[3] > box[1]:
                return box
        time.sleep(2)
    (OUT / f"not-found-{int(time.time())}.xml").write_text(raw)
    return None


def open_word(surah, ayah, steps=0):
    """Touches the first word of an ayah in the Mushaf, then goes on with the arrow."""
    text = json.loads((Path(__file__).resolve().parents[2] / "app/src/main/assets/quran/quran_hafs20.json").read_text())[str(surah)][ayah - 1]
    page(f"quran_reader/{surah}?ayah={ayah}")
    time.sleep(2)
    at = box_of(" ".join(w for w in text.split(" ")[:3] if w != "۞")[:12], f"، الآية {ayah}")
    if at is None:
        problems.append(f"ayah {surah}:{ayah} is not on the page")
        return
    sh(f"input tap {at[2] - 45} {(at[1] + at[3]) // 2}")
    time.sleep(2)
    for _ in range(steps):
        tap("الكلمة التالية", exact=True, wait=4)


def add_widgets():
    """The three widgets, each with one press in the app and one in the phone's own window, and the line of the lock screen."""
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
    tap("شاشة القفل", exact=True, wait=5)
    time.sleep(2)


def widgets_page():
    """The home screen puts the widgets on its second page."""
    for _ in range(2):  # the first press may only leave the app, on the page where the home screen was
        sh("input keyevent 3")
        time.sleep(2)
    sh("input swipe 900 1100 100 1100 300")
    time.sleep(3)


def find(text, exact=False, wait=15):
    end = time.time() + wait
    while True:
        for t, x, y in nodes():
            if t == text or (not exact and text in t):
                return x, y
        if time.time() > end:
            return None
        time.sleep(1)


def tap(text, exact=False, wait=15):
    at = find(text, exact, wait)
    if at is None:
        problems.append(f"not on the screen: {text}")
        return False
    sh(f"input tap {at[0]} {at[1]}")
    time.sleep(1.5)
    return True


def page(route):
    sh(f"am start -W --activity-single-top --activity-clear-top -n {PKG}/com.wadhakkir.MainActivity --es open_route '{route}'")
    time.sleep(4)


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap -p"))
    print("picture:", name)


def swipe(up=900):
    sh(f"input swipe 540 1500 540 {1500 - up} 500")
    time.sleep(1.5)


def clock(epoch):
    """Sets the clock and lets the running app hear of it, as when a user changes the time."""
    sh(f"date @{epoch}")
    sh("am broadcast -a android.intent.action.TIME_SET")
    time.sleep(4)


def wait_notification(words, seconds):
    end = time.time() + seconds
    while time.time() < end:
        dump = sh("dumpsys notification --noredact")
        mine = [r for r in dump.split("NotificationRecord(") if f"pkg={PKG}" in r[:300]]
        if any(words in r for r in mine):
            return True
        time.sleep(3)
    return False


def memory():
    """Some emulators start with 16 MB for an app, where the smallest phone of Android 8 and later gives 96. The usual 192 is set then."""
    limit = sh("getprop dalvik.vm.heapgrowthlimit").strip()
    print("memory for an app:", limit or "not set")
    if limit.endswith("m") and int(limit[:-1]) >= 96:
        return
    sh("setprop dalvik.vm.heapgrowthlimit 192m; setprop dalvik.vm.heapsize 512m; stop; start")
    time.sleep(15)
    for _ in range(60):
        if sh("getprop sys.boot_completed").strip() == "1" and "package:" in sh("pm path android") and "mCurrentFocus=Window" in sh("dumpsys window"):
            break
        time.sleep(3)
    time.sleep(10)


def prepare(demo=True):
    """A clean Cairo phone with the app installed and its alerts allowed."""
    adb("wait-for-device")
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    memory()
    sh("settings put global hide_error_dialogs 1; am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
    sh("wm size 1080x1920; wm density 420; settings put global auto_time 0; settings put global auto_time_zone 0")
    sh("cmd alarm set-timezone Africa/Cairo")
    print("zone:", sh("getprop persist.sys.timezone").strip(), "| root:", sh("id -u").strip())
    adb("install", APK, check=True)
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS; appops set {PKG} SCHEDULE_EXACT_ALARM allow; dumpsys deviceidle whitelist +{PKG}")
    for extra in () if not demo else ("enter", "clock -e hhmm 1000", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e fully true",
                  "network -e mobile hide", "notifications -e visible false"):
        sh("settings put global sysui_demo_allowed 1")
        sh(f"am broadcast -a com.android.systemui.demo -e command {extra}")


def first_opening():
    """The four steps of the first opening: Cairo from the list, everything else as it is offered."""
    # Without a page to open: a link would go past the first opening.
    sh(f"am start -W -n {PKG}/com.wadhakkir.MainActivity")
    time.sleep(6)
    if not tap("القاهرة", exact=True, wait=40):
        shot("check-city")
    for _ in range(3):
        tap("التالي", exact=True)
    if not tap("ادخل إلى التطبيق", exact=True, wait=6):
        problems.pop()
        tap("ليس الآن", exact=True)
    time.sleep(3)


def time_of_asr():
    """HH:MM as the prayer page writes it (twelve hours), and the same moment as seconds since 1970."""
    seen = nodes()
    asr_y = next((y for t, x, y in seen if t == "العصر"), None)
    times = [(abs(y - asr_y), t.translate(digits)) for t, x, y in seen if re.fullmatch(r"\d{1,2}:\d\d", t.translate(digits))] if asr_y else []
    asr = min(times)[1] if times else None
    if asr is None:
        return None, 0
    hour, minute = map(int, asr.split(":"))
    asr = f"{hour + 12 if hour < 12 else hour}:{minute:02d}"  # Asr is always in the afternoon
    day = sh("date +%Y-%m-%d").strip()
    return asr, int(sh(f"date -d '{day} {asr}:00' +%s").strip() or 0)


def finish():
    crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    (OUT / "crash.txt").write_text(crash)
    (OUT / "logcat.txt").write_bytes(adb("logcat", "-d"))
    if PKG in crash:
        problems.append("the app crashed")
    for p in problems:
        print(f"::error title=Emulator::{p}")
    raise SystemExit(1 if problems else 0)
