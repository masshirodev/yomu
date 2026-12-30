#!/bin/sh
# Builds the phone app from this checkout and installs it (doc/ANDROID.md).
#
#   scripts/android-install.sh [YYYY.MM.DD[.N]]    the release build, today's date by default
#   scripts/android-install.sh --debug             a debug build, installed beside it
#
# It goes through Termux and Shizuku, because Play Protect refuses an app that
# asks for accessibility when it is opened from the phone's own file manager.
set -eu
cd "$(dirname "$0")/.."

PHONE=${YOMU_PHONE_SSH:-termux}
KEYS=${YOMU_ANDROID_ENV:-$HOME/.config/yomu/android.env}

if [ "${1:-}" = --debug ]; then
	TASK=assembleDebug
	APK=android/app/build/outputs/apk/debug/app-debug.apk
	set --
else
	[ -r "$KEYS" ] || {
		echo "No release key settings at $KEYS (doc/ANDROID.md, \"The release key\")" >&2
		exit 1
	}
	set -a
	. "$KEYS"
	set +a
	TASK=assembleRelease
	APK=android/app/build/outputs/apk/release/app-release.apk
	set -- "-PversionName=${1:-$(date +%Y.%m.%d)}"
fi

# An older build left here must never be what gets installed.
rm -f "$APK"
(cd android && ./gradlew -q "$TASK" "$@")
[ -f "$APK" ] || {
	echo "No $APK: is the key's file where $KEYS says?" >&2
	exit 1
}

# In the phone's Download folder: the one place both Termux and Shizuku can read.
ssh "$PHONE" 'cat > ~/storage/downloads/yomu.apk' <"$APK"
SIZE=$(stat -c %s "$APK")
RESULT=$(ssh "$PHONE" "export RISH_APPLICATION_ID=com.termux
rish -c 'cat /sdcard/Download/yomu.apk | pm install -r -S $SIZE'
rm -f ~/storage/downloads/yomu.apk" </dev/null)
echo "$RESULT"
case $RESULT in *Success*) ;; *) exit 1 ;; esac
