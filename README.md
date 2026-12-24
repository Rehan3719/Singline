# Singline

A lightweight, live synced-lyrics display for songs playing in Spotify on the same Android phone.

No Spotify login. No API keys. No ads.

Also credits to Rishi Bastia for the ideas and help.

## Features

- Reads the current song title, artist, album, and live playback position from Spotify using Android's `MediaSessionManager` and `NotificationListenerService`.
- Fetches time-synced lyrics from [LRCLIB](https://lrclib.net/) (with automatic fallback to plain unsynced lyrics when synced lyrics aren't available).
- Highlights the active line with mixed typography (serif, sans-serif, and italic), smoothly shifting color palettes, and auto-scrolling animations.
- **Single tap** anywhere to toggle controls:
  - Smaller / bigger text (`A-` / `A+`)
  - Timing offset adjustment (`-0.5s` / `+0.5s`)
  - Full screen toggle
  - Close app
- **Double-tap** to toggle full screen mode; use the **Back** gesture/button to exit full screen.
- Keeps the screen awake automatically while lyrics are displayed.
- Clear status messages for missing Notification access, no song playing, and no lyrics found (with a Retry button).

## Requirements

- Android 8.0 (API 26) or newer
- Spotify installed on the same device
- Internet connection (to fetch lyrics from LRCLIB)

## Installation

1. Download the latest `app-debug.apk` from the **Releases** page (or extract it from the **Actions** tab artifact).
2. Tap the APK to install. If Android blocks it, enable **Install unknown apps** for your Files app.
3. **If Google Play Protect blocks the install:** Sideloaded apps that request Notification access can trigger a Play Protect warning. Temporarily pause **Scan apps with Play Protect** in Play Store → Profile → Play Protect → Settings, install the APK, then turn Play Protect right back on.

## First-Time Setup (Notification Access)

1. Open **Singline** and tap **Open Notification Access**.
2. Toggle **Singline** **ON**.
3. **On Android 13 or newer**, if the toggle is greyed out with *"Restricted setting"*:
   - Go to **Settings → Apps → Singline**.
   - Tap **⋮** (top-right) → **Allow restricted settings** and confirm.
   - Return to Notification Access and enable **Singline**.

Play any song in Spotify and switch back to Singline.

## Building from Source

Built with Kotlin, Jetpack Compose, and Material 3 (`compileSdk 35`, `minSdk 26`).

- **GitHub Actions:** A workflow in `.github/workflows/build.yml` automatically builds a debug APK on every push to `main` (and via manual **Run workflow**) using JDK 17 and Gradle 8.10.2.

## Credits & Notes

- Lyrics powered by [LRCLIB](https://lrclib.net/).
- Built with AI assistance and tested on Android.
- Singline is an independent project and is not affiliated with or endorsed by Spotify.
