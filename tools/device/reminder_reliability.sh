#!/usr/bin/env bash
# Helper for docs/DEVICE_TEST_REMINDERS.md. Runs on the owner's computer with one phone connected over adb.
# It only changes test conditions that "reset" undoes. It never grants a permission or reads app data.
set -euo pipefail
PKG="${PKG:-com.wadhakkir.debug}"
SERIAL="${SERIAL:-}"
sh_() { adb ${SERIAL:+-s "$SERIAL"} shell "$@"; }

usage() {
  cat <<'TXT'
usage: [PKG=com.wadhakkir.debug] [SERIAL=...] tools/device/reminder_reliability.sh <command>
  info           device, permissions, battery state and the app's pending alarms
  alarms         only the app's pending alarms
  doze           unplug (simulated), screen off, force Doze
  saver          unplug (simulated) and turn Battery Saver on
  bucket NAME    put the app in a standby bucket (active|working_set|frequent|rare|restricted)
  kill           let Android kill the background process (alarms must survive)
  force-stop     like the system's Force stop (alarms are cancelled until the app is opened)
  logs           follow the app's reminder log tags
  reset          undo doze, saver and bucket
TXT
}

alarms() { sh_ dumpsys alarm | grep -F -A 6 "$PKG" | head -120 || true; }

case "${1:-}" in
  info)
    adb ${SERIAL:+-s "$SERIAL"} get-state >/dev/null
    echo "model: $(sh_ getprop ro.product.manufacturer) $(sh_ getprop ro.product.model)"
    echo "android: $(sh_ getprop ro.build.version.release) / API $(sh_ getprop ro.build.version.sdk)"
    echo "emulator: $(sh_ getprop ro.kernel.qemu)"     # 1 means this is NOT a physical device
    echo "timezone: $(sh_ getprop persist.sys.timezone)"
    sh_ dumpsys package "$PKG" | grep -E "versionName|versionCode|POST_NOTIFICATIONS: granted" || true
    echo "exact alarm op: $(sh_ cmd appops get "$PKG" SCHEDULE_EXACT_ALARM)"
    echo "background op: $(sh_ cmd appops get "$PKG" RUN_ANY_IN_BACKGROUND)"
    echo "standby bucket: $(sh_ am get-standby-bucket "$PKG")"
    echo "battery saver: $(sh_ settings get global low_power)"
    echo "doze: $(sh_ dumpsys deviceidle get deep)"
    alarms ;;
  alarms) alarms ;;
  doze) sh_ dumpsys battery unplug; sh_ input keyevent KEYCODE_SLEEP; sleep 2; sh_ dumpsys deviceidle force-idle ;;
  saver) sh_ dumpsys battery unplug; sh_ settings put global low_power 1 ;;
  bucket) sh_ am set-standby-bucket "$PKG" "${2:?bucket name}"; sh_ am get-standby-bucket "$PKG" ;;
  kill) sh_ input keyevent KEYCODE_HOME; sh_ am kill "$PKG"; sh_ pidof "$PKG" || echo "process is gone"; alarms ;;
  force-stop) sh_ am force-stop "$PKG"; alarms ;;
  logs) adb ${SERIAL:+-s "$SERIAL"} logcat -s WaReminder WaNotifications WaMain WaRestriction WaAdhan AlarmManager ;;
  reset)
    sh_ dumpsys deviceidle unforce || true
    sh_ settings put global low_power 0
    sh_ dumpsys battery reset
    sh_ am set-standby-bucket "$PKG" active ;;
  *) usage; exit 1 ;;
esac
