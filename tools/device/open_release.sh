#!/usr/bin/env bash
# Installs a signed release APK on the connected emulator, opens it, and fails when it crashes or stops answering.
# Used by .github/workflows/android-release.yml.   usage: open_release.sh <file.apk>
set -euo pipefail
APK="$1"
PKG=com.wadhakkir
OUT=open-report
mkdir -p "$OUT"

running() { adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' || true; }

fail() {
  adb logcat -d > "$OUT/logcat.txt" || true
  # The log of a run needs a sign-in; an annotation does not. The first lines name the cause.
  { grep -A 12 -E "FATAL EXCEPTION|ANR in $PKG|>>> $PKG|[0-9] E (Wa(App|Seed|Main|Prayer|Adhan|Notice|AlertSettings|Setup|Today|Day|Fasting|DailyPost|Reminder|Update)|AzkarRepository) *:" "$OUT/logcat.txt" || true; } |
    head -40 | cut -c1-300 | sed 's/%/%25/g' | awk -v t="$1" '{ s = s "%0A" $0 } END { print "::error title=Release APK::" t s }'
  exit 1
}

# Start the app, or send the running one to a page ($1), exactly as a notification button does.
open_app() {
  local extra=()
  if [ -n "${1:-}" ]; then extra=(--es open_route "$1"); fi
  adb shell am start -W --activity-single-top --activity-clear-top -n "$PKG/.MainActivity" ${extra[@]+"${extra[@]}"} | tee "$OUT/start.txt"
  if ! grep -q "Status: ok" "$OUT/start.txt"; then fail "the app did not start"; fi
}

# The same process must still be there, in front, with nothing reported against it.
check() {
  local where="$1"
  # Files, not pipes: with pipefail, "adb | grep -q" can report "not found" for a line that is there.
  adb logcat -d -b crash > "$OUT/crash.txt"
  adb logcat -d > "$OUT/logcat.txt"
  adb shell dumpsys activity activities > "$OUT/activities.txt"
  if grep -q "$PKG" "$OUT/crash.txt"; then fail "crash: $where"; fi
  if grep -q "ANR in $PKG" "$OUT/logcat.txt"; then fail "not responding: $where"; fi
  if [ -z "$PID" ] || [ "$(running)" != "$PID" ]; then fail "the process ended: $where"; fi
  if ! grep -qE "ResumedActivity.*$PKG/" "$OUT/activities.txt"; then fail "the app is not in front: $where"; fi
  adb exec-out screencap -p > "$OUT/$where.png"
  echo "ok: $where"
}

# Messages about other programs (a slow launcher) must not lie over the pictures; crashes are read from the log.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null || true
adb install "$APK"
adb logcat -b all -c || true

open_app
sleep 30
PID="$(running)"
check 01-first-start

n=1
for page in today quran worship_hub posts ramadan settings prayer_tracker notifications quran_surahs adhkar adhkar/morning hadith_list hadith_search hadith_types fasting fasting/secrets accountability guide updates widgets my_wird tasbih hijri_calendar daily_quran quran_khatma quran_reader/2; do
  n=$((n + 1))
  open_app "$page"
  sleep 4
  name="$(printf '%02d' "$n")-${page//\//-}"
  check "$name"
  # The rest of a long page: pictures for the owner.
  if [ "$page" = notifications ]; then
    for part in b c; do adb shell input swipe 540 1700 540 700 600; sleep 2; check "$name-$part"; done
  fi
done

# 1.0.0 crashed only when it was opened again, so a second cold start is part of the check.
adb shell am force-stop "$PKG"
open_app
sleep 15
PID="$(running)"
check 30-second-start

# Work beside the screen (alarms, bundled content) logs a failure instead of closing the app.
# Only the app's own processes: another program's tag may start with the same letters (WakeLock of Google's services).
for pid in $(grep -oE "Start proc [0-9]+:$PKG/" "$OUT/logcat.txt" | grep -oE "[0-9]+" | sort -u); do
  OWN="${OWN:+$OWN|}$pid"
done
if [ -z "${OWN:-}" ]; then fail "the app's own log was not found"; fi
if grep -E "^[^ ]+ +[^ ]+ +($OWN) +[0-9]+ E (Wa[A-Za-z]*|AzkarRepository) *:" "$OUT/logcat.txt"; then fail "an error in the app's own log"; fi
echo "The release APK opened twice and showed every page without a crash."
