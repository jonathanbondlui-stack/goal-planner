#!/bin/sh
# the signed app is the one people get, so open it once before it is published
mkdir -p shots
adb shell settings put global hide_error_dialogs 1
# people update by installing over the top, so start from the version they have now
curl -sfL -o old.apk https://github.com/jonathanbondlui-stack/goal-planner/releases/latest/download/goal-planner.apk || exit 1
adb install old.apk || exit 1
adb shell dumpsys package app.goalplanner | grep versionCode
adb install -r ../release/goal-planner.apk || exit 1
adb shell dumpsys package app.goalplanner | grep versionCode
adb shell input keyevent HOME; sleep 25
adb logcat -c
adb shell am start -W -n app.goalplanner/.MainActivity; sleep 30
adb exec-out screencap -p > shots/release.png
adb logcat -b crash -d | tail -40 > shots/log.txt
adb shell uiautomator dump /sdcard/w.xml >/dev/null && adb shell cat /sdcard/w.xml | grep -q "What do you want from" && adb shell pidof app.goalplanner
