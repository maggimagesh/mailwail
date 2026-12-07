#!/usr/bin/env bash
# Runs MailWail's emulator tests on a booted Android emulator (CI: Android 15).
#
#  1. Installs MailWail, its tests and the fake Gmail app (tests only).
#  2. Checks the setup screen while nothing is switched on yet.
#  3. Switches on what a user would on the setup screen, the way adb can.
#  4. Runs the alarm tests: ring, stop, snooze, volume button, silent, DND.
#  5. Snoozes an alarm, restarts the emulator and checks the snooze survived.
#
# am instrument is not used through Gradle's connectedAndroidTest, because that
# uninstalls the app at the end and the restart test needs it to stay.
set -uo pipefail

APP=app/build/outputs/apk/debug/app-debug.apk
TESTS=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
GMAIL=fakegmail/build/outputs/apk/debug/fakegmail-debug.apk
RUNNER=app.mailwail.test/androidx.test.runner.AndroidJUnitRunner
OUT=emulator-results
mkdir -p "$OUT"
FAILED=()

step() { echo; echo "=== $* ==="; }

wait_for_boot() {
  adb wait-for-device
  for _ in $(seq 1 120); do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && return 0
    sleep 2
  done
  echo "Emulator did not finish booting"; return 1
}

screen_awake() {
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard
}

run() { # name, test class (or class#method)
  local name=$1 cls=$2
  step "Tests: $name"
  adb shell am instrument -w -e class "$cls" "$RUNNER" 2>&1 | tee "$OUT/$name.txt"
  if grep -q "^OK (" "$OUT/$name.txt" && ! grep -q "FAILURES!!!\|INSTRUMENTATION_FAILED\|Process crashed" "$OUT/$name.txt"; then
    echo "PASSED: $name"
  else
    echo "::error title=Emulator tests::$name failed (see $OUT/$name.txt)"
    FAILED+=("$name")
    adb exec-out screencap -p > "$OUT/$name-screen.png" 2>/dev/null || true
  fi
}

step "Phone"
wait_for_boot
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk
adb shell settings put system screen_off_timeout 1800000
# The slow emulator can make its own launcher "not respond"; keep that dialog from covering the app.
adb shell settings put global hide_error_dialogs 1
screen_awake

step "Install"
adb install -r "$APP"
adb install -r "$TESTS"
adb install -r -g "$GMAIL"
adb logcat -c

run setup-before-switches app.mailwail.e2e.SetupBeforeGrantsTest

step "Switch on what the setup screen asks for"
adb shell pm grant app.mailwail android.permission.POST_NOTIFICATIONS
adb shell cmd notification allow_listener app.mailwail/app.mailwail.listen.MailAlertListener
adb shell appops set app.mailwail USE_FULL_SCREEN_INTENT allow
adb shell dumpsys deviceidle whitelist +app.mailwail
# Lets the tests themselves put the phone on silent and Do Not Disturb.
adb shell cmd notification allow_dnd app.mailwail
sleep 5
adb shell cmd notification list | grep -i mailwail || true
screen_awake

run setup-after-switches app.mailwail.e2e.SetupAfterGrantsTest
run alarms app.mailwail.e2e.AlarmEndToEndTest

step "Restart with a snoozed alarm"
run restart-before 'app.mailwail.e2e.RestartTest#beforeRestart'
adb reboot
sleep 10
wait_for_boot
sleep 20 # let Android deliver "boot completed" to apps
screen_awake
echo "Android's alarms for MailWail after the restart:"
adb shell dumpsys alarm | grep -A3 "app.mailwail" | head -20 | tee "$OUT/alarms-after-restart.txt"
run restart-after 'app.mailwail.e2e.RestartTest#afterRestart'

adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true

step "Summary"
if [ ${#FAILED[@]} -eq 0 ]; then
  echo "All emulator tests passed."
else
  echo "Failed: ${FAILED[*]}"
  exit 1
fi
