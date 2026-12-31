# The phone app

yomu for Android: it reads the dialogue off a game's screen and shows words over
it. The project is `android/`; what it sends goes to `/api/phone`
([`PHONE-API.md`](PHONE-API.md)). The drawing it is built from is
`doc/handoffs/PHONE-OVERLAY-2.zip`, round 2 winning where the rounds disagree.

**So far** you can connect the app to your yomu, choose games, mark a game's text
over the game, tap a word in it to see its card, and choose which of yomu's
stories the game is. What you read and look up then goes to that story's history.
Its board is `yomu`, the cards labelled `Phone`.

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

## From the screen to a line

`ReaderService` is an accessibility service. While a chosen game is in front it
takes a picture of **that game's window** every 0.4 s (Android refuses one within
0.33 s of the last), reads the marked box with ML Kit on the phone, and passes
the result on. In any other app, or with the screen off, it takes none.

| Piece        | Where  | What                                                                         |
| ------------ | ------ | ---------------------------------------------------------------------------- |
| `Eyes`       | `app`  | One picture, one `Look`. A picture whose box hasn't changed isn't read again |
| `Frame`      | `core` | Screen places to picture places and back                                     |
| `Reading`    | `core` | Characters with their places, rows in order, without the furigana            |
| `Sight`      | `core` | Tells a game that can't be read from a fade or one failed picture            |
| `LineKeeper` | `core` | Turns readings into lines, each told once                                    |
| `Settings`   | `app`  | The chosen games, and the box for each game **and screen size**              |
| `Kept`       | `app`  | The debug record, below                                                      |

**Furigana** is told by size and place: the reader reports it as a row of its
own, 0.45 to 0.58 as tall as the row under it and nearly touching it. Anything
under two thirds, right above a row, is dropped.

**A line** counts once it has been read twice. `LineKeeper` tells four things:

- `Appeared`: a new line.
- `Grew`: the same line with more after it. When the more is a new row, letters
  read before keep their first reading, because a second row makes the reader see
  the first one worse.
- `Reread`: within a quarter of the letters of the line on screen, told once for
  each reading. It is either the same line read differently or a real new line one
  letter off (はい, はいは), and the text alone can't say which.
- `Gone`: two readings in a row that aren't it. One proves nothing.

A touch on the game means the next line is a new one: `ReaderService` calls
`forget()` and drops a reading begun before the touch.

## From a line to a word

| Piece        | Where  | What                                                            |
| ------------ | ------ | --------------------------------------------------------------- |
| `Splitter`   | `core` | A line into `Word`s: dictionary form, reading, romaji           |
| `WordMap`    | `core` | Where each word stands, and which one a touch means             |
| `Study`      | `app`  | The words as places to touch, the open card, and where it goes  |
| `Card`       | `app`  | One word's card, in its three layouts, and `AllMeanings`        |
| `Dictionary` | `app`  | A meaning from the phone if yomu gave it before, else from yomu |
| `Hold`       | `app`  | Tells a tap from a hold, and draws the magnifier                |
| `Magnifier`  | `core` | Where the magnifier lies, what it shows, and which word is lit  |

**A word is the same word on the phone and on the computer**, or yomu would count
it as two. Both split with IPADIC, but through different code: kuromoji.js in the
browser, the Java kuromoji here. `tests/fixtures/words.tsv` holds both to one
answer. yomu's `src/lib/words.test.ts` writes it and the app's `WordsTest` reads
it. To add a sentence, put it in `word-lines.txt` and run the first with `-u`.

The two disagree about `―`, so `Splitter` hands the dictionary `—` instead. With
that, 5 of 12,350 lines of Aozora Bunko still come out differently, all of them
unusual words or foreign names. The dictionary adds 13 MB to the app and takes
about 30 MB of memory while a game is read.

**Where the letters stand** is not always what ML Kit says. When its boxes touch
each other, all but a run's first begin 0.3 to 0.5 of a letter too far right. That
was every row but one in the first real game tried. `spaced` walks such a run
again in even steps, which leaves at most about a sixth of a letter. To see it on
a game's own picture, give the picture to `scripts/android-emulator.sh`.

