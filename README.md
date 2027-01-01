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

Build the APK, then install it over the network:

```
./build.sh
adb connect <address of the TV>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```

Building needs JDK 17 and the Android SDK.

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
