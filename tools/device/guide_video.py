#!/usr/bin/env python3
"""Records the film of «كيف أستخدم التطبيق؟» on the emulator and writes its words under the picture: no voice, 60 to 90 seconds,
under 3 MB.   usage: guide_video.py <file.apk> <out folder>
"""
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from emulator import OUT, PKG, adb, find, finish, prepare, problems, sh, swipe, tap  # noqa: E402

FONT = Path(__file__).resolve().parents[2] / "app/src/main/res/font"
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
step("المزيد والإعدادات")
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


def stamp(s):
    return f"{int(s // 3600)}:{int(s // 60) % 60:02d}:{s % 60:05.2f}"


lines = ["[Script Info]", "PlayResX: 540", "PlayResY: 1200", "", "[V4+ Styles]",
         "Format: Name, Fontname, Fontsize, PrimaryColour, OutlineColour, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding",
         "Style: C,IBM Plex Sans Arabic,30,&H00F6F2EE,&H00000000,0,0,2,24,24,36,1", "", "[Events]", "Format: Start, End, Style, Text"]
for (at, text), until in zip(captions, [c[0] for c in captions[1:]] + [end]):
    lines.append(f"Dialogue: {stamp(at)},{stamp(until)},C,{text}")
(OUT / "guide.ass").write_text("\n".join(lines), encoding="utf-8")
# From the first drawn second to the end; the words have 120 rows of their own under the picture.
rate = int(2_600_000 * 8 / max(end, 1) / 1000)
look = f"fps=20,scale=540:1080,pad=540:1200:0:0:color=0x0F171E,subtitles={OUT / 'guide.ass'}:fontsdir={FONT}"
base = ["ffmpeg", "-y", "-loglevel", "error", "-ss", "0", "-t", str(end), "-i", str(OUT / "raw.mp4"), "-vf", look, "-an", "-c:v", "libx264",
        "-preset", "slow", "-pix_fmt", "yuv420p", "-b:v", f"{rate}k", "-passlogfile", str(OUT / "pass")]
subprocess.run([*base, "-pass", "1", "-f", "null", "/dev/null"], check=True)
subprocess.run([*base, "-pass", "2", "-movflags", "+faststart", str(OUT / "guide.mp4")], check=True)
size = (OUT / "guide.mp4").stat().st_size
print(f"::notice title=Guide film::{end:.0f} seconds, {size / 1e6:.2f} MB")
if not 55 <= end <= 95:
    problems.append(f"the film takes {end:.0f} seconds")
if size >= 3_000_000:
    problems.append(f"the film has {size} bytes")
finish()
