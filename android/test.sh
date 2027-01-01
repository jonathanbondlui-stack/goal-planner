#!/bin/sh
# installs the app on the running emulator, uses it like a person would and keeps screenshots
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell cmd uimode night yes
# the simulated home screen is slow to start; let it settle and keep its 'not responding' box out of the way
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent HOME; sleep 30
for try in 1 2 3; do
  adb logcat -c
  adb shell am instrument -w app.goalplanner.test/androidx.test.runner.AndroidJUnitRunner | tee result.txt
  # a new simulated phone updates Google Play services, and Android then closes every app using it: only that is worth a retry
  adb logcat -d | grep "Killing.*app.goalplanner" | grep -q "dying proc com.google.android.gms" || break
  echo "Google Play services restarted during try $try"; adb shell pm clear app.goalplanner; sleep 20
done
adb pull /sdcard/Android/data/app.goalplanner/files/. shots/
adb logcat -b crash -d | tail -60 > shots/log.txt
adb logcat -d | grep -iE "goalplanner|lowmemory|chromium|Zygote.*exit|DEBUG" | tail -80 > shots/more.txt
grep -q "^OK (" result.txt
