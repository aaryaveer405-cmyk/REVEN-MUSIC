<p align="center">
  <img src="app/src/main/res/drawable/ic_reven_logo_src_1796719731714.jpg" width="96" alt="REVEN Logo" />
</p>

<h1 align="center">REVEN</h1>

<p align="center">
  <strong>Pure sound. Zero noise.</strong><br/>
  A minimalist dark Android music player built with Kotlin, Jetpack Compose, and Android Media3.
</p>

<p align="center">
  Version <strong>8.70.00</strong> · Package <code>com.reven.music</code> · Android 7.0+ (API 24+)
</p>

---

## Overview

**REVEN** is an independent, local-first Android music player designed around an obsidian dark interface, crisp `Inter` & `Space Grotesk` typography, smooth audio transitions, and transparent, lawful music discovery.

## Features

- **Smooth Audio Engine (Media3 / ExoPlayer)**: First-tap playback, gapless queue preloading, configurable crossfade (0–12s), smooth fade-in on start and fade-out on pause/stop, automatic network retry, and audio focus management.
- **Background & Lock-Screen Playback**: Foreground `MediaSessionService` with media notification controls, Bluetooth & headphone disconnect pause handling, and persistent queue restoration.
- **Lawful Modular Music Catalog**: Searches and streams full-length independent & Creative Commons tracks via **Audius** and **Internet Archive**, enriched by **iTunes Search** metadata and album lookup.
- **Synced & Plain Lyrics**: Multi-provider lyrics engine (**LRCLIB** + **Lyrics.ovh**) with automatic scrolling, dimmed surrounding lines, tap-to-seek timestamps, and Room caching.
- **Offline Downloads**: Individual song and full-playlist downloads for eligible tracks with HTTP Range resume, pause/cancel/retry, storage usage tracking, and offline playback.
- **Playlists & Import**: Create, rename, pin, reorder, and delete playlists. Import playlists via **CSV**, **M3U/M3U8** files, or public **Spotify / YouTube Music** links.
- **Interactive Queue & Equalizer**: Drag/move queue reordering, Autoplay recommendations, and hardware `Equalizer` + `BassBoost` bound to the active audio session.
- **Monthly & Year-End Wrapped**: Animated story slides with dynamic gradients, listening personality, milestones, and shareable PNG story cards (unlocked after 10 unique songs).
- **Automatic GitHub Releases Updater**: Checks GitHub Releases on launch and manually in Settings, compares semantic versions, downloads APK assets with progress tracking, and respects Android's installation confirmation flow.
- **Low-End Device Optimization**: Reduced-motion performance mode, bounded Coil artwork caches, stable `LazyColumn`/`LazyRow` keys, and conditional blur.

## Screenshots

> Add your device screenshots to `docs/screenshots/` and reference them here:
> - `Home Discovery` · `Now Playing & Synced Lyrics` · `Search & Library` · `REVEN Hub & Wrapped`

## Installation & APK Download

1. Open the [**Releases**](https://github.com/aaryaveergargote/REVEN/releases) page or the latest **Actions** workflow run in this repository.
2. Download the `REVEN-8.70.00-debug.apk` (or signed release APK).
3. Tap the APK on your Android device and confirm installation when prompted by Android.

## Building from Source

```bash
git clone https://github.com/aaryaveergargote/REVEN.git
cd REVEN
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

The generated APK will be located at:
`app/build/outputs/apk/debug/app-debug.apk`

## Publishing to GitHub & Triggering Automatic APK Builds

1. Create a new empty repository on GitHub (e.g., `REVEN`).
2. Update `RevenConfig.kt` (`GITHUB_OWNER` and `GITHUB_REPO`) if your GitHub username or repository name differs.
3. Push the project:
   ```bash
   git init
   git add .
   git commit -m "Initial REVEN 8.70.00 release"
   git branch -M main
   git remote add origin https://github.com/<your-username>/REVEN.git
   git push -u origin main
   ```
4. Open the **Actions** tab on GitHub to watch `REVEN Android CI & Release` build and upload the APK artifact automatically.
5. To publish a GitHub Release that the in-app updater detects:
   ```bash
   git tag v8.70.01
   git push origin v8.70.01
   ```

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3 (`Inter` & `Space Grotesk`)
- **Media**: AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `MediaController`)
- **Persistence**: Room Database + Jetpack DataStore Preferences
- **Networking & Images**: OkHttp, Coil
- **QR Generation**: ZXing Core
- **CI/CD**: GitHub Actions

## Privacy

REVEN is local-first. Your Listener ID, profile name, playlists, listening history, and Wrapped summaries are stored exclusively on your device. REVEN contains no ads, no analytics trackers, and no cloud user tracking.

## Contributing

Contributions and bug reports are welcome via pull requests and GitHub Issues. Please verify `./gradlew :app:testDebugUnitTest` passes before submitting changes.

## Credits & Third-Party Licences

- [AndroidX Media3](https://developer.android.com/media/media3) — Apache License 2.0
- [Room & Jetpack Compose](https://developer.android.com/jetpack) — Apache License 2.0
- [OkHttp](https://square.github.io/okhttp/) & [Coil](https://coil-kt.github.io/coil/) — Apache License 2.0
- [ZXing](https://github.com/zxing/zxing) — Apache License 2.0
- [Inter](https://rsms.me/inter/) & [Space Grotesk](https://fonts.google.com/specimen/Space+Grotesk) — SIL Open Font License 1.1
- Public catalog & lyrics metadata via Audius, Internet Archive, iTunes Search, LRCLIB, and Lyrics.ovh.

## Developer

Created by **Aaryaveer** ([@aaryaveer_gargote](https://www.instagram.com/aaryaveer_gargote/)).  
Voluntary support via UPI: `aaryaveer1@fam`

## Licence

Licensed under the [MIT License](LICENSE).
