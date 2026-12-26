#!/usr/bin/env bash
set -uo pipefail
mkdir -p shots
trap 'dmesg 2>/dev/null | tail -30 > shots/dmesg.txt; pgrep -af qemu > shots/emulator.txt; free -m >> shots/emulator.txt' EXIT
adb root || true
adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install -r -g apks/debug/app-debug.apk || exit 1
adb install -r -g apks/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell dumpsys deviceidle whitelist +com.lastwave.app
RUN="com.lastwave.app.test/androidx.test.runner.AndroidJUnitRunner"
adb shell am instrument -w -r -e seedCarScreens true -e class com.lastwave.app.playback.auto.CarScreenSeed "$RUN" | tail -5
adb shell mkdir -p /data/data/com.lastwave.app/files/themes
for t in ${THEMES//,/ }; do adb push "$(ls themes/$t-*.lwp | head -1)" "/data/data/com.lastwave.app/files/themes/$t.lwp"; done
OWNER=$(adb shell stat -c %U /data/data/com.lastwave.app/files | tr -d '\r')
adb shell chown -R "$OWNER:$OWNER" /data/data/com.lastwave.app/files/themes
adb shell restorecon -R /data/data/com.lastwave.app/files/themes
adb logcat -c
adb logcat -v threadtime > shots/logcat.txt &
D=/sdcard/Android/data/com.lastwave.app/files/shots
( while sleep 6; do timeout 20 adb pull $D shots/ >/dev/null 2>&1; done ) &
timeout 300 adb shell am instrument -w -r -e themes "$THEMES" -e class com.lastwave.app.shots.ThemeShots "$RUN" | tee shots/run.txt | tail -15
timeout 60 adb pull /sdcard/Android/data/com.lastwave.app/files/shots shots/
kill $(jobs -p)
