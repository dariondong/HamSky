#!/usr/bin/env bash
# Runs inside reactivecircus/android-emulator-runner. Installs the release APK,
# launches HamSky, exercises the four tabs and AI settings, and captures real
# screenshots plus a little runtime evidence (alarms / crash buffer).
set -uxo pipefail

mkdir -p screens
adb wait-for-device
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true

APK="$(ls dist/*.apk 2>/dev/null | head -n1 || true)"
if [ -z "${APK}" ]; then
  echo "no APK in dist/" >&2
  exit 1
fi
echo "Installing ${APK}"
adb install -r "${APK}"
adb shell pm grant dev.dariondong.hamsky android.permission.POST_NOTIFICATIONS || true
adb shell cmd appops set dev.dariondong.hamsky SCHEDULE_EXACT_ALARM allow || true

tab_tap() {
  local label="$1"
  if tap_by_text "${label}"; then
    return 0
  fi
  local w h index="$2"
  read -r w h < <(adb shell wm size | tr -d '\r' | sed -n 's/.*Physical size: \([0-9]*\)x\([0-9]*\).*/\1 \2/p')
  w="${w:-1080}"; h="${h:-2400}"
  adb shell input tap $((w * index / 8)) $((h - 130))
}

dismiss_anr() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 0
  adb pull /sdcard/ui.xml /tmp/ui-anr.xml >/dev/null 2>&1 || return 0
  if grep -qE "isn't responding|is not responding|not responding" /tmp/ui-anr.xml; then
    local coords
    coords="$(python3 tools/emulator_tap.py /tmp/ui-anr.xml "Wait" any 2>/dev/null || true)"
    if [ -n "${coords}" ]; then
      echo "Dismissing system ANR dialog"
      adb shell input tap ${coords}
      sleep 1
    fi
  fi
}

tap_by_text() {
  dismiss_anr
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 1
  adb pull /sdcard/ui.xml /tmp/ui-tap.xml >/dev/null 2>&1 || return 1
  local coords
  coords="$(python3 tools/emulator_tap.py /tmp/ui-tap.xml "$1" "${2:-any}" 2>/dev/null)" || return 1
  echo "Tap '$1' -> ${coords}"
  adb shell input tap ${coords}
}

shot() {
  adb exec-out screencap -p > "screens/$1"
}

capture_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 \
    && adb pull /sdcard/ui.xml "$1" >/dev/null 2>&1 || true
}

adb shell am start -W -n dev.dariondong.hamsky/.MainActivity
sleep 10
dismiss_anr
adb shell am start -W -n dev.dariondong.hamsky/.MainActivity >/dev/null 2>&1 || true
sleep 6
dismiss_anr
sleep 2

# Follow the three active satellites so the local alarm scheduled is exercised.
if tap_by_text "关注 3 颗活跃卫星"; then
  sleep 5
  dismiss_anr
else
  echo "follow-popular button not found"
fi

shot 01-home.png
capture_ui screens/ui-home.xml

# Search / catalog page.
if tap_by_text "搜索卫星、频率、NORAD"; then
  sleep 4
  shot 02-catalog.png
  capture_ui screens/ui-catalog.xml
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi

# Bottom tabs.
tab_tap "过境" 3
sleep 4
shot 03-passes.png
capture_ui screens/ui-passes.xml

tab_tap "动态" 5
sleep 4
shot 04-feed.png
capture_ui screens/ui-feed.xml

# Open the AI configuration dialog (Feed -> 配置 AI).
if tap_by_text "配置 AI"; then
  sleep 3
  shot 05-ai-config.png
  capture_ui screens/ui-ai-config.xml
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi

tab_tap "我的" 7
sleep 4
shot 06-me.png
capture_ui screens/ui-me.xml

# Runtime evidence.
adb shell dumpsys alarm > screens/alarms.txt 2>&1 || true
grep -i "hamsky" screens/alarms.txt | head -20 || true
adb shell dumpsys activity activities > screens/activity.txt 2>&1 || true
grep -E "mResumedActivity|topResumedActivity" screens/activity.txt | tail -5 || true
adb shell pidof dev.dariondong.hamsky > screens/pid.txt 2>&1 || true
adb logcat -d -b crash > screens/crash-log.txt 2>&1 || true
if grep -q "Process: dev.dariondong.hamsky" screens/crash-log.txt; then
  echo "HamSky crashed during smoke test" >&2
  exit 1
fi
adb logcat -d -t 400 > screens/logcat-tail.txt 2>&1 || true

echo "Smoke test complete."
