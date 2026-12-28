![QR Music Bridge](assets/qr-music-bridge-banner.png)

# QR Music Bridge

[![Android CI](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-3DDC84?logo=android&logoColor=white)
[![License](https://img.shields.io/badge/License-BSD%203--Clause-blue.svg)](LICENSE)

Native Android app built for music guessing game nights. Scan Spotify or redirect-based QR cards—or share a Spotify link from the Android Share Sheet—and launch direct playback in **YouTube Music** without spoiling the song title, artist, or album art.

---

## Features

- **Zero API Keys Required** — Resolves Spotify tracks directly to playable YouTube Music `watch?v=` links on-device.
- **Spoiler-Free Game-Night UX** — Never shows song title, artist, or album art by default so everyone at the table can play along.
- **Protected Song Reveal** — Hold-to-reveal button (~1.2 s progress ring, plus an accessible confirmation dialog) prevents accidental reveals when passing the phone around, and automatically re-hides on the next scan.
- **Blurred Scan History** — Compact bottom sheet keeps past tracks blurred/masked until individually tapped, with one-tap replay that preserves hidden state.
- **Fast Low-Light Scanner** — Edge-to-edge dark Material 3 UI, CameraX + ML Kit `FORMAT_QR_CODE`-only pipeline, instant haptic tick on capture, flashlight toggle, and 5-second duplicate-scan debounce.
- **Share Sheet & Browser Fallback** — Accepts shared `text/plain` links from Spotify (`ACTION_SEND`) and falls back cleanly to the default browser when YouTube Music is not installed.

---

## Resolution Pipeline

```mermaid
flowchart LR
    A["QR Scan / Shared Link"] --> B["SpotifyUrlParser & Redirect Walker"]
    B --> C["Spotify OpenGraph + oEmbed Metadata"]
    C --> D["YouTube Music InnerTube Search"]
    D --> E["YouTube Music App / Browser"]
```

- **`SpotifyUrlParser`** — Normalizes `open.spotify.com/track/*`, localized `/intl-xx/track/*`, `play.spotify.com/track/*`, `spotify:track:*` URIs, and plain-text Share Sheet payloads while rejecting non-track links.
- **`OkHttpRedirectResolver`** — Steps through HTTP redirect chains manually (up to 10 hops) and intercepts custom `spotify:track:` redirect targets before URL resolution.
- **`OkHttpSpotifyMetadataClient`** — Extracts track title and artist from Spotify OpenGraph meta tags (`og:title`, `music:musician_description`, `og:description`), enriching or falling back via Spotify's public `oEmbed` endpoint.
- **`OkHttpYouTubeMusicSearchClient`** — Queries YouTube Music's `WEB_REMIX` InnerTube endpoint (prioritizing official `MUSIC_VIDEO_TYPE_ATV` songs, with an unfiltered retry for live/remix tracks) to build a direct `watch?v=` URL, falling back to `music.youtube.com/search?q=` only if no video ID is found.
- **`PlaybackLauncher`** — Fires `ACTION_VIEW` targeted at `com.google.android.apps.youtube.music`, falling back automatically to the default browser if needed.

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language & UI** | Kotlin `2.1.20`, Jetpack Compose (`2025.05.00`), Material 3 (dark theme default) |
| **Camera & QR** | CameraX `1.4.2`, Google ML Kit Barcode Scanning `17.3.0` (`FORMAT_QR_CODE`) |
| **Networking & JSON** | OkHttp `4.12.0`, Kotlinx Serialization `1.8.1`, Kotlin Coroutines `1.10.2` |
| **Architecture** | Clean flat MVVM (`ScannerViewModel` + `StateFlow`), lightweight manual DI, pure-Kotlin domain/data layer |
| **Quality & Testing** | JUnit 4, `MockWebServer`, `kotlinx-coroutines-test`, Spotless (`ktfmt`), Android Lint (`warningsAsErrors`) |

---

## Getting Started

### Install Prebuilt APK

- Open the latest green [**Android CI**](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml) workflow run on GitHub.
- Download the `qr-music-bridge-debug-apk` artifact and install `app-debug.apk` on any Android 8.0+ (API 26+) device.

### Build & Verify Locally

- Requires **JDK 17–21** (Gradle `8.11.1`) and **Android SDK Platform 35**.

```bash
# Offline Kotlin style & BSD 3-Clause license header check
node .agents/skills/google-style-kotlin-velocity/scripts/check_style_and_headers.mjs

# Format & verify with Spotless
./gradlew spotlessApply
./gradlew spotlessCheck

# Run Android Lint, JVM unit tests, and assemble debug APK
JAVA_HOME="$HOME/.jdks/temurin-21.0.10" ./gradlew lintDebug testDebugUnitTest assembleDebug
```

---

## Code Style & License

- **Kotlin Style** — Official [Android / Google Kotlin Style Guide](https://developer.android.com/kotlin/style-guide) (4-space indent, 100-column limit, braced control-flow statements, ASCII-sorted explicit imports), enforced via [`.editorconfig`](.editorconfig), Spotless (`ktfmt("0.54").kotlinlangStyle()`), and [`.agents/skills/google-style-kotlin-velocity/SKILL.md`](.agents/skills/google-style-kotlin-velocity/SKILL.md).
- **License** — BSD 3-Clause — Copyright (c) 2026, Hannah Kullik. Every source file carries [`config/license-header.txt`](config/license-header.txt); see [`LICENSE`](LICENSE) for full terms.
