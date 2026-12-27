# QR Music Bridge — Implementation Plan

**Goal:** Build a native Android app in Kotlin that scans QR codes from music guessing games (e.g., Hitster and custom Spotify QR cards) and plays the matched track in YouTube Music without spoiling the song title, artist, or album art.

**Architecture:** Single-module Gradle Kotlin DSL Android app (`com.qrmusicbridge`) using clean MVVM (`ViewModel` + `StateFlow`) with Jetpack Compose and dark-default Material 3. All URL parsing, redirect following, Spotify metadata enrichment, and YouTube Music InnerTube lookup live in pure Kotlin classes isolated from Android APIs so they can be unit tested directly on the JVM.

**Tech Stack:** Kotlin `2.1.20`, Jetpack Compose (`compose-bom:2025.05.00`), Material 3, CameraX `1.4.2`, ML Kit Barcode Scanning `17.3.0` (`FORMAT_QR_CODE` only), OkHttp `4.12.0`, Kotlinx Serialization `1.8.1`, Kotlin Coroutines `1.10.2`, JUnit 4 + `MockWebServer` + `kotlinx-coroutines-test`.

---

## 1. Project Structure

Single-module Gradle Kotlin DSL Android project (`com.qrmusicbridge`) with clean MVVM separation so all URL parsing, redirect following, and API resolution live in pure Kotlin classes testable on the JVM without Android dependencies.

```text
qr-music-bridge-android-app/
├── gradle/
│   ├── libs.versions.toml                  # Version catalog (AGP, Kotlin, Compose, CameraX, ML Kit, OkHttp, etc.)
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties       # Gradle 8.11.1
├── gradlew / gradlew.bat
├── settings.gradle.kts
├── build.gradle.kts                        # Root plugin declarations (apply false)
├── gradle.properties
├── .gitignore                              # Updated with Android/Gradle ignores (.gradle/, build/, local.properties, etc.)
└── app/
    ├── build.gradle.kts                    # minSdk 26, targetSdk 35, compileSdk 35, Compose + Serialization
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml         # CAMERA permission, <queries> for YouTube Music & browsers, network security config
        │   ├── res/
        │   │   ├── values/strings.xml
        │   │   ├── values/themes.xml
        │   │   ├── values/colors.xml
        │   │   ├── drawable/ic_launcher_foreground.xml
        │   │   ├── mipmap-anydpi-v26/ic_launcher.xml / ic_launcher_round.xml
        │   │   └── xml/network_security_config.xml  # Allows cleartext HTTP redirect hops (e.g. physical Hitster cards)
        │   └── java/com/qrmusicbridge/
        │       ├── QrMusicBridgeApp.kt             # Lightweight manual DI container (OkHttpClient, repositories)
        │       ├── MainActivity.kt                 # Edge-to-edge dark Compose host + PlaybackLauncher wiring
        │       ├── domain/
        │       │   ├── model/
        │       │   │   └── TrackModels.kt          # SpotifyTrack, SpotifyTrackMetadata, MatchSource, ResolvedTrack, ResolutionResult, ScanHistoryEntry
        │       │   └── parser/
        │       │       └── SpotifyUrlParser.kt     # Parses open.spotify.com/track/*, /intl-xx/track/*, spotify:track:*
        │       ├── data/
        │       │   ├── HttpConfig.kt               # Shared User-Agent and kotlinx.serialization Json instance
        │       │   ├── RedirectResolver.kt         # Interface + OkHttpRedirectResolver (manual hop walker)
        │       │   ├── SpotifyMetadataClient.kt    # Spotify OpenGraph (og:title/og:description) + oEmbed enrichment
        │       │   ├── YouTubeMusicSearchClient.kt # InnerTube WEB_REMIX search client + watch/search URL builders
        │       │   └── TrackResolverRepository.kt  # Orchestrates parse -> redirect -> metadata -> InnerTube -> fallback
        │       ├── camera/
        │       │   ├── QrCodeAnalyzer.kt           # CameraX ImageAnalysis.Analyzer using ML Kit FORMAT_QR_CODE
        │       │   └── CameraPreview.kt            # Compose wrapper for CameraX PreviewView + torch toggle + lifecycle binding
        │       ├── playback/
        │       │   └── PlaybackLauncher.kt         # ACTION_VIEW targeting com.google.android.apps.youtube.music -> browser fallback
        │       └── ui/
        │           ├── theme/
        │           │   └── Theme.kt                # Low-light dark game-night palette + Material 3 theme
        │           └── scanner/
        │               ├── ScannerViewModel.kt     # ScannerUiState, ScannerEvent, debounce, spoiler-safe state, history & reveal logic
        │               ├── ScannerScreen.kt        # Full-screen camera, reticle, torch, snackbar, post-scan controls
        │               ├── CameraPermissionGate.kt # Runtime permission request + settings fallback
        │               ├── RevealHoldButton.kt     # Press-and-hold (with accessibility tap-confirm) spoiler reveal control
        │               └── ScanHistorySheet.kt     # ModalBottomSheet with masked/blurred titles + per-row tap-to-reveal & replay
        └── test/java/com/qrmusicbridge/
            ├── domain/parser/SpotifyUrlParserTest.kt
            ├── data/OkHttpRedirectResolverTest.kt
            ├── data/SpotifyMetadataClientTest.kt
            ├── data/YouTubeMusicSearchClientTest.kt
            ├── data/TrackResolverRepositoryTest.kt
            └── ui/scanner/ScannerViewModelTest.kt
```

