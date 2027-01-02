<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="Velox">

# Velox GPS Speedometer

A precise, minimal GPS speedometer. Live speed, trip distance, average and top speed, altitude, heading and trip time, straight from the phone's satellite positioning. Every trip is saved with its route, on the device only.

Velox 5 is a native Android app. The [web version](#web-version) (4.2) stays online for every other device.

<p>
  <img src="screenshots/app-drive.png" width="24%" alt="Driving with the classic dial">
  <img src="screenshots/app-customize.png" width="24%" alt="The Customize page">
  <img src="screenshots/app-trip.png" width="24%" alt="A saved trip">
  <img src="screenshots/app-light.png" width="24%" alt="Light theme with the ticks dial">
</p>

## Install on Android

Download [velox-universal.apk](https://github.com/enghassan101/velox-/releases/latest/download/velox-universal.apk) on the phone, tap **Install**, open **Velox** and tap **Start**. Allow precise location. It runs on Android 8 or later, Pixel 8 included. [Checksums](https://github.com/enghassan101/velox-/releases/latest/download/SHA256SUMS)

**Coming from 4.x?** Install it over the old version. Your trips and settings move across the first time you open it.

**Coming from 3.5 or older?** Uninstall it once first: those builds were signed with temporary keys, so Android refuses to update them.

The app uses the package ID `com.hassanahmad.velox.preview`, so it installs next to the original app. An update of the original app needs its own signing key (see below).

## Tracking

- Fixes worse than ±35 m do not count toward speed or distance.
- Distance only grows once you move further than the GPS noise, so standing still adds nothing.
- Speed comes from the GPS chip. When a phone gives none, Velox works it out from distance and time.
- If no good fix arrives for 5 seconds, as in a tunnel, the speed shows **--** and the status **No signal**: an unknown speed is never shown as 0.
- Auto pause (on by default) leaves stops out of the trip time and the average. Turn it off in Settings to count them.
- The app has no internet permission: nothing about where you drive can leave the phone.
- Tap the GPS status for accuracy, fix rate, altitude, position, satellites and signal strength.
- Hold the main button to stop a trip, so a stray tap while driving can't end it. Tap the speed for the minimal view.
- Units change in Settings only, so a stray touch on the dial can't switch them.

## Customize

**Settings > Customize** has every part of the look. The dial at the top is the real one and follows each choice:

- **Dial**: Classic, Arc, Ticks or Minimal.
- **Colour**: eight accents plus a custom one, a theme (System follows the phone, or fixed Light or Dark), three backgrounds (Black, Carbon, Ink; White, Paper, Mist in light), and a glow behind the dial, off unless you want it.
- **Shape**: corners from square to round, and the Velox or the phone's own font.
- **Drive screen**: how far the dial goes, three ways to start (Ring, Pill, Slide), and what the screen shows.

**Settings** also sets the text size and the size of everything from 50% to 200%, and **Reduce motion** turns movement off.

Red is kept for the speed alert, whatever the accent.

## Speed alert

Slide the scale at the top of **Settings**. Above that speed the dial turns red and says so in words, such as **Over 80**, and the phone buzzes twice. It buzzes with another app in front or the phone on silent too, unless you turn off **Haptics**. It warns again once you have slowed down and pass the limit another time.

## Pinned speed

Velox can keep the current speed in sight when you leave it during a trip. Choose how under **Speed in other apps** in Settings:

- **Bar**: a live chip in the status bar (Android 16 or later). Android decides where it sits and when it shrinks to an icon.
- **Float**: a small picture in picture window over other apps, no permission needed. For an even smaller pill, tap **Set up** in Settings: Android locks the *display over other apps* permission for apps installed outside the Play Store until you choose **App info > ⋮ > Allow restricted settings**. The pill can be dragged anywhere, shows the limit in red above the speed alert and opens Velox when tapped.
- **Off**: only the recording notification.

## HUD

Tap **HUD** next to the stop button during a trip and lay the phone flat under the windshield, screen up. The speed is mirrored, so the reflection reads the right way round. If it looks upside down, turn the phone around. The screen goes to full brightness and stays sideways. It works best at night. Tap the screen for controls, or go back to leave.

## Trips

- Stopping a trip saves it and opens it. The page shows where the time went: how long you were flowing, crawling and stopped, on the route and on a graph of the speed. Crawling means under half of your usual speed on that trip. Touch a stop to see how long it was and where, or drag across the graph to follow the trip. Time without GPS is shown as **No signal**, not as a stop.
- Below are distance, average, top speed, highest point and total time. Older trips get the same page.
- Tap the name or the pencil to rename a trip. Trips can also be deleted and exported as GPX. Trips under 50 m are not kept.
- Routes are drawn without a street map. Uninstalling the app deletes the trips, so export what you want to keep.
- A foreground service records, so routes have no gaps with the screen off or another app in front.
- A trip cut short by a crash or a closed app is saved on the next launch.

## Files

| Path | What it is |
| --- | --- |
| `android/` | The Android app: Kotlin and Jetpack Compose |
| `android/app/src/main/kotlin/.../TripMath.kt` | Speed, distance, and where the time of a trip went, plain Kotlin |
| `android/app/src/main/kotlin/.../Engine.kt` | The trip in progress and the saved ones |
| `android/app/src/main/kotlin/.../TripStore.kt` | Trips on disk, the crash-safe trip log, GPX |
| `android/app/src/main/kotlin/.../WebImport.kt` | Brings trips over from the web based 4.x app, once |
| `android/app/src/main/kotlin/.../Dial.kt` | The dials and their movement |
| `android/app/src/main/kotlin/.../TripPage.kt` | A saved trip: its route, times and graph |
| `android/app/src/main/kotlin/.../Customize.kt` | The Customize page |
| `docs/` | Spec, design and plan of version 5.2 |
| `tests/android.py` | Emulator tests: a drive, the update from 4.2.1, a picture of every style, and what must hold while driving |
| `index.html`, `sw.js`, `manifest.json` | The web version |
| `tests/dashboard.py` | Browser test of the web version |
| `fastlane/metadata/android/` | Name, texts, icon and screenshots for app stores |
| `fonts/` | Bebas Neue and Barlow Condensed (SIL Open Font License) |

Icons are from [Lucide](https://lucide.dev) (ISC License).

## Build Android

Use Linux, JDK 21, Gradle 9.9 and the Android command line SDK tools with `ANDROID_HOME` set:

```sh
sdkmanager "platforms;android-37.2" "build-tools;37.0.0"
android/build.sh
```

The script runs Android's code checks and the unit tests, which replay recorded drives and compare every fix with what 4.2.1 made of it, then writes a signed `build/android/velox-universal.apk` and verifies it. Local builds create or reuse a preview key at `~/.android/velox-preview.p12` (set `VELOX_PREVIEW_STORE` to move it). To sign for the original package ID, set `VELOX_KEYSTORE`, `VELOX_KEY_ALIAS`, `VELOX_STORE_PASS` and optionally `VELOX_KEY_PASS`. Keep keys and passwords out of Git.

In GitHub Actions the preview key comes from the `VELOX_PREVIEW_P12` repository secret (the base64 of the `.p12` file), so every release installs over the last one. A build signed with any other key fails and is not published.

GitHub Actions tests the web version in a browser, builds the APK, and runs four suites on Android 17 emulators. Every push to `main` publishes the APK as a GitHub Release. A manual run of **Build Velox** only tests, unless you tick the release box.

## Web version

The web app (4.2) is one file, `index.html`, without a build step. It installs as a PWA, works offline and keeps its trips in the browser. Browsers pause location in the background, so keep it on screen.

From the repo root run `python3 -m http.server 8000` and open `http://localhost:8000`. Use HTTPS when opening it from another device. Netlify deploys `main` from the repo root. When you change cached files, bump `VERSION` in `sw.js` so installed copies refresh.

## License

[MIT](LICENSE)
