# App Row

Your own row of apps on the Android TV home screen, including apps you sideloaded.

![Two rows from App Row on the home screen](docs/images/home.png)

The Android TV home screen hides phone apps and gives you one row of favourites. App Row adds more rows, next to the ones you
already have. It does not replace your home screen.

- **Your own rows**: as many as you like, with any installed app, TV or phone.
- **Automatic rows**: recent apps, most used apps and newly installed apps.
- **Your style**: every row has its own tile shape, picture style and color, and every app can have its own name and picture.

App Row has no ads, makes no network connections and uses no libraries. It is in English and Hebrew.

![Rows and the settings of one of them](docs/images/app.png)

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

App Row shows your rows as they look on the home screen.

- **Add apps:** press OK on **+** at the end of a row, then on every app you want.
- **Change an app:** press OK on it to open, move, rename or remove it, or to give it your own picture.
- **Change a row:** press OK on its name.
- **Add a row:** choose **Add a row** at the top. The home screen asks once whether it may show it.
- **Move a whole row:** on the home screen, go to the first tile of the row and press Left (Right in Hebrew). Choose **Move**,
  then press Up or Down, and OK.

### Options

| For | Option | Choices |
| --- | --- | --- |
| A row | Name | Any |
| | Tile shape | Wide, square or tall. About 4, 7 or 10 tiles fit on the screen |
| | Tile picture | The app's banner, icon and name, or icon only |
| | Tile color | From the icon, or one of 10 colors |
| | Order (your own rows) | Yours, or A to Z |
| | Number of apps (automatic rows) | 6, 12, 18 or 24 |
| An app | Name on the tile | Any |
| | Picture | Any picture on the TV |
| | Hide from automatic rows | |
| App Row | Language | Same as the TV, English or Hebrew |
| | Tile size in App Row | Small, medium or large |
| | Hidden from automatic rows | Any app. Android's settings are hidden at first |
| | Back up and restore | One file in Download, with all rows, settings and pictures |

Recent and most used apps need **usage access**: Android only tells an app which apps you open if you allow it. App Row asks for it when
you add such a row. What it learns stays on the TV, and is not in the backup file.

## How it works

The rows are [home screen channels](https://developer.android.com/training/tv/discovery/recommendations-channel), which Android TV
normally uses for video suggestions. Each tile is a channel programme that opens an app instead of a video. Android has no event for
"an app was opened", so a small service checks every 3 seconds while the screen is on.

## Develop

[docs/HANDOFF.md](docs/HANDOFF.md) explains the code, how to test and release it, and what is easy to break.

## License

[MIT](LICENSE)
