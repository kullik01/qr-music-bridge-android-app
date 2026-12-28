<a id="top"></a>

![QR Music Bridge](assets/qr-music-bridge-banner.png)

<div align="center">

# QR Music Bridge

**Scan physical Hitster cards, Spotify QR codes, or YouTube links and play the matched song straight in YouTube Music — zero spoilers, zero API keys.**

[![Release v1.0.0](https://img.shields.io/badge/Release-v1.0.0-22C55E?style=flat-square&logo=github)](https://github.com/kullik01/qr-music-bridge-android-app/releases/latest)
[![Maintained? yes](https://img.shields.io/badge/Maintained%3F-yes-22C55E?style=flat-square)](https://github.com/kullik01/qr-music-bridge-android-app/commits/main)
[![Android CI](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-3DDC84?style=flat-square&logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/Tests-84%20passing-10B981?style=flat-square)
[![License](https://img.shields.io/badge/License-BSD%203--Clause-38BDF8?style=flat-square)](LICENSE)

<p>
  <a href="https://github.com/kullik01/qr-music-bridge-android-app/releases/latest">
    <img src="https://img.shields.io/badge/Download_APK-v1.0.0_(26_MB)-22C55E?style=for-the-badge&logo=android&logoColor=white" alt="Download QR Music Bridge v1.0.0 APK" />
  </a>
</p>

<p>
  <a href="#features">Features</a>
  &nbsp;·&nbsp;
  <a href="#supported-formats">Supported Formats</a>
  &nbsp;·&nbsp;
  <a href="#resolution-pipeline">Pipeline</a>
  &nbsp;·&nbsp;
  <a href="#development">Development</a>
  &nbsp;·&nbsp;
  <a href="#faq">FAQ</a>
</p>

</div>

---

<div align="center">

| 🎴 **163 Editions** | 🔑 **0 API Keys** | 📦 **26 MB APK** | 🌍 **DE & EN** |
|:---:|:---:|:---:|:---:|
| 48,638 Hitster cards built in offline | Direct playback, no logins or tokens | Minified & signed release build | Auto-localized by phone language |

</div>

> [!TIP]
> **Designed for low-light game nights:** Dark-default Material 3 surfaces avoid table glare, an instant haptic tick tells you when to flip the card face-down, and revealing a song always takes a deliberate press-and-hold gesture.

---

<a id="features"></a>

## ✨ Features

<table>
  <tr>
    <td width="50%" valign="top">
      <strong>🎴 Offline Hitster Catalog</strong><br />
      Resolves official <code>hitstergame.com</code> and <code>hitsternordics.com</code> QR cards across 163 editions (48,638 cards) locally—with zero Cloudflare redirects and a verified backup YouTube <code>videoId</code> for every cataloged track.
    </td>
    <td width="50%" valign="top">
      <strong>🙈 Spoiler-Free Hold-to-Reveal</strong><br />
      Song title, artist, and release year stay completely hidden until you hold the reveal button (~1.2 s animated ring, with an accessible dialog fallback). Automatically re-hides on the next scan and shows the year for timeline checks.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <strong>📷 Tabletop-Ready Camera Scanner</strong><br />
      CameraX + ML Kit (<code>FORMAT_QR_CODE</code> only) ignores neighboring cards outside the center reticle, adds tap-to-focus, pinch-to-zoom (up to 4×), a quick flashlight toggle, and a 5-second duplicate-scan cooldown.
    </td>
    <td width="50%" valign="top">
      <strong>🎧 Universal Music Links &amp; Share Sheet</strong><br />
      Handles Spotify track URLs, <code>spotify:track:</code> URIs, shortened redirects, direct YouTube / YouTube Music / Rockster QR cards, and Android <strong>Share → QR Music Bridge</strong> links—with automatic browser fallback.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <strong>🕒 Persistent Blurred History</strong><br />
      Past rounds stay blurred (API 31+) or masked behind placeholder bars (API 26–30) until individually tapped, persist safely in app-private storage across background kills, and reset cleanly with <strong>New game</strong>.
    </td>
    <td width="50%" valign="top">
      <strong>⌨️ Manual Card &amp; Link Fallback</strong><br />
      Scratched or glossy card? Tap the keyboard icon in the top bar to enter Hitster shorthand like <code>de 268</code> or <code>de/aaaa0015 3</code>, or paste any Hitster, Spotify, YouTube, or Rockster URL.
    </td>
  </tr>
</table>

---

## 🎮 How to Play

| 🎯 **Point & Scan** | 📳 **Flip on Haptic Tick** | 🔁 **Replay or Reveal** | ⌨️ **Share or Type** |
|:---|:---|:---|:---|
| Aim the center reticle at a Hitster card or music QR code. Toggle the flashlight in dim rooms. | As soon as you feel the short pulse, flip the card face-down—playback opens in YouTube Music. | Tap **Replay** without spoilers, or hold **Hold to Reveal** once guesses are locked in. | Share tracks from Spotify or type Hitster shorthand via the keyboard button for damaged cards. |

---

<a id="supported-formats"></a>

## 🔗 Supported Cards & Links

| Source | Example Input | Behavior |
|:---|:---|:---|
| **Hitster Original** | `www.hitstergame.com/de/00268` | Instant offline lookup, prefers official YouTube Music audio track (`MUSIC_VIDEO_TYPE_ATV`), falls back to verified catalog `videoId` |
| **Hitster Expansions & Nordics** | `www.hitstergame.com/de/aaaa0015/00003`<br />`www.hitstergame.com/de-aaaa0012/00237`<br />`app.hitsternordics.com/resources/songs/42` | Matches exact country + SKU (with cross-country SKU and regional deck fallbacks) |
| **Spotify Tracks & Redirects** | `open.spotify.com/track/...`<br />`spotify:track:...`<br />Shortened HTTP(S) redirect links | Walks up to 10 redirects safely, fetches OpenGraph / oEmbed metadata, and matches on YouTube Music |
| **YouTube & Rockster** | `music.youtube.com/watch?v=...`<br />`youtu.be/...`<br />`rockster.brettspiel.digital/?yt=...` | Opens the video ID directly in YouTube Music with optional oEmbed reveal metadata |
| **Manual Shorthand** | `de 268`, `de #268`, `de/aaaa0015 3` | Expands automatically to the matching Hitster card URL |

---

<a id="resolution-pipeline"></a>

## 🔀 Resolution Pipeline

<p align="center">
  <img src="assets/resolution-pipeline.svg" alt="QR Music Bridge Resolution Pipeline showing Hitster offline catalog and Spotify QR links converging into YouTube Music InnerTube search and direct playback" width="100%" />
</p>

| Component | Responsibility |
|:---|:---|
| **`HitsterUrlParser`** | Recognizes official `hitstergame.com` and `hitsternordics.com` card URLs (including scheme-less codes, locale aliases, hyphenated `<country>-<sku>`, and manual shorthand) without touching Cloudflare-protected web pages |
| **`GzipTsvHitsterCatalog`** | Lazily streams and caches [`app/src/main/assets/hitster_catalog.dat`](app/src/main/assets/hitster_catalog.dat) for instant title, artist, release year, and backup YouTube `videoId` lookups |
| **`DirectYouTubeUrlParser`** | Extracts 11-character video IDs from direct YouTube, YouTube Music, `youtu.be`, Shorts, and Rockster (`?yt=`) links |
| **`SpotifyUrlParser`** | Normalizes direct, scheme-less, localized (`/intl-xx/track/`), `play.spotify.com/track/`, `spotify:track:` URIs, and Share Sheet text payloads |
| **`OkHttpRedirectResolver`** | Walks HTTP redirect chains manually (up to 10 hops) and intercepts custom `spotify:track:` redirect headers |
| **`OkHttpSpotifyMetadataClient`** | Extracts track title, artist, and release year from Spotify OpenGraph meta tags, enriching or falling back via public `oEmbed` |
| **`OkHttpYouTubeMusicSearchClient`** | Queries YouTube Music's `WEB_REMIX` InnerTube endpoint (prioritizing official `MUSIC_VIDEO_TYPE_ATV` tracks), falling back to the catalog `videoId` or `music.youtube.com/search?q=` |
| **`JsonFileScanHistoryStore`** | Persists up to 100 recent scan entries atomically in app-private storage across background kills |
| **`PlaybackLauncher`** | Dispatches `ACTION_VIEW` to `com.google.android.apps.youtube.music`, falling back cleanly to the default browser |

---

## 📲 Install on Android

- Download the signed **`qr-music-bridge-v1.0.0.apk`** (`26 MB`) from [**GitHub Releases**](https://github.com/kullik01/qr-music-bridge-android-app/releases/latest) — or grab the debug build from the latest green [**Android CI**](https://github.com/kullik01/qr-music-bridge-android-app/actions/workflows/android-ci.yml) run.
- Transfer it to your **Android 8.0+** phone, allow installing from your file manager/browser if prompted, and tap to install.
- Upgrading from an older debug test build? Uninstall the debug app once before installing the signed release APK; future signed releases update in place.

---

<a id="development"></a>

## 🛠️ Development

| Area | Stack & Gates |
|:---|:---|
| **Language & UI** | Kotlin `2.1.20`, Jetpack Compose (`2025.05.00`), Material 3 (dark theme), lightweight custom `AppIcons` |
| **Camera & QR** | CameraX `1.4.2`, ML Kit Barcode Scanning `17.3.0` (`FORMAT_QR_CODE`), reticle filter, tap-to-focus & pinch-to-zoom |
| **Networking & Data** | OkHttp `4.12.0`, Kotlinx Serialization `1.8.1`, Kotlin Coroutines `1.10.2`, gzipped offline Hitster catalog |
| **Architecture** | Flat MVVM (`ScannerViewModel` + `StateFlow`), manual DI (`QrMusicBridgeApp`), pure-Kotlin JVM-testable pipeline |
| **Quality Gates** | Gradle `8.14.2`, **84** JVM unit tests (`JUnit 4`, `MockWebServer`, `coroutines-test`), Spotless (`ktfmt`), Android Lint (`warningsAsErrors`) |

<details>
<summary><strong>📁 Project Structure</strong></summary>

```text
app/src/main/java/com/qrmusicbridge/
├── domain/          # Immutable models, HitsterUrlParser, DirectYouTubeUrlParser & SpotifyUrlParser
├── data/            # GzipTsvHitsterCatalog, JsonFileScanHistoryStore, redirect walker, metadata & InnerTube search
├── camera/          # CameraX preview (tap-to-focus, pinch-to-zoom, torch) & ML Kit reticle-filtered analyzer
├── playback/        # YouTube Music ACTION_VIEW intent launcher with browser fallback
└── ui/              # Dark game-night theme, lightweight AppIcons, scanner HUD, hold-to-reveal, history & manual dialog
```

</details>

<details>
<summary><strong>⚡ Build & Test Locally</strong></summary>

- Prerequisite: **JDK 17–21** (for Gradle `8.14.2`) and **Android SDK Platform 35**.

```bash
# Offline Kotlin style & BSD 3-Clause license header verification
node .agents/skills/google-style-kotlin-velocity/scripts/check_style_and_headers.mjs

# Format & check Kotlin / Gradle sources via Spotless
./gradlew spotlessApply
./gradlew spotlessCheck

# Run Android Lint (zero-warning gate), unit tests, and assemble debug APK
JAVA_HOME="$HOME/.jdks/temurin-21.0.10" ./gradlew lintDebug testDebugUnitTest assembleDebug
```

</details>

<details>
<summary><strong>🚀 CI, Releases & Catalog Refresh</strong></summary>

- **Android CI** ([`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)) — Runs style/header checks, Spotless, Android Lint, all 84 unit tests, and debug APK upload on every push and pull request.
- **Release APK** ([`.github/workflows/release.yml`](.github/workflows/release.yml)) — Triggered on `v*` tags (e.g., `v1.0.0`); builds, signs with repository secrets (`ANDROID_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`), and publishes the APK to GitHub Releases.
- **Refresh Hitster Catalog** ([`.github/workflows/refresh-hitster-catalog.yml`](.github/workflows/refresh-hitster-catalog.yml)) — Manual `workflow_dispatch` workflow that rebuilds `hitster_catalog.dat` from upstream community playlists, runs unit tests, and opens a PR if new cards are found.

</details>

---

<a id="faq"></a>

## ❓ FAQ & Troubleshooting

<details>
<summary><strong>Do I need a Spotify account or any API keys?</strong></summary>

No. Physical Hitster cards resolve directly from the bundled offline catalog, Spotify track links use public OpenGraph / oEmbed metadata, and YouTube Music matching uses public InnerTube search—zero developer keys or Spotify login required.

</details>

<details>
<summary><strong>What happens if YouTube Music isn't installed?</strong></summary>

QR Music Bridge automatically falls back to opening the resolved `https://music.youtube.com/watch?v=...` link in your default web browser.

</details>

<details>
<summary><strong>Android blocked the APK install or warned about a conflicting signature</strong></summary>

Allow **"Install unknown apps"** for your file manager or browser when prompted. If you previously installed an older debug test build, uninstall it once before installing the signed release APK (`v1.0.0+`); future signed releases update cleanly in place.

</details>

<details>
<summary><strong>A brand-new Hitster expansion card isn't in the offline catalog yet</strong></summary>

Run the manual [**Refresh Hitster Catalog**](.github/workflows/refresh-hitster-catalog.yml) workflow from the GitHub Actions tab to rebuild `hitster_catalog.dat` from the latest MIT-licensed community dataset and open a pull request automatically.

</details>

---

## 📜 Code Style, License & Credits

- **Style Guide** — Official [Android / Google Kotlin Style Guide](https://developer.android.com/kotlin/style-guide) (4-space indentation, 100-column limit, braced control flow, ASCII-sorted explicit imports), enforced via [`.editorconfig`](.editorconfig), Spotless (`ktfmt("0.54").kotlinlangStyle()`), and [`.agents/skills/google-style-kotlin-velocity/SKILL.md`](.agents/skills/google-style-kotlin-velocity/SKILL.md).
- **License** — **BSD 3-Clause License**, Copyright (c) 2026, Hannah Kullik. Every source file carries [`config/license-header.txt`](config/license-header.txt); see [`LICENSE`](LICENSE) for full terms.
- **Third-Party Data** — The bundled offline Hitster card catalog is compiled from MIT-licensed community playlist datasets; see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and [`scripts/build_hitster_catalog.py`](scripts/build_hitster_catalog.py).

---

<div align="center">

<img src="assets/app-icon.png" alt="QR Music Bridge icon" width="40" />

**QR Music Bridge** — Spoiler-free music guessing game nights on YouTube Music.

[⬆️ Back to top](#top) · [Releases](https://github.com/kullik01/qr-music-bridge-android-app/releases/latest) · [BSD 3-Clause License](LICENSE)

</div>
