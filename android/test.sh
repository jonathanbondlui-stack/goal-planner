#!/bin/sh
# installs the app on the running emulator, uses it like a person would and keeps screenshots
adb install -r app/build/outputs/apk/debug/app-debug.apk && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell cmd uimode night yes
# the simulated home screen is slow to start; let it settle and keep its 'not responding' box out of the way
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent HOME; sleep 30
adb shell am instrument -w app.goalplanner.test/androidx.test.runner.AndroidJUnitRunner | tee result.txt
adb pull /sdcard/Android/data/app.goalplanner/files shots
adb logcat -d -s AndroidRuntime:E chromium:E | tail -40 > shots/log.txt
grep -q "^OK (" result.txt
