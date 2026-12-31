#!/bin/sh
# Tests the phone app on the emulator that is running (doc/ANDROID.md, "Tests").
#
#   scripts/android-emulator.sh                  the reading service, over a drawn game
#   scripts/android-emulator.sh picture.png ...  prints what the reader sees in these pictures
#
# ANDROID_SERIAL names the device when there is more than one. Never the phone:
# the tests switch its accessibility services.
set -eu
ADB=${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb
APP=dev.masshiro.yomu.debug
HERE=$(cd "$(dirname "$0")/.." && pwd)

[ "$("$ADB" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || {
	echo "Not an emulator, or none is running" >&2
	exit 1
}

(cd "$HERE/android" && ./gradlew -q assembleDebug assembleDebugAndroidTest)
"$ADB" install -r "$HERE/android/app/build/outputs/apk/debug/app-debug.apk"
"$ADB" install -r "$HERE/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

# On a busy computer the emulator's own apps hang, and Android's "isn't responding"
# hides every app from yomu.
"$ADB" shell settings put global hide_error_dialogs 1
HUNG=$("$ADB" shell dumpsys window | sed -n 's/.*mCurrentFocus=.*Application Not Responding: \([^}]*\)}.*/\1/p' | tr -d '\r')
if [ "$HUNG" = com.android.systemui ]; then
	# Its own dialog outlives a force-stop, so press "Wait".
	"$ADB" shell uiautomator dump /sdcard/yomu-ui.xml >/dev/null
	AT=$("$ADB" shell "cat /sdcard/yomu-ui.xml; rm /sdcard/yomu-ui.xml" |
		sed -n 's/.*text="Wait"[^>]*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
	[ -z "$AT" ] || "$ADB" shell input tap $(echo "$AT" | awk '{ print int(($1 + $3) / 2), int(($2 + $4) / 2) }')
elif [ -n "$HUNG" ]; then
	"$ADB" shell am force-stop "$HUNG"
fi

# am instrument exits 0 whatever happened, so its words decide.
run() {
	OUT=$("$ADB" shell am instrument -w -e class "dev.masshiro.yomu.$1" "$APP.test/androidx.test.runner.AndroidJUnitRunner")
	echo "$OUT"
	case $OUT in *"OK ("*) ;; *) exit 1 ;; esac
}

if [ $# = 0 ]; then
	run ReaderServiceTest
	exit
fi

"$ADB" shell "run-as $APP rm -rf files/pictures; run-as $APP mkdir -p files/pictures"
for picture in "$@"; do
	"$ADB" push -q "$picture" /data/local/tmp/yomu-picture
	"$ADB" shell "chmod 644 /data/local/tmp/yomu-picture
run-as $APP cp /data/local/tmp/yomu-picture 'files/pictures/$(basename "$picture")'"
done
"$ADB" logcat -c
run ReadPictures
"$ADB" shell "run-as $APP rm -rf files/pictures; rm -f /data/local/tmp/yomu-picture"
"$ADB" logcat -d -v raw -s yomu-read
