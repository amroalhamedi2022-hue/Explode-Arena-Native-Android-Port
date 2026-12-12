#!/usr/bin/env bash
# Isolated headless emulator for the scratch visual fixtures. Never publishes any APK.
set -euo pipefail
out=$(realpath -m "${1:?Output directory}")
scene=${2:?Scene argument}
marker=${3:?Expected result marker}
shift 3
test "$#" -gt 0
for frame in "$@"; do [[ "$frame" =~ ^[A-Za-z0-9]+$ ]] || exit 2; done
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
: "${sdk:?Set Android SDK path with platform-tools installed}"
adb=$(realpath "$sdk/platform-tools/adb")
test -x "$adb"
mkdir -p "$out"
cd "$out"
export HOME="$out/home" ANDROID_USER_HOME="$out/home/.android"
export ANDROID_HOME="$out/runtime" ANDROID_SDK_ROOT="$out/runtime" ANDROID_AVD_HOME="$out/avd"
export ANDROID_ADB_SERVER_PORT=5048 ANDROID_SERIAL=emulator-5558 ANDROID_I_WANT_MY_TCG=yes
image="$out/runtime/system-images/android-24/default/x86"
avd="$out/avd/fixture.avd"
mkdir -p "$(dirname "$image")" "$avd" "$ANDROID_USER_HOME"
(
 if ! test -x runtime/emulator/emulator; then
  curl -fLsS --retry 2 https://dl.google.com/android/repository/emulator-linux_x64-16970787.zip -o host.zip
  echo '5f7314368fc6c05c937f6991bb4106214dc389e7  host.zip' | sha1sum -c
  unzip -oq host.zip -d runtime
  rm host.zip
 fi
) & host=$!
(
 if ! test -f "$image/system.img"; then
  curl -fLsS --retry 2 https://dl.google.com/android/repository/sys-img/android/x86-24_r08.zip -o android.zip
  echo 'c1cae7634b0216c0b5990f2c144eb8ca948e3511  android.zip' | sha1sum -c
  unzip -oq android.zip -d "$(dirname "$image")"
  rm android.zip
  for path in "$image"/{system,userdata}.img; do
   cp --sparse=always --reflink=never "$path" "$path.sparse"
   cmp "$path" "$path.sparse"
   mv "$path.sparse" "$path"
  done
 fi
) & guest=$!
wait "$guest"; wait "$host"
test -e "$avd/userdata-qemu.img" || cp --sparse=always "$image/userdata.img" "$avd/userdata-qemu.img"
ln -sfn "$(dirname "$adb")" runtime/platform-tools
printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-24\n' "$avd" > avd/fixture.ini
cat > "$avd/config.ini" <<'CFG'
AvdId=fixture
abi.type=x86
hw.cpu.arch=x86
hw.cpu.ncore=2
hw.device.name=tablet
hw.ramSize=1280
hw.lcd.width=1200
hw.lcd.height=1920
hw.lcd.density=240
disk.dataPartition.size=768M
image.sysdir.1=system-images/android-24/default/x86/
tag.id=default
PlayStore.enabled=false
showDeviceFrame=no
hw.keyboard=yes
CFG
export ADB_SERVER_PORT="$ANDROID_ADB_SERVER_PORT"
"$adb" start-server
runtime/emulator/emulator -avd fixture -port 5558 -no-window -no-audio -no-snapshot -no-boot-anim -no-metrics -partition-size 768 -gpu swiftshader_indirect -accel off >emulator.log 2>&1 &
emulator_pid=$!
trap 'kill "$emulator_pid" 2>/dev/null || true; "$adb" kill-server 2>/dev/null || true' EXIT
rm -f boot matched
for ((i=0;i<170;i++)); do
 kill -0 "$emulator_pid"
 if [[ $(timeout 4 "$adb" shell getprop sys.boot_completed 2>/dev/null || true) == 1* ]]; then touch boot; break; fi
 sleep 2
done
test -f boot
timeout 15 "$adb" shell svc power stayon true || true
pkg=it.pryder.explodearena.visualfixture
for ((n=1;n<=4;n++)); do
 while ! test -f request; do
  test ! -f halt || exit
  sleep 2
 done
 rm -f request
 if timeout 15 "$adb" shell pm path "$pkg" | grep -q '^package:'; then timeout 60 "$adb" uninstall "$pkg"; fi
 timeout 120 "$adb" install proof.apk
 ok=true
 for art in stock candidate; do
  mkdir -p "$art"
  timeout 225 "$adb" shell am instrument -w -e scene "$scene" -e art "$art" "$pkg/it.pryder.explodearena.Stage01VisualRun" >"$art-$n.log" || true
  if ! grep -Fq "$marker" "$art-$n.log"; then
   timeout 20 "$adb" logcat -d -t 250 >"$art-$n-debug.log" || true
   ok=false; break
  fi
  for frame in "$@"; do
   path="$art/$frame.png"
   timeout 35 "$adb" exec-out run-as "$pkg" cat "files/$frame.png" > "$path"
   test "$(od -An -tx1 -N8 "$path" | tr -d '[:space:]')" = '89504e470d0a1a0a'
  done
 done
 if $ok && cmp <(grep -F "$marker" "stock-$n.log") <(grep -F "$marker" "candidate-$n.log"); then
  touch matched
  exit
 fi
 touch "failed-$n"
done
exit 1
