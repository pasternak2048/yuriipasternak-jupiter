<p align="center"><img src="docs/launcher.png" width="96" height="96" alt="Jupiter Orbit app icon"></p>
<h1 align="center">Jupiter</h1>

Jupiter is an offline music player for Android 10 and later. Browse your own music by folder, artist, album or genre. Your playlists, listening history and playback position stay on your device. No account, ads or analytics.

<p align="center">
  <img src="docs/screenshots/player.png" width="24%" alt="Now playing with Orbit artwork and a matching particle spectrum">
  <img src="docs/screenshots/home.png" width="24%" alt="Home with a Continue Listening card and recently added albums">
  <img src="docs/screenshots/library.png" width="24%" alt="Light theme showing the local music library and mini-player">
  <img src="docs/screenshots/queue.png" width="24%" alt="Playback queue with the current track highlighted">
</p>

### Settings

<p align="center">
  <img src="docs/screenshots/settings.png" width="24%" alt="Settings overview with playback and appearance summaries and a visualization switch">
  <img src="docs/screenshots/playback.png" width="24%" alt="Playback settings with crossfade duration and gapless playback">
  <img src="docs/screenshots/appearance.png" width="24%" alt="Appearance settings for theme, language and accent color">
  <img src="docs/screenshots/scan.png" width="24%" alt="Scan the Music folder and choose additional folders">
</p>

*Captured on a Pixel 9a using sample tracks and original test artwork. Screenshots show the English interface.*

Jupiter supports English and Ukrainian. Choose **Settings → Appearance → Language** in Jupiter. System default follows Android language preferences and falls back to English. On Android 13 and later, choose a language for Jupiter in **Settings → Apps → Jupiter → Language**.

## Features

- **Orbit artwork** fills in missing covers across the library, player, queue and media notifications. The planet changes color subtly by album. Embedded artwork always takes priority.

- Watch the bass pulse along a glowing line while eight frequency bands shape particle peaks in album cover colors. The visualization uses decoded audio and needs no microphone access. Turn it off in Settings.

- Scan local music and selected folders. Play a folder in filename order.
- Search tracks and artists, save favorites and create playlists.
- Edit the queue, control background playback and resume where you stopped.
- Choose gapless playback or a 1–12 second crossfade. Crossfade takes priority when both are enabled.
- Switch between light and dark themes and choose an accent color.

Jupiter is in active development. [Audio validation](docs/audio-validation.md) is ongoing across formats and output devices.

Built by **Yurii Pasternak** with Kotlin, Jetpack Compose, Room, Hilt and Media3. See the [product scope](docs/product.md), [architecture](docs/architecture.md), [design](docs/design/DESIGN.md) and [implementation record](tasks/implementation.md).

## Build and verify

[GitHub Actions](https://github.com/pasternak2048/yuriipasternak-jupiter/actions/workflows/android.yml) builds a debug APK, runs JVM tests and checks lint on pushes and pull requests to `main` and manual runs. CI uses a temporary debug signing key.

### Releases

Download signed APKs from [GitHub Releases](https://github.com/pasternak2048/yuriipasternak-jupiter/releases). After a successful main build, push a version tag such as `v0.1.0`. The [release workflow](.github/workflows/release.yml) takes the version name from the tag and the version code from the workflow run number. It publishes the signed APK, generated notes and `jupiter-update.json` with the APK SHA-256 checksum. Tags like `v0.1.1.qa.1` and `v0.1.1.dev.1` create prereleases.

Signing uses repository secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Keep the original release key for future updates. The debug and release builds use different signatures.

Use Android Studio’s bundled JDK, the Android SDK with platform 37 and the checked-in Gradle wrapper. Set `ANDROID_HOME` or create a local `local.properties` with `sdk.dir`. Run from the repository root in PowerShell.

```powershell
.\gradlew.bat :app:assembleDebug :core:test testDebugUnitTest lintDebug
.\gradlew.bat :data-local:connectedDebugAndroidTest :ui-mobile:connectedDebugAndroidTest :playback:connectedDebugAndroidTest --no-parallel
.\gradlew.bat -PjupiterIsolatedTest :app:connectedDebugAndroidTest
.\gradlew.bat -PjupiterIsolatedTest "-Pandroid.testInstrumentationRunnerArguments.jupiterLibrary=8001" :app:connectedDebugAndroidTest
```

The connected tests need an unlocked Android device. The app test uses the same app with an isolated debug application ID so Gradle can remove it without disturbing an installed Jupiter library. Always include `-PjupiterIsolatedTest` for this test. Its document provider serves two silent WAV files. Default playback tests mute their own outputs. [Audio validation](docs/audio-validation.md) distinguishes decoded signal checks from calibrated route measurements.

To use the regular debug build, run `.\gradlew.bat :app:installDebug`, open Jupiter and start a manual scan. Grant audio access to scan the Music folder and its subfolders. Add other local folders explicitly if needed. Scanning and playback require no account or network service.
