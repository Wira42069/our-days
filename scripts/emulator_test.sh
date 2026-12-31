#!/usr/bin/env bash
# Installs the app on an emulator, walks through it like a person would, and photographs each screen.
set -uo pipefail
mkdir -p screens
REL=app.ourdays.memories
DBG=$REL.debug
failed=0
part=${1:?walkthrough, editions-a, editions-b, editions-c or editions-d}
shot() { adb exec-out screencap -p > "screens/$1.png"; echo "shot $1"; }
dump() { adb exec-out uiautomator dump /dev/tty 2>/dev/null; }
# tap "text": presses the first thing whose text or description matches.
tap() {
  for _ in 1 2 3 4 5 6; do
    at=$(dump | python3 -c '
import re,sys
want=sys.argv[1]
page=sys.stdin.read()
# The emulator launcher sometimes freezes and covers the app. Our own app freezing must still fail.
if re.search(r"isn(&apos;|&#39;|.)t responding",page) and "Our Days isn" not in page: want="Wait"
for n in re.findall(r"<node [^>]*>", page):
    t=re.search(r" text=\"([^\"]*)\"",n); c=re.search(r"content-desc=\"([^\"]*)\"",n)
    if want in ((t and t[1]),(c and c[1])):
        a,b,x,y=map(int,re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]",n).groups()); print((a+x)//2,(b+y)//2,"blocked" if want!=sys.argv[1] else "ok"); break
' "$1")
    if [ -n "$at" ]; then
      adb shell input tap ${at% *}
      [ "${at##* }" = blocked ] && { echo "closed a launcher warning"; sleep 1; continue; }
      echo "tapped $1"; return 0
    fi
    sleep 2
  done
  echo "FAILED to find: $1"; shot "missing-${1// /_}"; failed=1; return 1
}
adb root > /dev/null; adb wait-for-device; sleep 2
adb shell mkdir -p /sdcard/Pictures/Her
adb push samples/. /sdcard/Pictures/Her/ > /dev/null
adb shell settings put global hide_error_dialogs 1  # The emulator launcher sometimes stalls.
want=$(ls samples/*.jpg | wc -l)
for _ in $(seq 20); do
  adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null 2>&1
  have=$(adb shell content query --uri content://media/external/images/media --projection _id | grep -c Row)
  [ "$have" -ge "$want" ] && break; sleep 3
done
echo "gallery holds $have of $want photos"
adb logcat -c
trap "adb logcat -d > screens/log.txt" EXIT

if [ "$part" = walkthrough ]; then
echo "== Release build, first run =="
adb install -r out/our-days.apk
adb shell am start -W -n $REL/.MainActivity
sleep 4; shot 01-welcome
tap "Allow photos"; sleep 2; shot 02-permission
tap "Allow all"; sleep 4; shot 03-albums
tap "Her" || exit 1; sleep 1; tap "Start"; sleep 3
tap "Allow"; sleep 5; shot 04-first-edition
tap "Feed"; sleep 4; shot 04b-feed
adb shell input swipe 540 1800 540 400 260; sleep 2; shot 04c-feed-scrolled
tap "Timeline"; sleep 4; shot 05-timeline
adb shell input tap 200 1000; sleep 3; shot 06-viewer
tap "Add to favourites"; sleep 1
tap "Hide"; sleep 2; shot 07-after-hide
tap "Back"; sleep 1
tap "Settings"; sleep 2; shot 08-settings
tap "Hidden"; sleep 2; shot 09-hidden; tap "Back"; sleep 2
adb shell input swipe 500 1800 500 400 300; sleep 1
adb shell input swipe 500 1800 500 400 300; sleep 1; shot 10-settings-end
tap "Add to home screen"; sleep 3; shot 11-pin
tap "Add to home screen" || tap "Add automatically"; sleep 3
adb shell input keyevent HOME; sleep 5; shot 12-home
else
echo "== Each edition, test build =="
adb install -r -g out/app-debug.apk
adb shell am start -W -n $DBG/$REL.MainActivity; sleep 4
tap "Her" || exit 1; sleep 1; tap "Start"; sleep 8
case "$part" in
  editions-a) set -- STORY SCRAPBOOK THAT_DAY THEN_NOW ;;
  editions-b) set -- GUESS SCRATCH REEL ;;
  editions-c) set -- DARKROOM POSTCARD COLOR_MATCH BRACKET ;;
  editions-d) set -- BOOTH CONSTELLATION TIME_MACHINE SPOTLIGHT ;;
esac
for e in "$@"; do
  adb shell am start -n $DBG/$REL.MainActivity --es edition $e > /dev/null; sleep 6; shot "20-$e"
  case $e in
    STORY) adb shell input tap 900 1200; sleep 2; shot 21-STORY-next; sleep 4; shot 22-STORY-later ;;
    SCRAPBOOK) adb shell input swipe 280 700 700 1300 500; sleep 1; shot 21-SCRAPBOOK-moved ;;
    THEN_NOW) adb shell input swipe 540 1200 200 1200 400; sleep 1; shot 21-THEN_NOW-dragged ;;
    GUESS) adb shell input tap 280 1930; sleep 2; shot 21-GUESS-answered ;;
    SCRATCH)
      for y in 600 720; do adb shell input swipe 120 $y 960 $y 300; done; shot 21-SCRATCH-part
      for y in 850 980 1110 1240 1370 1500 1630; do adb shell input swipe 120 $y 960 $y 300; done; sleep 2; shot 22-SCRATCH-open ;;
    REEL) sleep 4; shot 21-REEL-later ;;
    DARKROOM) tap "Reveal"; sleep 2; shot 21-DARKROOM-developed ;;
    POSTCARD) tap "Flip postcard"; sleep 2; shot 21-POSTCARD-back ;;
    BRACKET) adb shell input tap 540 850; sleep 1; shot 21-BRACKET-picked ;;
    CONSTELLATION) tap "Trace story"; sleep 2; shot 21-CONSTELLATION-comet ;;
    TIME_MACHINE) tap "Spin"; sleep 2; shot 21-TIME_MACHINE-spun ;;
    SPOTLIGHT) tap "Illuminate"; sleep 2; shot 21-SPOTLIGHT-lit ;;
  esac
done
fi

if [ "$part" = editions-b ]; then
echo "== Widget styles =="
adb shell am start -n $DBG/$REL.MainActivity --es widgets all > /dev/null; sleep 15
adb pull /sdcard/Android/data/$DBG/files/. screens/ > /dev/null
[ "$(ls screens/widget-*.png | wc -l)" = 12 ] || { echo "Some widget styles were not drawn"; failed=1; }

echo "== Notification =="
adb shell input keyevent HOME; sleep 2
adb shell am broadcast -n $DBG/$REL.daily.DailyReceiver -a $REL.RING; sleep 5
adb shell cmd statusbar expand-notifications; sleep 3; shot 30-notification
adb shell dumpsys notification --noredact | grep -q "pkg=$DBG" || { echo "No notification was posted"; failed=1; }
adb shell cmd statusbar collapse
fi

adb logcat -d > screens/log.txt
if grep -E "FATAL EXCEPTION|ANR in app.ourdays" -A 25 screens/log.txt; then echo "The app crashed"; failed=1; fi
exit $failed
