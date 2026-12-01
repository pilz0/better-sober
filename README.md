<div align="center">

<img src="play-store/feature-graphic-1024x500.png" width="720" alt="Better Sober — Private offline recovery journal" />

<p><strong>An offline, privacy-first Android recovery journal for tracking sobriety and building healthier habits — with zero network permissions.</strong></p>

<p>
  <a href="https://github.com/pilz0/better-sober/actions/workflows/build.yml"><img src="https://github.com/pilz0/better-sober/actions/workflows/build.yml/badge.svg" alt="Build and test" /></a>
  <a href="https://github.com/pilz0/better-sober/releases"><img src="https://img.shields.io/github/v/release/pilz0/better-sober?color=316951" alt="Latest release" /></a>
  <a href="COPYING"><img src="https://img.shields.io/badge/License-GPL--3.0-316951" alt="License: GPL-3.0" /></a>
  <img src="https://img.shields.io/badge/Android-12%2B%20(API%2031--37)-206678" alt="Android 12+ (API 31–37)" />
  <img src="https://img.shields.io/badge/Offline-No%20Internet%20Permission-316951" alt="100% Offline" />
</p>

<p>
  <a href="#screenshots">Screenshots</a> ·
  <a href="#features">Features</a> ·
  <a href="#privacy--security">Privacy &amp; security</a> ·
  <a href="#install">Install</a> ·
  <a href="#development">Development</a>
</p>

</div>

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/summary.png" width="240" alt="Summary screen showing active streak, milestone progress, SOS shortcut, and savings in Light theme" /><br />
      <strong>Summary</strong>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/sos.png" width="240" alt="SOS toolkit showing guided Box breathing exercise in Light theme" /><br />
      <strong>SOS Toolkit</strong>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/calendar.png" width="240" alt="Calendar tab with monthly check-ins and selected day details in Light theme" /><br />
      <strong>Calendar</strong>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/patterns.png" width="240" alt="Patterns panel with top triggers, urge resistance rate, 24-hour craving heatmap, and mood trends in Dark theme" /><br />
      <strong>Patterns &amp; Insights</strong>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/milestones.png" width="240" alt="Milestones tab with expanded stage reflection and upcoming milestone in Dark theme" /><br />
      <strong>Milestones</strong>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/workbook.png" width="240" alt="Offline workbook module with guided reflection prompts and saved responses in Dark theme" /><br />
      <strong>Workbook</strong>
    </td>
  </tr>
</table>

_Shown in Light and Dark themes with the Fern accent. Also includes AMOLED black, Material You dynamic color, and five accents (`Fern`, `Sea`, `Plum`, `Clay`, `Indigo`)._

</div>

## Features

- **Trackers & savings**: 35 built-in presets across 8 categories (_Alcohol_, _Nicotine_, _Cannabis_, _Opioids_, _Sedatives_, _Stimulants_, _Digital habits_, _Other habits_) plus custom habits. View a live streak clock (`Days`, `Hours`, `Minutes`, `Seconds`), current and lifetime savings (money, minutes, calories, and a custom unit), non-destructive streak resets that preserve history, and personal "Remember why" notes with local photos.
- **Daily check-ins & SOS toolkit**: Log morning pledges, evening reviews (mood, difficulty 1–5, triggers, activities, notes, photos), and urges. Use guided Box (4-4-4-4) and 4-7-8 breathing with haptic pacing, 10- or 15-minute urge surfing, and 5-4-3-2-1 grounding.
- **Calendar & pattern analytics**: Browse a monthly check-in calendar, top trigger counts, urge resistance ratio, a 24-hour local-time craving heatmap, mood and difficulty trends, 1-week to 5-year savings projections, and streak statistics (longest, average, total, and percent sober).
- **Milestones & withdrawal guides**: Follow a 21-step milestone ladder (`1h` to `10y`) with stage prompts and reflections, create custom time or savings goals, and review 8 category-specific withdrawal check-in guides.
- **Offline workbook & motivation**: Work through 6 guided modules (24 exercises), browse 120 offline motivation quotes across 3 packs (`Attention`, `Connection`, `Practice`), star favorites, and save personal quotes.
- **Widgets & local reminders**: Pin 3 Jetpack Glance home-screen widgets (_Single tracker_, _Tracker overview_, _Daily motivation_) and schedule local reminders (`Pledge`, `Review`, `Milestone`, `Motivation`) via inexact Android alarms (Android may defer delivery while the device is idle).

