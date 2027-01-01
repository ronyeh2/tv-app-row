# Handoff

What you need to know to change, test and release App Row. How to use it is in the [README](../README.md).

## The code

Plain Java in `app/src/main/java/io/github/ronyeh2/approw`, no libraries.

| File | What it does |
| --- | --- |
| `MainActivity` | The app's screen: pick apps, order them, rename the row, turn the recent row on or off |
| `OpenActivity` | Started by a tile. Opens the app behind it and closes at once |
| `Apps` | Lists the apps that can be opened, one entry per app, and finds an app's start screen |
| `Row` | The two lists, `PICKED` and `RECENT`, saved in the app's preferences |
| `Channel` | Writes a list to the home screen as a channel with one programme per app |
| `Tiles` | Draws the tile pictures: the app's TV banner, or its icon and name |
| `TileProvider` | Hands the pictures to the home screen |
| `Recent` | Turns Android's usage history into the recent list |
| `RecentService` | Calls `Recent` every 3 seconds while the screen is on |
| `StartReceiver` | Starts the service after a reboot or an update, and follows the TV's language |
| `Language`, `AppRow` | Redo names and pictures when the language changes |
| `RemovedReceiver` | Drops an app when its tile is removed on the home screen |

Texts are in `res/values` (English) and `res/values-iw` (Hebrew). Add every new text to both.

## What happens when

- **Adding an app:** `MainActivity` saves the list, then `Channel.sync` updates the home screen.
- **Pressing a tile:** the home screen starts `OpenActivity` with the package name. It only opens apps that are in one of the rows.
- **After a reboot:** the rows are still there, because Android keeps them. `StartReceiver` starts the service if the recent row is on.
- **Opened apps do not depend on App Row.** Android starts them, and they keep running if App Row stops.

## Things that are easy to break

- **The home screen ignores a new name on an existing tile.** Use `Channel.replace`, which makes new tiles, when names change.
- **Android can announce a new language before the app has it.** That is why `Language.follow` is called from two places.
- **Apps on an external drive can be missing for a while after a reboot.** Never drop an app from a list because it is not installed now.
- **An app can have several start screens**, for phone and TV or for extra functions. `Apps` prefers TV, then the one listed first in the app's manifest.
- **Picking an app can be refused by Android** (`SecurityException`). `OpenActivity` shows a message.
- **The Kotlin plugin adds 2 MB of unused code.** `android.builtInKotlin=false` in `gradle.properties` keeps it out.
- **The TV keyboard clears a text selection**, so the rename box starts empty.

## Security

- The app has no internet permission. The recent list stays on the TV.
- Only callers that can read the home screen's rows get tile pictures. Otherwise any app could find out which apps were opened.
- `OpenActivity`, `TileProvider` and `RemovedReceiver` are open to other apps because the home screen needs them. Everything else is closed.
- The service and the usage history are only used if the user turns the recent row on and allows usage access.

## Build and release

Needs JDK 17 and the Android SDK (platform 36).

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `./build.sh`
3. Run the tests below.
4. Commit, tag `v<versionName>`, push, and attach `app-release.apk` to a GitHub release.

**Signing:** the APK is signed with the build machine's Android debug key, `~/.android/debug.keystore`. Keep a copy of that file. Android only
installs an update that has the same key. With another key, App Row has to be uninstalled first, and the rows set up again.

## Test

```
./build.sh
test/emulator.sh        # starts an Android TV emulator without a window
test/run.py             # all checks, about 4 minutes
test/run.py recent      # one group: rows, launch, recent, reboot or language
test/emulator.sh stop   # stops and deletes it
```

The emulator image is installed once with `sdkmanager 'system-images;android-34;android-tv;arm64-v8a'` (Apple silicon). It has the same
kind of home screen as the NVIDIA Shield. The test reinstalls the app, so it only runs on the emulator.

It checks: adding and moving apps, both rows on the home screen, opening and resuming an app, an app that is not available, App Row being stopped
while an app runs, the order of recent apps, starting after a reboot, Hebrew and English, and crashes.

Check by hand when you change these parts:

- Removing a tile on the home screen: hold OK on it and choose **Remove**. It should also leave the list in App Row.
- `TileProvider`: an app without TV permissions must get a `SecurityException` when it opens a tile picture.
- Removing an app in App Row, and renaming the row.

On a TV, install with `adb install -r`, which keeps the rows. Look at problems with `adb logcat -s AppRow AndroidRuntime`.

## Known limits

- The Google TV home screen does not show rows from apps like this one.
- Android has no event for "an app was opened", so the recent row can be a few seconds late.
- After App Row is force-stopped by hand, the home screen misses the next change of its rows. It is right again after the change that follows.
  Updates and reboots do not cause this.
- Pictures are taken when an app joins a row or the language changes, so an app's new icon does not show up by itself.
- A power cut can leave the clock behind until the network corrects it. The recent row is written to cope with that, but it is not tested.
