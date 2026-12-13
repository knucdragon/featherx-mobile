#!/usr/bin/env bash
# 에뮬레이터 자동 시험: 기본 감시 → 정밀 감시(DUMP) → 가짜 앱(뒤에서 1초마다 GPS) 감시·이유 풀이 → 화면 캡처
# → 무선 디버깅 페어링 실제 시험(가능하면) → 무작위 터치. 결과 줄은 "T …"
API="$1"
OUT=ci/out
mkdir -p "$OUT"
set -x

adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 1; done'
adb shell settings put global package_verifier_enable 0 || true
# 배포 때처럼 다시 서명한 파일로 시험 (ci/sign.py가 실제 폰에서 설치되는지 확인)
keytool -genkeypair -keystore /tmp/t.p12 -storetype PKCS12 -storepass testpass -keypass testpass -alias t -keyalg RSA -keysize 3072 -validity 100 -dname "CN=test" > /dev/null 2>&1
printf testpass > /tmp/t.pass
python3 -c "import cryptography" 2>/dev/null || pip install -q --user --break-system-packages cryptography > /dev/null 2>&1 || pip install -q --user cryptography > /dev/null 2>&1 || true
python3 ci/sign.py out/feather-battery.apk /tmp/fb-signed.apk /tmp/t.p12 /tmp/t.pass > "$OUT/sign.txt" 2>&1 && cp /tmp/fb-signed.apk out/feather-battery.apk
adb install -r out/feather-battery.apk 2>&1 | tee -a "$OUT/sign.txt"
adb install -r -g out/probe.apk
APP=com.feather.battery
PROBE=com.feather.probe
adb shell getprop ro.build.version.release > "$OUT/android_version.txt"
SIZE=$(adb shell wm size | tail -n1 | awk '{print $3}' | tr -d '\r')
W=${SIZE%x*}; H=${SIZE#*x}

send() { adb shell am broadcast -n $APP/.TestReceiver "$@" > /dev/null; }
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$OUT/$1.png" > /dev/null; }
down() { adb shell input swipe $((W/2)) $((H*8/10)) $((W/2)) $((H*2/10)) 400; sleep 2; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 2; }
waitfor() { for i in $(seq 1 ${2:-60}); do adb logcat -d -s FeatherBattery:I | grep -q "T $1" && return 0; sleep 1; done; echo "timeout $1"; }
open() { adb shell am start -n $APP/.ui.MainActivity --es open "$1" > /dev/null; sleep "${2:-8}"; }
feed() { for i in $(seq 1 "$1"); do adb emu geo fix 128.6$((i%10)) 35.87$((i%7)) > /dev/null; sleep 2; done; }

adb logcat -c
adb shell cmd location set-location-enabled true || true

# 1) 처음 실행 (권한 없음)
adb shell am start -n $APP/.ui.MainActivity
sleep 6
shot 01_first
open setup 6
shot 02_setup
down
shot 03_setup_down
back
back

# 2) 기본 감시: 사용 정보 접근 + 알림 (사람이 설정에서 켜는 것과 같음)
adb shell appops set $APP GET_USAGE_STATS allow
adb shell pm grant $APP android.permission.POST_NOTIFICATIONS
send --es cmd perm
waitfor "perm" 20

# 배터리 기록을 '충전 안 함'으로 새로 시작하고, 가짜 앱이 뒤에서 1초마다 GPS를 받게 함
adb shell dumpsys battery unplug
adb shell dumpsys batterystats --reset
adb shell am start -n $PROBE/.ProbeActivity
sleep 3
adb shell input keyevent KEYCODE_HOME
feed 40
send --es cmd tick
waitfor "tick" 60
adb shell am start -n $APP/.ui.MainActivity
sleep 8
shot 10_basic_main
down
shot 11_basic_main_down
open "app:$PROBE:loc" 8
shot 12_basic_detail
back

# 3) 정밀 감시: 페어링이 하는 것과 같은 권한을 셸로 줌 (Adb.grant와 같음)
adb shell pm grant $APP android.permission.DUMP
adb shell pm grant $APP android.permission.PACKAGE_USAGE_STATS
send --es cmd perm
waitfor "perm usage=true dump=true" 20
send --es cmd tick
waitfor "tick dump=true" 90
feed 45
send --es cmd bat --es pkg $PROBE
waitfor "bat " 90
send --es cmd loc --es pkg $PROBE
waitfor "loc " 90
send --es cmd tick
waitfor "tick dump=true" 90
send --es cmd why --es pkg $PROBE
waitfor "why bat" 90
send --es cmd meaning
waitfor "meaning" 20
for m in 10 30 60; do send --es cmd interval --ei min $m; waitfor "interval $m" 20; done
adb shell am start -n $APP/.ui.MainActivity
sleep 10
shot 20_main
down
shot 21_main_down
down
shot 22_main_down2
open "app:$PROBE:loc" 12
shot 23_detail_loc
down
shot 24_detail_loc_down
down
shot 25_detail_loc_down2
back
open "app:$PROBE:bat" 12
shot 26_detail_bat
back
open "app:com.google.android.gms:loc" 12
shot 27_detail_gms
back

# 4) 통계·정리 (7일치 기록을 채운 뒤)
send --es cmd demo --es pkg $PROBE
waitfor "demo" 60
send --es cmd stats
waitfor "stats" 20
send --es cmd advice
waitfor "advice" 60
open stats 8
shot 30_stats_day
down
shot 31_stats_day_down
back
open week 8
shot 32_stats_week
down
shot 33_stats_week_down
back
open advice 10
shot 34_advice
down
shot 35_advice_down
back
adb shell am start -n $APP/.ui.MainActivity
sleep 10
shot 36_main_demo

# 5) 알림
send --es cmd alert --es pkg $PROBE
waitfor "alert" 20
adb shell cmd statusbar expand-notifications
sleep 3
shot 40_alerts
adb shell cmd statusbar collapse

# 6) 어두운 화면, 글자 크게
adb shell cmd uimode night yes
sleep 3
adb shell am start -n $APP/.ui.MainActivity
sleep 8
shot 50_dark_main
open "app:$PROBE:loc" 10
shot 51_dark_detail
back
open week 8
shot 52_dark_week
back
adb shell cmd uimode night no
sleep 2
adb shell settings put system font_scale 1.3
sleep 2
adb shell am start -n $APP/.ui.MainActivity
sleep 8
shot 53_big_main
open "app:$PROBE:loc" 10
shot 54_big_detail
back
adb shell settings put system font_scale 1.0

# 7) 무선 디버깅 페어링 실제 시험 (에뮬레이터가 지원하면): 권한을 회수하고 앱이 스스로 다시 받는지
adb shell pm revoke $APP android.permission.DUMP || true
adb shell pm revoke $APP android.permission.PACKAGE_USAGE_STATS || true
adb shell settings put global development_settings_enabled 1
adb shell svc wifi enable || true
sleep 5
send --es cmd pair
waitfor "pair started" 20
uidump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1; }
tapfind() { uidump; XY=$(python3 ci/ui.py "$OUT/ui.xml" "$1" "$2"); [ -n "$XY" ] && adb shell input tap $XY && return 0; return 1; }
adb shell am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS > /dev/null
sleep 4
for i in $(seq 1 14); do
  tapfind find "Wireless debugging" && { sleep 4; break; }
  adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
