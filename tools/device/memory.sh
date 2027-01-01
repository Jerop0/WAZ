#!/usr/bin/env bash
# Some emulators start with 16 MB for an app, where the smallest phone of Android 8 and later gives 96: the usual 192 is set then. For the
# tests that Gradle runs; the scripts in Python do the same in emulator.py.
set -u
adb wait-for-device
limit="$(adb shell getprop dalvik.vm.heapgrowthlimit | tr -d '\r')"
echo "memory for an app: ${limit:-not set}"
number="${limit%m}"
if [[ "$limit" == *m ]] && [[ "$number" =~ ^[0-9]+$ ]] && [ "$number" -ge 96 ]; then exit 0; fi
adb root
sleep 3
adb wait-for-device
adb shell 'setprop dalvik.vm.heapgrowthlimit 192m; setprop dalvik.vm.heapsize 512m; stop; start'
sleep 15
for _ in $(seq 60); do
  if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && adb shell pm path android | grep -q package: && adb shell dumpsys window | grep -q mCurrentFocus=Window; then break; fi
  sleep 3
done
sleep 10
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global "$scale" 0; done
echo "memory for an app now: $(adb shell getprop dalvik.vm.heapgrowthlimit | tr -d '\r')"