**Which word a touch means:** a word reaches 10 dp above and below its letters,
and to halfway where another row is nearer. Punctuation belongs to the words
beside it. A one-letter particle gives a quarter of itself to a longer
neighbour. Each row is a window of its own, so a touch in no word is the game's.

**Where the card goes:** the widest empty space around the game (`Room`), looked
for once for each new line so the card opens at once. Without one, a strip just
above the text and the speaker's name. It stays there from word to word, and its
size doesn't follow the word's, so ‹ and › don't move under a finger.

**Hold, slide, let go** is for words too small to hit. After 300 ms the row under
the finger is shown enlarged above the text; sliding goes from word to word, and
letting go opens the card of the one that is lit. Letting go away from the text
leaves everything as it was.

- **300 ms, unless the phone's own touch-and-hold delay is over 500.** Phones come
  set to 400 or 500, so only a higher one was somebody's choice.
- **The picture is the reading loop's next one**, asked for when the finger comes
  down (`Eyes.keepNext`). Android refuses two pictures within 333 ms and the loop
  takes one every 400, so a picture of its own would come late.
- **A finger that moves more than 8 dp first is no longer a tap.** Where it rests
  next counts as a hold.
- **The row takes the touches, not its words**, so a finger can go from one word
  to another, and to another row's window, and still be one touch. The words keep
  their clicks for screen readers. With one on, there is no magnifier.
- **Text at the top of the screen** has the magnifier under it, beside the finger.

**What is asked of yomu:** `define`, with the word that was tapped, its
dictionary form and its reading. A meaning found is kept in `meanings.db`. That
there is none isn't, because yomu's dictionary can be updated.

**Characters' names are kept whole** (`withNames`), once the game has a story. The
list is asked for each time the game comes to the front, kept on the phone, and
used from the next line on. Both sides are held to `tests/fixtures/names.tsv`,
as with the words.

## From the phone to yomu

| Piece           | Where  | What                                                         |
| --------------- | ------ | ------------------------------------------------------------ |
| `Journal`       | `core` | Which readings are one line, and how long each line was read |
| `Outbox`        | `app`  | Keeps lines and lookups in `outbox.db` until yomu has them   |
| `YomuClient`    | `core` | Sends them, and says whether to try again                    |
| `StoryActivity` | `app`  | Which story a game is                                        |

**A line is sent when it is over**, whole: when the next one settles, or when its
game is left. Its time is when it settled on the screen. If the reader comes back
to the same line, it goes on, and is sent again under the same id with its longer
time ([`PHONE-API.md`](PHONE-API.md), "Sending twice").

**Which readings are one line.** What `LineKeeper` can't tell is settled here, and
a line too many is a smaller loss than a missing one:

- `Grew` is the same line.
- `Reread` is the same line from eight letters up, or when only marks differ. In a
  shorter one, one letter can make another line (はい, はいは), so it is a new one.
- After a touch, a pause or a time away, the same words are the old line if
  nothing else was read in between. Otherwise they are a new one.

**Reading time** runs until the next line settles, as on the computer. It stands
still while yomu is paused, a box is being marked, the screen is off or another
app is in front.

**A lookup** is a word whose card was opened by a tap or by letting go of the
magnifier. A word reached with ‹ or › counts once its card has been open for a
second: the ones passed on the way were not looked up.

**What isn't sent waits**, in the order it was read. After a failure `Outbox` tries
again in a minute, then in twice as long each time up to half an hour, and at once
when a game comes to the front or yomu is connected. It never wakes the phone. A
game without a story keeps its lines on the phone, and choosing one sends them.

**One app can open many games** (GameHub Lite does), and yomu can't see which one
is running. The player says so again when they start another; the menu names the
story that is set.

**The token** is sealed with a key in Android's keystore (`Secret`), and the app
never shows it again.

## Over the game

Everything drawn over a game belongs to one `Overlay`, made when the game comes to
the front and closed when it leaves or the screen changes shape. `Layer` gives
each thing **a window of its own size**, so a touch anywhere else reaches the
game. Places are screen pixels throughout, the same as in the pictures.