---

## 2. Gradle Dependencies & Build Configuration

All versions below are verified compatible with **`compileSdk = 35`**, **`targetSdk = 35`**, and **`minSdk = 26`** (avoiding late-2026 Compose/Core releases that force `compileSdk 36/37`).

| Category | Artifact / Plugin | Version |
|---|---|---|
| Build Toolchain | Gradle Wrapper / AGP | `8.11.1` / `8.9.1` |
| Language & Plugins | Kotlin, Compose Compiler (`org.jetbrains.kotlin.plugin.compose`), `kotlinx.serialization` | `2.1.20` |
| Compose UI | `androidx.compose:compose-bom` (`ui`, `material3`, `material-icons-extended`, `ui-tooling-preview`) | `2025.05.00` |
| AndroidX Core / Lifecycle | `core-ktx:1.15.0`, `activity-compose:1.10.1`, `lifecycle-runtime-compose:2.8.7`, `lifecycle-viewmodel-compose:2.8.7` | — |
| CameraX | `camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view` | `1.4.2` |
| QR Scanning | `com.google.mlkit:barcode-scanning` (configured for `Barcode.FORMAT_QR_CODE` only) | `17.3.0` |
| Networking & JSON | `com.squareup.okhttp3:okhttp:4.12.0`, `org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1` | — |
| Concurrency | `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2` | — |
| Unit Testing | `junit:4.13.2`, `kotlinx-coroutines-test:1.10.2`, `com.squareup.okhttp3:mockwebserver:4.12.0` | — |

### Environment Notes
- Default `java` on this machine is **OpenJDK 25**, while **Java 21** is also installed at `/usr/lib64/jvm/java-21-openj9-21`. Gradle 8.11.1 supports up to Java 21 (not 25), so during build/verification run Gradle with `JAVA_HOME=/usr/lib64/jvm/java-21-openj9-21` (and Java 17 JVM target for Android bytecode).
- `ANDROID_HOME` and common Android SDK locations will be checked before running `./gradlew`.

---

## 3. URL Resolution Pipeline

