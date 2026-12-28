#!/usr/bin/env bash
# Android 10 on an emulator does not take over the memory limit for apps and falls back to 16 MB, less than one full-size world
# needs. This sets 192 MB, what the game may use (spec 9.8), and restarts the part of Android that reads it. For CI only.
set -euo pipefail

api=$(adb shell getprop ro.build.version.sdk)
echo "API $api, limit per app: '$(adb shell getprop dalvik.vm.heapgrowthlimit)', heap: '$(adb shell getprop dalvik.vm.heapsize)'"
[ "$api" -gt 29 ] && exit 0

adb root
adb wait-for-device
adb shell setprop dalvik.vm.heapgrowthlimit 192m
adb shell setprop dalvik.vm.heapsize 512m
adb shell stop
adb shell setprop sys.boot_completed 0
adb shell start
for _ in $(seq 1 120); do
  if [ "$(adb shell getprop sys.boot_completed)" = 1 ] && adb shell pm path android >/dev/null 2>&1; then
    adb shell input keyevent 82
    echo "Restarted with a limit of $(adb shell getprop dalvik.vm.heapgrowthlimit)"
    exit 0
  fi
  sleep 2
done
echo "Android did not come back after the restart" >&2
exit 1