| Piece                | Where  | What                                                             |
| -------------------- | ------ | ---------------------------------------------------------------- |
| `Tab`, `TabMoving`   | `app`  | The mark at the edge: hides, brings back, or opens the menu      |
| `Mover`              | `app`  | Moves the open panel, by its small bar, itself, or buttons       |
| `OwnPlace`, `gripBy` | `core` | Where the player put the panels, and where the bar is touched    |
| `Marks`              | `app`  | Outlines, labels and the finger, drawn on the game               |
| `TabPlace`           | `core` | Where it may rest: at an edge, off the game's text               |
| `Room`               | `core` | The empty space around a game, told from the picture alone       |
| `stripBy`            | `core` | Where a panel goes when there is none                            |
| `Marking`, `BoxView` | `app`  | Marking the text, over the whole screen                          |
| `BoxEditor`          | `core` | Which handle a finger takes, and where the box may go            |
| `Panel`, `Flow`      | `app`  | A dark panel with words and buttons, wrapping on a narrow screen |

- **Touches on the game** are heard, not caught, through
  `FLAG_WATCH_OUTSIDE_TOUCH`. Android says only that there was one, at 0, 0. A
  window whose view is `INVISIBLE` hears nothing.
- **The back gesture** starts at the same edge as the tab. The tab claims its own
  48 dp of it with `systemGestureExclusionRects`. **Not yet proved on a phone:** no
  emulator tried has a working back swipe, so the test for it is skipped there.
- **One press on the tab** puts away what is open, one more brings it back, and
  with neither it opens the menu. Holding it always opens the menu. What is put
  away stays through new lines until another word is opened or the game is left.
  Brought back after its line, a card says so and which line it is of, stays until
  the game is touched, and files its lookups under that line (`KeptLine`).
- **The player's own place** comes before the automatic ones. There is one for all
  panels, kept for each game and shape of screen, as distances from the nearest
  edges, so a larger panel grows towards the middle. The card keeps the form it
  had when it was moved. Letting go within 28 dp of the automatic place forgets it.
- **A panel over the game's text** is warned about and allowed.
- **Reading time stands still** while something of yomu's is moved.
- **The small bar's touch area** is a window above the panel, cut short where a row
  of the game's text is: words come first. All meanings scrolls, so that list is
  moved by its bar only.
- **`Room`** looks for dark, plain squares joined to the screen's edge. A
  gamepad's faint buttons aren't plain, so no panel lands on them. The largest
  piece that isn't empty is the game's own picture.
- **Marking takes every touch**, over a picture of the game standing still.
- **A new shape of screen** (folded, turned): the box marked on another shape is
  put in the same part of the game's picture, and once text can be read there
  yomu asks if it fits.
- **A game with no box** shows the dot on the tab. Marking doesn't open by itself,
  because a game starts on a title screen with nothing to mark.
- **Three ways to stop:** _Pause_ keeps the tab and lasts until resumed. _Leave_
  unticks this game. _Close_ (`Settings.closed`) takes yomu out of every game
  until its own app is opened, and forgets nothing. The accessibility service
  stays on but takes no picture; turning it off as well would mean a trip to
  Android's settings each time.

**What leaves the phone:** no picture, ever. ML Kit also reports statistics about
each reading to Google; the manifest takes out the parts that send them, so its
`Transport backend 'cct' is not registered` in the log is expected.

**Looking into a misread:** `Settings.keepsReadings`, off by default, keeps each
changed reading with its places and its picture in
`Android/data/dev.masshiro.yomu/files/readings`. Nothing deletes them but you.
Without it the log says only that a line came, never its text.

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
warning an error, and no floor: what it does is tested on an emulator. CI runs `check` and a debug build on every push (`android` in
`.github/workflows/ci.yml`).

```sh
scripts/android-emulator.sh                  # the real service over a drawn game
scripts/android-emulator.sh picture.png      # what the reader sees in a picture
```

They need an emulator with Android 14 or newer already running, and CI doesn't
run them: run the first after changing anything in `app` that reads or draws. It
leaves pictures of the marking screens and the cards in the emulator's `Download`, to look at. They refuse
a real phone, whose accessibility services they would switch.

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
