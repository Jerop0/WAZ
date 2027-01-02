"""Pictures of the app's real notifications, as Android shows them: it moves the clock to each alarm that the app itself set.
Called at the end of store_screens.py; prints a problem when one does not come."""
import re
import time

from emulator import PKG, clock, find, nodes, page, problems, sh, shot, swipe, tap, wait_notification

BEFORE, AT, DAILY = "PRAYER_REMINDER", "action.ADHAN", "REMINDER_ALARM"


def alarm(kind):
    """When the app's next alarm of this kind goes off, in seconds since 1970."""
    lines = sh("dumpsys alarm").splitlines()
    for i, line in enumerate(lines):
        if "walarm" in line and "wadhakkir" in line and kind in line:
            m = re.search(r"(?:origWhen|when)=(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)", " ".join(lines[i:i + 4]))
            if m:
                return int(sh(f"date -d '{m.group(1)}' +%s").strip() or 0)
    return 0


def to_day(text):
    sh(f"date {text}; am broadcast -a android.intent.action.TIME_SET")
    time.sleep(8)


def clear_all():
    """Two notifications of an app lie in one group, and then none of them has its buttons."""
    sh("cmd statusbar expand-notifications")
    if not tap("Clear all", exact=True, wait=3):
        problems.pop()
        sh("cmd statusbar collapse")


def comes(kind, words, name):
    """Goes to just before the alarm, waits for its notification, opens the shade and takes a picture of it."""
    at = alarm(kind)
    if not at:
        problems.append(f"{name}: the app set no alarm")
        return
    clear_all()
    clock(at - 12)
    if not wait_notification(words, 100):
        problems.append(f"{name}: «{words}» did not come")
        return
    time.sleep(2)
    sh("cmd statusbar expand-notifications")
    time.sleep(3)
    if find("عرض المنشور", exact=True, wait=2) is None:
        # It may open by itself in between, and then there is nothing to press.
        at = find("Expand", exact=True, wait=2)
        if at:
            sh(f"input tap {at[0]} {at[1]}")
            time.sleep(1.5)
    shot(f"notice-{name}")
    sh("cmd statusbar collapse")


def switch(text):
    """A switch or a choice on the page of the notifications, wherever it stands."""
    page("notifications")
    for _ in range(5):
        if find(text, exact=True, wait=2):
            return tap(text, exact=True, wait=2)
        swipe(700)
    problems.append(f"not on the page of the notifications: {text}")
    return False


def notices():
    sh("settings put system user_rotation 0; cmd uimode night no; settings put system font_scale 1.0; input keyevent 3")
    to_day("122913302026.00")  # Tuesday, half past one: an ordinary day
    switch("بعد الصلاة")
    sh("input keyevent 3")
    time.sleep(4)
    comes(BEFORE, "صلاة العصر", "before")
    comes(AT, "حان وقت صلاة العصر", "at")
    comes(BEFORE, "بعد صلاة العصر", "after")
    comes(DAILY, "وقت القيام", "night")
    sh("cmd uimode night yes")
    comes(DAILY, "وقت الشروق", "sunrise-dark")
    comes(AT, "حان وقت صلاة", "at-dark")
    sh("cmd uimode night no")
    to_day("021216002027.00")  # the month of Ramadan
    comes(AT, "حان وقت صلاة المغرب", "iftar")
    switch("القصير")
    switch("وقت القيام")
    sh("input keyevent 3")
    time.sleep(4)
    comes(AT, "حان وقت صلاة العشاء", "short")
    comes(DAILY, "وقت القيام", "qiyam-short")
    switch("الطويل")
    for scale in ("1.3", "2.0"):
        sh(f"settings put system font_scale {scale}; input keyevent 3")
        time.sleep(4)
        comes(AT, "حان وقت صلاة", f"letters-{scale}")
    sh("settings put system font_scale 1.0")
    print("notices:", len(nodes()), "for", PKG)
