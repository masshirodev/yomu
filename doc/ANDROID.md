# The phone app

yomu for Android: it reads the dialogue off a game's screen and shows words over
it. The project is `android/`; what it sends goes to `/api/phone`
([`PHONE-API.md`](PHONE-API.md)). The drawing it is built from is
`doc/handoffs/PHONE-OVERLAY-2.zip`, round 2 winning where the rounds disagree.

**So far** the app installs, opens and says it can't read yet. Its board is
`yomu`, the cards labelled `Phone`.

## Two modules

| Module | What                                                                |
| ------ | ------------------------------------------------------------------- |
| `core` | Plain Kotlin, no Android in it: every decision the app makes        |
| `app`  | What needs a phone: the service, the windows, the pictures, storage |

A rule that can be stated without Android goes in `core`, where it is tested in
milliseconds and held at 95%. `app` calls it and draws the result. Views are the
platform's own, with no AndroidX: most of what yomu draws is small windows from
an accessibility service, not screens.

It needs Android 14 (`minSdk` 34), whose `takeScreenshotOfWindow` leaves yomu's
own drawing out of the picture.

## Building and testing

```sh
cd android
./gradlew check            # core's tests and floor, Android lint
./gradlew assembleDebug    # app/build/outputs/apk/debug/app-debug.apk
```

`gradle.properties` turns the daemons off, so nothing is left running. It needs
JDK 17 or newer and an SDK at `ANDROID_HOME` or in `local.properties`.

### Tests

`core` has a floor of **95%** for lines, branches and methods, checked by
`./gradlew check`. It is raised, never lowered. `app` has lint, with every
warning an error, and no floor: what it does is seen on the emulator or the
phone. CI runs `check` and a debug build on every push (`android` in
`.github/workflows/ci.yml`).

**The repository is public:** no game's picture or text in it, tests included.

## Installing

```sh
scripts/android-install.sh              # the release build, versioned with today's date
scripts/android-install.sh 2027.01.05.2 # a second one the same day
scripts/android-install.sh --debug      # beside the real one, as dev.masshiro.yomu.debug
```

It builds this checkout, copies the file to the phone with `ssh termux`
(`YOMU_PHONE_SSH` names another), and installs it through Shizuku, which has to
be running. Opening the file on the phone doesn't work: Play Protect refuses an
app from outside the store that asks for accessibility.

The version is a date, `YYYY.MM.DD` or `YYYY.MM.DD.N`, and becomes the number
Android compares, so an older one doesn't install over a newer one.

## The release key

Android installs an update only over an app signed with the same key. **Without
this key, an update means uninstalling first, which deletes what the app holds.**

It is `~/.config/yomu/yomu-android.jks` on the workstation, with its password in
`~/.config/yomu/android.env`, neither of them ever in the repository. Keep a copy
of both somewhere else, such as a password manager. The variables:

```sh
YOMU_ANDROID_KEYSTORE=/path/to/yomu-android.jks
YOMU_ANDROID_KEYSTORE_PASSWORD=…
YOMU_ANDROID_KEY_ALIAS=yomu
```

Without them Gradle builds the release unsigned, and the script refuses to go on.

## Reaching yomu

The app uses yomu's tailnet address over plain `http`, which the tailnet already
encrypts. Android can't allow `http` for a range of addresses, so the app allows
it everywhere and `YomuAddress` in `core` holds the line: `http` only to this
device, a home network or a tailnet, and `https` to anything else.
