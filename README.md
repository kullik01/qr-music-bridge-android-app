![QR Music Bridge](assets/qr-music-bridge-banner.png)

<div align="center">

# QR Music Bridge

**Scan Spotify QR music cards and play the matched song straight in YouTube Music — zero spoilers, zero API keys.**

[![Android CI](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android SDK](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-3DDC84?logo=android&logoColor=white)
[![License](https://img.shields.io/badge/License-BSD%203--Clause-38BDF8)](LICENSE)

</div>

---

## Overview

**QR Music Bridge** is a native Kotlin & Jetpack Compose Android companion built for music guessing game nights. Point your camera at a Spotify track QR code (or share any Spotify track link via the Android Share Sheet) and the app resolves and launches the official song directly in **YouTube Music**—while keeping the title, artist, and album art completely hidden so everyone at the table can guess.

> [!TIP]
> **Built for low-light tabletop play:** Dark-default Material 3 surfaces prevent screen glare, an instant haptic tick confirms QR capture so you can flip the card face-down right away, and revealing a song requires a deliberate press-and-hold gesture.

---

## Highlights

- **Direct YouTube Music Playback (No API Keys)** — Resolves Spotify tracks directly to playable `music.youtube.com/watch?v=` links on-device without user accounts or developer keys.
- **Spoiler-Free by Default** — Song title, artist, and cover art are never displayed on the scanner or post-scan screen unless explicitly revealed.
- **Hold-to-Reveal Protection** — Requires holding the reveal button (~1.2 s animated progress ring, with an accessible confirmation dialog fallback) so passing the phone around never spoils the round, and automatically re-hides on the next scan.
- **Blurred Scan History** — Compact bottom sheet keeps past rounds blurred/masked until individually tapped, with one-tap replay that keeps titles hidden.
- **Fast Low-Light QR Scanner** — CameraX + ML Kit `FORMAT_QR_CODE`-only analyzer, quick flashlight toggle, and a 5-second duplicate-scan cooldown.
- **Spotify Share Sheet & Browser Fallback** — Accepts shared `text/plain` links directly from Spotify (`ACTION_SEND`) and falls back cleanly to the default browser if YouTube Music is not installed.

---

## How to Play

- **Point & Scan** — Aim the center reticle at a music card QR code (`open.spotify.com/track/...`, `spotify:track:...`, or shortened redirect links). Use the top-left flashlight toggle in dim rooms.
- **Flip on Haptic Tick** — As soon as you feel the short vibration pulse, set the card face-down; playback opens automatically in YouTube Music.
- **Replay or Reveal** — Switch back to QR Music Bridge to tap **Replay** (re-launches playback without spoilers) or hold **Hold to Reveal** once everyone has locked in their guess.
- **Share Without a Card** — In Spotify or any browser, tap **Share → QR Music Bridge** to open any track directly in YouTube Music.

---

## Resolution Pipeline

![Resolution Pipeline](assets/resolution-pipeline.svg)

- **`SpotifyUrlParser`** — Normalizes direct, localized (`/intl-xx/track/`), `play.spotify.com/track/`, `spotify:track:` URIs, and plain-text Share Sheet payloads while rejecting non-track links.
- **`OkHttpRedirectResolver`** — Walks HTTP redirect chains manually (up to 10 hops) and intercepts custom `spotify:track:` redirect headers before URL resolution.
- **`OkHttpSpotifyMetadataClient`** — Extracts track title and artist from Spotify OpenGraph meta tags (`og:title`, `music:musician_description`, `og:description`), enriching or falling back via Spotify's public `oEmbed` endpoint.
- **`OkHttpYouTubeMusicSearchClient`** — Queries YouTube Music's `WEB_REMIX` InnerTube endpoint (prioritizing official `MUSIC_VIDEO_TYPE_ATV` tracks, with an unfiltered retry for live or remix recordings) and falls back to `music.youtube.com/search?q=` only when no video ID matches.
- **`PlaybackLauncher`** — Dispatches `ACTION_VIEW` to `com.google.android.apps.youtube.music`, falling back automatically to the default browser when needed.

---

## Tech Stack & Project Structure

| Area | Details |
|---|---|
| **Language & UI** | Kotlin `2.1.20`, Jetpack Compose (`2025.05.00`), Material 3 (dark theme), custom lightweight vector `AppIcons` |
| **Camera & QR** | CameraX `1.4.2`, Google ML Kit Barcode Scanning `17.3.0` (`FORMAT_QR_CODE`) |
| **Networking & Data** | OkHttp `4.12.0`, Kotlinx Serialization `1.8.1`, Kotlin Coroutines `1.10.2` |
| **Architecture** | Flat MVVM (`ScannerViewModel` + `StateFlow`), manual DI (`QrMusicBridgeApp`), pure-Kotlin JVM-testable pipeline |
| **Quality Gates** | 47 JVM unit tests (`JUnit 4`, `MockWebServer`, `coroutines-test`), Spotless (`ktfmt`), Android Lint (`warningsAsErrors`) |

```text
app/src/main/java/com/qrmusicbridge/
├── domain/          # Immutable track/history models & SpotifyUrlParser
├── data/            # Redirect walker, Spotify OpenGraph/oEmbed client, InnerTube search & repository
├── camera/          # CameraX lifecycle preview, torch control & ML Kit FORMAT_QR_CODE analyzer
├── playback/        # YouTube Music ACTION_VIEW intent launcher with browser fallback
└── ui/              # Dark game-night theme, lightweight AppIcons, scanner HUD, hold-to-reveal & history sheet
```

---

## Installation & Development

### Install on Android

- Download `qr-music-bridge-debug-apk` from the latest green [**Android CI**](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml) run (or build `app-debug.apk` locally), transfer it to your Android 8.0+ phone, and tap to install.

### Build & Test Locally

- Prerequisite: **JDK 17–21** (for Gradle `8.11.1`) and **Android SDK Platform 35**.

```bash
# Offline Kotlin style & BSD 3-Clause license header verification
node .agents/skills/google-style-kotlin-velocity/scripts/check_style_and_headers.mjs

# Format & check Kotlin / Gradle sources via Spotless
./gradlew spotlessApply
./gradlew spotlessCheck

# Run Android Lint (zero-warning gate), unit tests, and assemble debug APK
JAVA_HOME="$HOME/.jdks/temurin-21.0.10" ./gradlew lintDebug testDebugUnitTest assembleDebug
```

---

## Code Style & License

- **Style Guide** — Follows the official [Android / Google Kotlin Style Guide](https://developer.android.com/kotlin/style-guide) (4-space indentation, 100-column limit, braced control-flow statements, ASCII-sorted explicit imports), configured via [`.editorconfig`](.editorconfig), Spotless (`ktfmt("0.54").kotlinlangStyle()`), and [`.agents/skills/google-style-kotlin-velocity/SKILL.md`](.agents/skills/google-style-kotlin-velocity/SKILL.md).
- **License** — Distributed under the **BSD 3-Clause License** — Copyright (c) 2026, Hannah Kullik. Every source file carries [`config/license-header.txt`](config/license-header.txt); see [`LICENSE`](LICENSE) for full terms.