```mermaid
flowchart TD
    A["QR Payload (ML Kit)"] --> B{"SpotifyUrlParser"}
    B -- "open.spotify.com/track/ID or spotify:track:ID" --> E["Canonical Spotify Track URL"]
    B -- "http:// or https:// URL (e.g. Hitster / shortener)" --> C["OkHttpRedirectResolver<br/>(manual hops, max 10, stops on spotify: or track URL)"]
    B -- "Other text / non-URL" --> X["InvalidMusicLink -> Snackbar & resume"]
    C -- "Resolved to Spotify track" --> E
    C -- "Non-Spotify final URL or loop" --> X
    E --> F["Step 1: SpotifyMetadataClient<br/>GET open.spotify.com/track/{id} (og:title + og:description)<br/>+ fallback/enrich via open.spotify.com/oembed"]
    F -- "Metadata failed" --> J["NetworkError -> Snackbar & resume"]
    F -- "title + artist" --> G["Step 2: YouTubeMusicSearchClient<br/>POST music.youtube.com/youtubei/v1/search<br/>(WEB_REMIX context, Songs filter)"]
    G -- "videoId found" --> H["ResolvedTrack (Direct YTM)<br/>https://music.youtube.com/watch?v={videoId}"]
    G -- "No match / error" --> I["Step 3: Search Fallback<br/>https://music.youtube.com/search?q={encoded_query}"]
    H --> K["PlaybackLauncher<br/>ACTION_VIEW -> YouTube Music -> Browser fallback"]
    I --> K
```

### Key Design Details

1. **`SpotifyUrlParser`**:
   - Accepts `https://open.spotify.com/track/{id}`, localized paths like `https://open.spotify.com/intl-de/track/{id}`, `play.spotify.com/track/{id}`, query parameters (`?si=...`), and `spotify:track:{id}` URIs.
   - Normalizes all matches to `https://open.spotify.com/track/{id}`.
   - Rejects non-track Spotify URLs (playlists, albums, artists, episodes, shows) and arbitrary text as `InvalidMusicLink`.

2. **`OkHttpRedirectResolver`**:
   - Configured with `followRedirects(false)` and `followSslRedirects(false)`, stepping manually up to 10 hops using `GET` (closing the body immediately, since many shorteners reject `HEAD`).
   - Stops immediately as soon as any `Location` header is a `spotify:track:` URI or `open.spotify.com/track/` URL—avoiding OkHttp failures on custom URI schemes.
   - Resolves relative `Location` headers cleanly via `response.request.url.resolve(location)`.
   - `network_security_config.xml` permits cleartext HTTP so physical Hitster cards (which often encode `http://www.hitstergame.com/<lang>/<id>`) can follow their initial redirect hop before upgrading to HTTPS.

3. **`SpotifyMetadataClient`**:
   - Primary fetch: `GET https://open.spotify.com/track/{id}` and parse OpenGraph meta tags (`og:title`, `music:musician_description`, `og:description`) with HTML entity decoding so both song title and artist are extracted.
   - Enriches or falls back to Spotify's public oEmbed endpoint (`GET https://open.spotify.com/oembed?url=<encoded_url>`) if the track page fails or is missing title/artist.

4. **`YouTubeMusicSearchClient`**:
   - Sends `POST https://music.youtube.com/youtubei/v1/search?prettyPrint=false` with `WEB_REMIX` client context and Songs filter params (`EgWKAQIIAWoMEAMQBBAJEAoQBRAV`).
   - Prioritizes official song matches (`MUSIC_VIDEO_TYPE_ATV`) inside `musicShelfRenderer` and `musicCardShelfRenderer` to extract the top `videoId`.
   - Direct playback URL: `https://music.youtube.com/watch?v={videoId}`.
   - Fallback URL if InnerTube fails or returns no `videoId`: `https://music.youtube.com/search?q=<encoded_query>`.

5. **`PlaybackLauncher`**:
   - Sends `Intent(Intent.ACTION_VIEW, uri)` with `setPackage("com.google.android.apps.youtube.music")`.
   - On `ActivityNotFoundException`, retries the same `ACTION_VIEW` intent without a package restriction so the default browser opens cleanly.
   - Declares `<queries>` in `AndroidManifest.xml` for Android 11+ package visibility.

