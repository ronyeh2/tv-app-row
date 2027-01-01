# App Row

Your own row of apps on the Android TV home screen, including apps you sideloaded.

![Two rows from App Row on the home screen](docs/images/home.png)

The Android TV home screen hides phone apps and gives you one row of favourites. App Row adds two more rows, next to the ones you
already have. It does not replace your home screen.

- **My apps**: pick any installed app, TV or phone, and put them in the order you like.
- **Recent apps**: the last 12 apps you opened, newest first. Optional.

App Row has no ads, makes no network connections and uses no libraries. It is in English and Hebrew, and follows the TV's language.

![Picking apps](docs/images/app.png)

## Install

You need an Android TV device with Android 10 or newer that uses the Android TV home screen with channels. It was made for the
NVIDIA Shield. The Google TV home screen does not show rows from apps like this one.

Download the APK from [Releases](https://github.com/ronyeh2/tv-app-row/releases), or build it with `./build.sh`. Then turn on network debugging
in the TV's Developer options and install it from a computer:

```
adb connect <address of the TV>:5555
adb install -r app-release.apk
```

The same command installs an update and keeps your rows. App Row starts by itself when the TV starts.

## Use

- **Add an app:** open App Row and press OK on an app in the list.
- **Move or remove an app:** press OK on it in your row.
- **Move the whole row:** on the home screen, go to the first tile of the row and press Left (Right in Hebrew). Choose **Move**,
  then press Up or Down, and OK.
- **Recent apps:** choose **Add a recent apps row**, allow App Row in the Usage access list that opens, go back, and choose **Add**.

Android only tells an app which apps you opened if you allow usage access. App Row uses it to fill the recent row, and the list stays
on the TV.

## How it works

The rows are [home screen channels](https://developer.android.com/training/tv/discovery/recommendations-channel), which Android TV
normally uses for video suggestions. Each tile is a channel programme that opens an app instead of a video. Android has no event for
"an app was opened", so a small service checks every 3 seconds while the screen is on.

## Develop

[docs/HANDOFF.md](docs/HANDOFF.md) explains the code, how to test and release it, and what is easy to break.

## License

[MIT](LICENSE)
