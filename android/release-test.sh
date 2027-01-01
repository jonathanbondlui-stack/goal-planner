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
for try in 1 2 3; do
  adb logcat -c
  adb shell am start -W -n app.goalplanner/.MainActivity; sleep 30
  adb exec-out screencap -p > shots/release.png
  adb logcat -b crash -d | tail -40 > shots/log.txt
  adb logcat -d | grep -E "Killing.*app.goalplanner|Process app.goalplanner.*died" | tee -a shots/log.txt
  # a page only starts describing itself once something asks, so the first read can come back without its text
  for read in 1 2 3 4; do
    adb shell rm -f /sdcard/w.xml; adb shell uiautomator dump /sdcard/w.xml >/dev/null
    adb shell cat /sdcard/w.xml | grep -q "What do you want from" && adb shell pidof app.goalplanner && exit 0
    echo "text not on screen at read $read"; sleep 3
  done
  # Android closes apps using Google Play services when it updates itself: only that is worth a retry (see test.sh)
  grep "Killing.*app.goalplanner" shots/log.txt | grep -q "dying proc com.google.android.gms" || exit 1
  echo "Google Play services restarted during try $try"; sleep 20
done
exit 1
