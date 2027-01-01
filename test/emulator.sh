#!/bin/bash
# Starts a throwaway Android TV emulator without a window, on port 5600. Stop it with: test/emulator.sh stop
set -euo pipefail
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"; IMAGE="system-images/android-34/android-tv/arm64-v8a"
export ANDROID_AVD_HOME="${TMPDIR:-/tmp}/tv-app-row-avd"; AVD="$ANDROID_AVD_HOME/row_tv.avd"
if [ "${1:-}" = stop ]; then
  adb -s emulator-5600 emu kill || true
  sleep 4; rm -rf "$ANDROID_AVD_HOME"; exit
fi
[ -d "$SDK/$IMAGE" ] || { echo "Install the image first: sdkmanager 'system-images;android-34;android-tv;arm64-v8a'"; exit 1; }
mkdir -p "$AVD"
printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-34\n' "$AVD" > "$ANDROID_AVD_HOME/row_tv.ini"
cat > "$AVD/config.ini" <<CONFIG
abi.type=arm64-v8a
hw.cpu.arch=arm64
hw.cpu.ncore=4
hw.dPad=yes
hw.gpu.enabled=yes
hw.keyboard=yes
hw.lcd.density=320
hw.lcd.height=1080
hw.lcd.width=1920
hw.ramSize=2048
disk.dataPartition.size=4G
image.sysdir.1=$IMAGE/
tag.id=android-tv
CONFIG
nohup "$SDK/emulator/emulator" -avd row_tv -port 5600 -no-window -no-audio -no-snapshot -no-boot-anim -gpu host > "$ANDROID_AVD_HOME/log" 2>&1 &
for _ in $(seq 1 90); do
  [ "$(adb -s emulator-5600 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { sleep 6; echo "ready: emulator-5600"; exit; }
  sleep 1
done
echo "the emulator did not start, see $ANDROID_AVD_HOME/log"; exit 1