---

## 4. Spoiler-Free Game Night UX

- **Dark Theme Default**: Deep low-light surfaces (`#0E1014`) with muted high-contrast controls so the phone does not glare at the table.
- **Full-Screen Scanner & Reticle**:
  - Edge-to-edge CameraX preview with a dimmed scrim and centered square scan reticle whose border reflects state (idle, resolving spinner, launched pulse).
  - Top bar: Flashlight toggle (shown/enabled when hardware flash is available) and History button with scan count badge.
  - Runtime camera permission gate with clear rationale and a direct "Open Settings" action if permanently denied.
- **Automatic Debounce**:
  - While a QR code is resolving, or while the history sheet / reveal dialog is open, incoming frames are ignored.
  - After scanning a card, the same QR value is suppressed for a 5-second cooldown (or until a different card is scanned), preventing accidental double launches when holding a card in front of the lens.
- **Zero-Spoiler Post-Scan State**:
  - Neither the scanner overlay nor the post-scan confirmation card ever displays song title, artist, album art, or track URL by default—only neutral status text (e.g., *"Track sent to YouTube Music"* / *"Opened search in YouTube Music"*), a **Replay** button (re-launches without revealing), and a **Reveal Last Song** button.
- **Protected "Reveal Last Song"**:
  - Press-and-hold button (~1.2s circular progress fill) so passing the phone around cannot accidentally spoil the track, with an accessible tap-and-confirm dialog fallback for TalkBack/switch users.
  - Automatically re-hides as soon as the next card is scanned (or when the user taps **Hide**).
- **Compact Scan History Sheet**:
  - Modal bottom sheet listing recent scans (`Scan #N · HH:mm · Direct match / Search fallback`).
  - Titles/artists remain hidden by default—rendered with `Modifier.blur(12.dp)` on API 31+ and a frosted masked pill on API 26–30 (since `Modifier.blur` requires Android 12+).
  - Tapping a single row toggles reveal for that entry only; each row also has a **Replay** icon to relaunch playback without revealing the track.
- **Non-Blocking Error Handling**:
  - Invalid QR codes and transient network errors surface in a Material 3 `SnackbarHost` and immediately resume scanning.

---

## 5. Verification & Unit Test Plan

Pure JVM unit tests (JUnit 4 + `MockWebServer` + `kotlinx-coroutines-test`):

1. `SpotifyUrlParserTest` — direct `open.spotify.com/track/...`, localized `/intl-de/track/...`, query params, `spotify:track:` URIs, rejection of albums/playlists/artists/arbitrary text.
2. `OkHttpRedirectResolverTest` — single/multi-hop 301/302 redirect chains (Hitster-style URL → Spotify track), relative `Location` headers, `spotify:track:` redirect targets, max-hop loop protection, non-music final URLs.
3. `SpotifyMetadataClientTest` — `og:title` + `og:description` parsing (including `"Listen to ... on Spotify."` and HTML entities), fallback to Spotify oEmbed JSON, enrichment when artist is missing, and error handling when both fail.
4. `YouTubeMusicSearchClientTest` — InnerTube `WEB_REMIX` JSON fixtures for `musicShelfRenderer` song hit (`MUSIC_VIDEO_TYPE_ATV`), `musicCardShelfRenderer` top-result hit, empty result returning `null`, and HTTP 429/500 error handling.
5. `TrackResolverRepositoryTest` — end-to-end resolution pipeline orchestration (direct YTM `watch?v=...`, InnerTube empty -> `search?q=...` fallback, invalid QR, metadata error).
6. `ScannerViewModelTest` — duplicate-scan debounce, default spoiler-free state, reveal/re-hide behavior, replay without revealing, and masked history entries.

### Build & Test Command

```bash
JAVA_HOME=/usr/lib64/jvm/java-21-openj9-21 ./gradlew testDebugUnitTest assembleDebug
```
