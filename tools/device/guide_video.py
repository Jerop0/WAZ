#!/usr/bin/env python3
"""Records the film of «كيف أستخدم التطبيق؟» on the emulator. guide_captions.py then writes the words under the picture.
usage: guide_video.py <file.apk> <out folder>
"""
import json
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import OUT, PKG, adb, find, finish, prepare, problems, sh, swipe, tap  # noqa: E402

captions = []


def say(text):
    captions.append((time.time() - start, text))


def step(words, exact=True, wait=12):
    """A person first looks, then taps."""
    time.sleep(1.2)
    tap(words, exact=exact, wait=wait)


prepare()
sh("wm size 1080x2160; wm density 443; cmd uimode night no")
sh(f"pm revoke {PKG} android.permission.POST_NOTIFICATIONS; pm grant {PKG} android.permission.POST_NOTIFICATIONS")
film = subprocess.Popen(["adb", "shell", "screenrecord --size 540x1080 --bit-rate 3000000 --time-limit 150 /sdcard/guide.mp4"])
time.sleep(1.5)
start = time.time()
say("أول مرة تفتح التطبيق: أربع خطوات قصيرة")
sh(f"am start -W -n {PKG}/com.wadhakkir.MainActivity")
find("القاهرة", exact=True, wait=40)
time.sleep(2)
say("اختر مدينتك، فتُحسب المواقيت وحدها")
step("القاهرة")
time.sleep(2)
step("التالي")
say("اختر عدد التنبيهات وشكلها")
time.sleep(3)
step("التالي")
say("ثم الصوت. يبدأ بدون صوت")
time.sleep(3)
step("التالي")
time.sleep(2)
if find("ادخل إلى التطبيق", exact=True, wait=3):
    tap("ادخل إلى التطبيق", exact=True)
else:
    tap("ليس الآن", exact=True)
say("هذه صفحة اليوم: الصلاة القادمة ووردك")
time.sleep(4)
say("كل الإعدادات من هنا")
step("الإعدادات والمزيد")
time.sleep(1.5)
step("الأذان والإشعارات")
say("من هنا تتحكم في كل إشعار")
time.sleep(3)
say("لتغيير الصوت: اضغط عليه، ثم اختر")
step("الصوت عند دخول الوقت")
time.sleep(2.5)
step("نغمة هادئة", exact=False)
time.sleep(3)
step("الصوت عند دخول الوقت")
say("لإيقاف تذكير: أغلقه من هنا")
time.sleep(1)
swipe(700)
step("منشور الصباح")
time.sleep(2)
step("منشور الصباح")
time.sleep(2)
sh("input keyevent 4")
time.sleep(1.5)
sh("input keyevent 4")
time.sleep(1.5)
say("والقرآن له صفحته: تابع القراءة أو ابحث")
step("القرآن")
time.sleep(3)
swipe(600)
time.sleep(2)
end = time.time() - start + 1
time.sleep(1.5)
sh("pkill -INT screenrecord")
film.wait(timeout=30)
time.sleep(2)
adb("pull", "/sdcard/guide.mp4", str(OUT / "raw.mp4"), check=True)


(OUT / "captions.json").write_text(json.dumps({"end": end, "captions": captions}, ensure_ascii=False), encoding="utf-8")
print(f"::notice title=Guide film::{end:.0f} seconds, {len(captions)} captions")
if len(captions) != 10:
    problems.append("a caption is missing")
finish()
