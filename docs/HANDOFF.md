# Handoff

What you need to know to change, test and release App Row. How to use it is in the [README](../README.md).

## The code

Plain Java in `app/src/main/java/io/github/ronyeh2/approw`, no libraries.

| File | What it does |
| --- | --- |
| `MainActivity` | All rows as they look on the home screen, and the panels to change them |
| `PickActivity` | All apps, to put them in a row or to hide them from automatic rows |
| `Panel`, `Ui` | The side panel with settings, and the look of tiles and buttons |
| `Row`, `Rows` | One row with its apps and style, and the saved list of all rows |
| `Options` | Everything that is not about one row: language, tile size, hidden apps, names and pictures of apps |
| `Auto`, `AutoService` | Fill the automatic rows. The service looks every 3 seconds while the screen is on |
| `Channel` | Writes a row to the home screen as a channel with one programme per app |
| `Tiles`, `TileProvider` | Draw the tile pictures, and hand them to the home screen |
| `Apps` | Lists the apps that can be opened, and finds an app's name and start screen |
| `OpenActivity` | Started by a tile. Opens the app behind it and closes at once |
| `Language` | App Row's language, and new names and pictures when it changes |
| `Backup` | Saves and restores all rows and settings |
| `StartReceiver`, `RemovedReceiver` | Start the service after a reboot or an update, and drop an app whose tile was removed on the home screen |

Everything that changes the home screen runs on `AppRow.WORK`, one thing at a time.

Texts are in `res/values` (English) and `res/values-iw` (Hebrew). Add every new text to both.

## What happens when

- **Adding or moving an app:** the change is saved with `Rows.edit`, then `Channel.sync` updates the home screen.
- **Changing a style, name or picture:** `Channel.replace` makes new tiles.
- **Adding an option to a row:** add a field to `Row` with its JSON, a line in `MainActivity.rowOptions`, and texts in both languages.
- **Pressing a tile:** the home screen starts `OpenActivity` with the package name. It only opens apps that are in one of the rows.
- **After a reboot:** the rows are still there, because Android keeps them. `StartReceiver` starts the service if there is an automatic row.
- **Opened apps do not depend on App Row.** Android starts them, and they keep running if App Row stops.

## Things that are easy to break

- **The home screen ignores a new name on an existing tile.** Use `Channel.replace`, which makes new tiles, when names change.
- **Apps can get their texts in a new language minutes later**, as an update from the store. `Language.followUpdates` looks at updated apps.
- **The screens are drawn without the graphics chip** (`hardwareAccelerated` is off). On an NVIDIA Shield its driver would keep about 100 MB
  for as long as the service runs. Views cannot clip to an outline or have a shadow: round the pictures, and keep windows at elevation 0.
- **Android can announce a new language before the app has it.** That is why `Language.follow` is called from two places.
- **Apps on an external drive can be missing for a while after a reboot.** Never drop an app from a user's row because it is not installed now.
- **The home screen decides the height of a tile and the order of the rows.** An app only chooses the shape of its tiles.
- **The home screen shows the first row at once, and asks the user about every other one.**
- **An app can have several start screens**, for phone and TV or for extra functions. `Apps` prefers TV, then the one listed first in the app's manifest.
- **Picking an app can be refused by Android** (`SecurityException`). `OpenActivity` shows a message.
- **The Kotlin plugin adds 2 MB of unused code.** `android.builtInKotlin=false` in `gradle.properties` keeps it out.
- **The TV keyboard clears a text selection**, so text boxes start empty and show the old text as a hint.

## Security

- The app has no internet permission. The recent list stays on the TV.
- Only callers that can read the home screen's rows get tile pictures. Otherwise any app could find out which apps were opened.
- `OpenActivity`, `TileProvider` and `RemovedReceiver` are open to other apps because the home screen needs them. Everything else is closed.
- The usage history is only read if there is a recent or most used row and the user allows usage access.
- The backup is in Download, which other apps can read. It has no usage history. `Backup.restore` checks a whole file before it changes
  anything, and names that become file names must be plain.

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
test/run.py             # all checks, about 16 minutes
test/run.py style       # one group: rows, more, removed, style, names, launch, recent, backup, reboot or language
test/emulator.sh stop   # stops and deletes it
```

The emulator image is installed once with `sdkmanager 'system-images;android-34;android-tv;arm64-v8a'` (Apple silicon). It has the same
kind of home screen as the NVIDIA Shield. The test reinstalls the app, so it only runs on the emulator.

It checks: adding, moving and sorting apps, removing them on the home screen, several rows, tile shapes, names, opening and resuming an app, an app that is not available,
App Row being stopped while an app runs, recent, most used and hidden apps, backup and restore, starting after a reboot, Hebrew and
English, and crashes.

Check by hand when you change these parts:

- The newly installed row: install and uninstall an app, and change the number of apps.
- Choosing a picture for an app.
- `TileProvider`: an app without TV permissions must get a `SecurityException` when it opens a tile picture.
- An update from the version before: install the APK of the last release, add rows, then `adb install -r` the new one.

On a TV, install with `adb install -r`, which keeps the rows. Look at problems with `adb logcat -s AppRow AndroidRuntime`.

## Known limits

- The Google TV home screen does not show rows from apps like this one.
- Android has no event for "an app was opened", so the recent row can be a few seconds late.
- After App Row is force-stopped by hand, the home screen misses the next change of its rows. It is right again after the change that follows.
  Updates and reboots do not cause this.
- Without an automatic row, the service does not run. Then an app's new name or icon shows up when App Row is opened.
- Google's home screen can crash when App Row is uninstalled while its rows are on the screen. It starts again by itself.
- A power cut can leave the clock behind until the network corrects it. The recent row is written to cope with that, but it is not tested.

## Ideas

The options come from comparing LTvLauncher, Koolest, Projectivy, Astra, AT4K, ATV Launcher and Sideload Launcher. Left out, because
the home screen belongs to the TV: wallpaper, clock, weather, rows in a grid, tile size on the home screen. Left out for now:

- A PIN for the settings.
- Icon packs.
- Sending a picture from a phone.
- Rows of apps by type, such as all sideloaded apps.