done
# 스위치 켜기 → '이 네트워크에서 항상 허용' → 허용
tapfind find "Use wireless debugging" && sleep 3
tapfind find "Always allow" && sleep 1
tapfind exact "Allow" && sleep 4
shot 60_pair_wireless
for i in $(seq 1 6); do
  tapfind find "pairing code" && { sleep 4; break; }
  adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 2
done
uidump
CODE=$(python3 ci/ui.py "$OUT/ui.xml" code)
shot 61_pair_code
echo "pair code=[$CODE]" | tee "$OUT/pair.txt"
if [ -n "$CODE" ]; then
  sleep 3
  send --es cmd pair --es code "$CODE"
  for i in $(seq 1 90); do
    adb logcat -d -s FeatherBattery:* | grep -q -E "pairing: grant|pairing failed" && break
    sleep 1
  done
  sleep 3
fi
send --es cmd pairstate
waitfor "pairstate" 20
adb logcat -d -s FeatherBattery:* | grep -i -E "pair|adb:" | tail -n 30 >> "$OUT/pair.txt"
echo "adb_wifi_enabled=$(adb shell settings get global adb_wifi_enabled)" >> "$OUT/pair.txt" 2>&1 || true
shot 62_pair_after
adb shell input keyevent KEYCODE_BACK
adb shell input keyevent KEYCODE_HOME
adb shell pm grant $APP android.permission.DUMP || true
adb shell pm grant $APP android.permission.PACKAGE_USAGE_STATS || true

# 8) 무작위 터치 1,500번
adb shell am start -n $APP/.ui.MainActivity
sleep 4
adb shell monkey -p $APP --pct-syskeys 0 --pct-appswitch 5 --throttle 150 -s 42 -v 1500 > "$OUT/monkey.txt" 2>&1 || true
tail -n 20 "$OUT/monkey.txt"
adb shell am start -n $APP/.ui.MainActivity
sleep 5
shot 70_after_monkey

adb shell dumpsys battery reset || true
adb logcat -d -s FeatherBattery:* FeatherProbe:* > "$OUT/log.txt" 2>&1
adb logcat -d -b crash > "$OUT/crash.txt" 2>&1 || true
adb logcat -d > "$OUT/logcat_full.txt" 2>&1 || true
grep -E "AndroidRuntime|FATAL" -A 25 "$OUT/logcat_full.txt" | grep -v "^--$" | head -200 > "$OUT/fatal.txt" || true
exit 0
