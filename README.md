# Velox GPS Speedometer

A precise, minimal GPS speedometer. Live speed, trip distance, average and top speed, altitude, heading and trip time, straight from the phone's satellite positioning. Every trip is saved with its route, on the device only. It runs as a website, installs as a web app (PWA), and ships as an Android APK.

## Install on Android

Download [velox-universal.apk](https://github.com/enghassan101/velox-/releases/latest/download/velox-universal.apk) on the phone, tap **Install**, open **Velox** and tap **Start**. Allow precise location. It runs on Android 8 or later, Pixel 8 included, and needs a current Android System WebView. [Checksums](https://github.com/enghassan101/velox-/releases/latest/download/SHA256SUMS)

**Coming from 3.5 or older?** Uninstall it once first: those builds were signed with temporary keys, so Android refuses to update them. From 4.0 on, updates install over each other and keep your trips.

The APK bundles the web app, so it works offline from the first launch. It uses the package ID `com.hassanahmad.velox.preview`, so it installs next to the original app. An update of the original app needs its own signing key (see below).

## Files

| Path | What it is |
| --- | --- |
| `index.html` | The whole web app: markup, styles and logic, no build step |
| `sw.js` | Service worker: offline shell, network first page updates |
| `manifest.json` | PWA manifest (name, colours, icons, screenshots) |
| `icons/` | App icon (`icon.svg`), PNG sizes, maskable and Apple touch icons |
| `fonts/` | Self-hosted Bebas Neue and Barlow Condensed (SIL Open Font License) |
| `screenshots/` | Install screenshots (1080×2340) |
| `.well-known/assetlinks.json` | Digital Asset Links for the original Android app |
| `netlify.toml` | Netlify publish config and headers |
| `android/` | Android WebView shell, trip recording service and build script |
| `tests/` | Browser and Android emulator tests |

## Tracking

- Fixes worse than ±35 m do not count toward speed or distance.
- Distance only grows once you move further than the GPS noise, so standing still adds nothing.
- Speed comes from the GPS chip. When a phone gives none, Velox works it out from distance and time.
- If no good fix arrives for 15 seconds, speed drops to 0 and the status shows **No signal**.
- Auto pause (on by default) leaves stops out of the trip time and the average. Turn it off in Settings to count them.
- No IP lookup: location only comes from the device.
- The hand sleeps when it has reached the current speed, so an idle screen does no drawing work.

## Pinned speed

The Android app can keep the current speed in sight when you leave Velox during a trip. Choose how in Settings:

- **Bar**: a live chip in the status bar (Android 16 or later). Android decides where it sits and when it shrinks to an icon.
- **Float**: a small picture in picture window over other apps, no permission needed. For an even smaller pill, tap **Set up** in Settings: Android locks the *display over other apps* permission for apps installed outside the Play Store until you choose **App info > ⋮ > Allow restricted settings**. The pill can be dragged anywhere, turns red above the speed alert and opens Velox when tapped.
- **Off**: only the recording notification.

## HUD

Tap **HUD** beside the dial during a trip and lay the phone flat under the windshield, screen up. The speed is mirrored, so the reflection reads the right way round. If it looks upside down, turn the phone around. The Android app adds full brightness and keeps the screen sideways. It works best at night. Tap the screen for controls, or go back to leave.

## Trips

- Stopping a trip saves it and opens it: route coloured by speed, speed over time (drag across it to find the spot on the route), distance, average, top speed, highest point, moving and total time.
- Trips can be renamed, deleted and exported as GPX. Trips under 50 m are not kept.
- Routes are drawn without a street map, so nothing about where you drive leaves the device. Trips live in the browser's IndexedDB: clearing site data or uninstalling the app deletes them, so export what you want to keep.
- The Android app records in a foreground service, so routes have no gaps with the screen off or another app in front. Browsers pause location in the background, so keep the web app on screen.
- A trip cut short by a crash or a closed app is saved on the next launch.

## Design

- A black and white instrument with one signal orange hand. Orange only marks what is live or active, red is kept for the speed alert, and routes run from grey (slow) to orange (fast).
- Two themes: dark (`#000000`, true black for OLED, or a soft dark grey) and light (`#FFFFFF`), or System, which follows the phone.
- Settings and trips are card groups with large outer and small inner corners. A floating bar switches between Drive, Trips and Settings; sideways it becomes a rail.
- Settings also cover the dial range (road, city, cycling), what the drive screen shows, text size, the start animation and reduced motion.
- Icons are from [Lucide](https://lucide.dev) (ISC License).
- Type: Barlow Condensed for text (or the system font, in Settings) and Bebas Neue for numbers. Live numbers and the logo are slanted.
- Turn the phone sideways for a two column layout that suits a car mount.
- Tap the GPS status for accuracy, fix rate, altitude and position. The Android app adds satellites used and seen, signal strength and constellations. When location is off or blocked, it opens the right settings.
- Launch is one movement: the hand draws the Start ring in a single turn. Everything is drawn once before it starts, and it runs off the main thread, so it can't stall halfway. Reduced motion is honoured.
- The floating bar slides away while scrolling down and returns on the way up. The Android app hides only the status bar, so one swipe goes home.
- Hold the main button to stop a trip, so a stray tap while driving can't end it. Tap the unit or swipe the dial to change units. Tap the speed for the minimal view.

## Run the web app

From the repo root run `python3 -m http.server 8000` and open `http://localhost:8000`. Use HTTPS when opening it from another device. Netlify deploys `main` from the repo root. When you change cached files, bump `VERSION` in `sw.js` so installed copies refresh.

## Build Android

Use Linux, a JDK, and the Android command line SDK tools with `ANDROID_HOME` set:

```sh
sdkmanager "platforms;android-37.2" "build-tools;37.0.0"
android/build.sh
```

The script writes a signed `build/android/velox-universal.apk` and verifies it. Local builds create or reuse a preview key at `~/.android/velox-preview.p12` (set `VELOX_PREVIEW_STORE` to move it). To sign for the original package ID, set `VELOX_KEYSTORE`, `VELOX_KEY_ALIAS`, `VELOX_STORE_PASS` and optionally `VELOX_KEY_PASS`. Keep keys and passwords out of Git.

In GitHub Actions the preview key comes from the `VELOX_PREVIEW_P12` repository secret (the base64 of the `.p12` file), so every release installs over the last one. Without it, each build gets a temporary key and you must uninstall before updating.

GitHub Actions runs the browser test, builds the APK, and installs it on an Android 17 emulator for a live GPS run. Every push to `main`, or a manual run of **Build Velox**, publishes the APK as a GitHub Release.

## License

[MIT](LICENSE)
