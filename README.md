![QR Music Bridge](assets/qr-music-bridge-banner.png)

# QR Music Bridge

Android app (Kotlin, Jetpack Compose, Material 3) that scans Spotify or redirect-based QR codes from music guessing games (such as Hitster)—or accepts shared Spotify track links from the Android Share Sheet—and plays the matched track in **YouTube Music** without spoiling the song title, artist, or album art.

## Architecture

- **Simple, flat MVVM** (`ScannerViewModel` + `StateFlow`), with lightweight manual DI in `QrMusicBridgeApp.kt` and zero heavy icon/DI dependencies (`AppIcons.kt`).
- **Pure Kotlin URL pipeline** (fast JVM unit tests, no Android runtime needed):
    1. `SpotifyUrlParser` — parses direct, localized (`/intl-xx/track/`), `play.spotify.com/track/`, `spotify:track:`, and shared plain-text links.
    2. `OkHttpRedirectResolver` — follows HTTP redirects manually (up to 10 hops) and catches `spotify:track:` targets cleanly.
    3. `OkHttpSpotifyMetadataClient` — extracts title/artist via OpenGraph (`og:title`, `music:musician_description`, `og:description`), falling back/enriching via Spotify oEmbed.
    4. `OkHttpYouTubeMusicSearchClient` — queries YouTube Music InnerTube (`WEB_REMIX`, Songs filter with unfiltered retry) for a direct `watch?v=` URL, falling back to `music.youtube.com/search?q=`.
- **Spoiler-free game-night UX**: dark-default theme, instant haptic tick on QR capture, press-and-hold reveal (with accessible confirm dialog), automatic re-hide on next scan, blurred/masked history rows, and `ACTION_SEND` Spotify Share Sheet support.

## Developer Workflow

```bash
# Check Android / Google Kotlin style & BSD 3-Clause license headers offline
node .agents/skills/google-style-kotlin-velocity/scripts/check_style_and_headers.mjs

# Format & verify via Spotless (requires Gradle + Android SDK)
./gradlew spotlessApply
./gradlew spotlessCheck

# Run Android Lint, unit tests, and build debug APK (Gradle 8.11.1 requires JDK 17–21)
JAVA_HOME="$HOME/.jdks/temurin-21.0.10" ./gradlew lintDebug testDebugUnitTest assembleDebug
```

## Code Style & License

- **Style**: Official Android / Google Kotlin Style Guide (4-space indent, 4-space continuation, 100-column max, braced `if`/`else`/`for`/`while` statements, ASCII-sorted explicit imports). Configured in [`.editorconfig`](.editorconfig), `kotlin.code.style=official`, and Spotless (`ktfmt("0.54").kotlinlangStyle()`).
- **Skill**: See [`.agents/skills/google-style-kotlin-velocity/SKILL.md`](.agents/skills/google-style-kotlin-velocity/SKILL.md).
- **License**: BSD 3-Clause — Copyright (c) 2026, Hannah Kullik. See [`LICENSE`](LICENSE) and [`config/license-header.txt`](config/license-header.txt).