## Privacy & security

| Aspect                          | Implementation                                                                                                                                                                                                                                                                                                                                                              |
| ------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **No network access**           | Zero `INTERNET` or `ACCESS_NETWORK_STATE` permissions (enforced in CI, unit tests, and release APK verification); `allowBackup="false"`, `usesCleartextTraffic="false"`, and a strict `network_security_config.xml`.                                                                                                                                                        |
| **App lock & screen privacy**   | `FLAG_SECURE` blocks OS screenshots and recents previews. Optional 6–16 digit PIN (`PBKDF2-HMAC-SHA256`, 600,000 iterations) and biometric unlock re-lock automatically when backgrounded.                                                                                                                                                                                  |
| **Discreet mode**               | Redacts home-screen widget contents and reminder notification previews whenever app lock or discreet mode is enabled.                                                                                                                                                                                                                                                       |
| **Encrypted backups & exports** | Plain ZIP and password-protected ZIP (`AES-256-GCM` + `PBKDF2-HMAC-SHA256`, 600,000 iterations) export all 11 Room tables and local photos via the Android document picker. Restoring replaces the journal atomically inside a single database transaction after confirmation. CSV and A4 PDF reports are also supported; PIN and DataStore preferences stay on the device. |

## Install

Download a signed APK from [GitHub Releases](https://github.com/pilz0/better-sober/releases) (published with SLSA build provenance attestations for package `foo.pilz.bettersober`), or build from source below.

- **Supported Android versions**: Android 12 through 17 (API 31–37).

## Development

Open the repository root in Android Studio with **JDK 17**, **Android SDK Platform 37.1**, and **Build Tools 37.0.0**, or enter the pinned development shell with `nix develop`.

### Build

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease :app:bundleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/`. The release APK and AAB require your own signing key for distribution. On Windows, use `gradlew.bat` in place of `./gradlew`.

### Verify

```sh
python3 .github/scripts/invariants.py
./gradlew detektAll :app:lintDebug :app:lintRelease :app:testDebugUnitTest :app:testReleaseUnitTest :app:koverVerifyDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

The final command requires a connected Android device or emulator. The JVM suite also exercises onboarding, pledges, and urge logging under Robolectric. Checked-in Room schemas live in `app/schemas/`.

From a Git checkout with Nix flakes enabled:

```sh
nix fmt
nix run .#ai-sync
nix flake check
nix build .#apk
nix build .#aab
nix run .#verify
```

Regenerate `gradle.lock` after dependency changes:

```sh
nix develop -c nix run --inputs-from . gradle2nix -- -t assembleRelease,bundleRelease
```

### Architecture & release automation

- Pure Kotlin calculations and cryptography live in `domain`, Room owns journal tables and photos, DataStore owns device preferences, and the Compose UI observes Room flows with lifecycle-aware collection.
- GitHub Actions runs static checks, multi-locale/timezone unit tests, and artifact verification on pushes and pull requests. `.github/workflows/release.yml` signs release artifacts, publishes SLSA provenance, uploads to Google Play (`internal` and `alpha` tracks for `foo.pilz.bettersober`), and creates GitHub Releases when repository-owner environment secrets are configured.

## License & attribution

The Gradle wrapper, Nix lock, build tooling, and workflows were adapted from the GPL-licensed Freaklog Android project, revision `b0d6f7aeeecfbcb82293111b5f92a66260807140`. The journal implementation and offline content were written for Better Sober. See [`COPYING`](COPYING) for the GNU GPL version 3. [Upstream build infrastructure](https://github.com/pilz0/freaklog-android/tree/b0d6f7aeeecfbcb82293111b5f92a66260807140)
