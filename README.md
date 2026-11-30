# Better Sober

An offline Android journal for tracking recovery from substances and habits. Create a tracker, choose a start time, enter daily savings and record a reason to keep going. A reset closes the current streak and preserves earlier entries.

## Use the source ZIP with GitHub

Extract the ZIP into an empty folder. In GitHub Desktop, choose **File → Add local repository**, select that folder and follow the prompt to create a repository there. Review the files, commit them and choose **Publish repository**. The project includes hidden `.github` workflows and the Gradle wrapper.

With Git and the GitHub CLI installed and authenticated, run these commands from the extracted project folder to create a private repository under your own account.

```sh
git init -b main
git add .
git update-index --chmod=+x gradlew
git commit -m "Import Better Sober"
gh repo create better-sober --private --source=. --remote=origin --push
```

## Build

Open the root in Android Studio with JDK 17, Android SDK Platform 37.1 and Build Tools 37.0.0. The app supports API 31 through 37. The first build downloads dependencies.

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease :app:bundleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/`. The release APK and AAB need your signing key for distribution. On Windows, use `gradlew.bat` in place of `./gradlew`.

## Journal and privacy

- Summary shows the active streak, personal reasons, local photos and lifetime savings. Open **All trackers** to add a tracker.
- SOS includes an urge log, guided breathing, timed urge surfing and grounding. Milestones includes personal goals, reflections and category-specific check-ins.
- Calendar shows check-ins, triggers, hourly patterns and streak history. Workbook includes 24 exercises, daily motivation and personal quotes.
- Settings controls appearance, reminders, the PIN and biometric lock. Reminders use inexact Android alarms. Android may defer delivery while the device is idle.
- Plain ZIP and password-protected ZIP backups contain all journal tables and their photos. Pick a destination with the Android document picker. Restore asks for confirmation before replacing the journal. Credentials and device preferences stay on the device.
- The PIN gates the app interface. Password-protected exports use PBKDF2-HMAC-SHA256 and AES-256-GCM. Widget and notification previews redact details when the lock or discreet mode is enabled.

## Verify

```sh
python3 .github/scripts/invariants.py
./gradlew detektAll :app:lintDebug :app:lintRelease :app:testDebugUnitTest :app:testReleaseUnitTest :app:koverVerifyDebug :app:assembleDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
```

The last command requires a connected Android device or emulator. The JVM suite also exercises the onboarding, pledge and urge-log flow under Robolectric. The checked-in Room schema is in `app/schemas`.

From a Git checkout with Nix flakes enabled, use `nix fmt`, `nix run .#ai-sync`, `nix flake check`, `nix build .#apk`, `nix build .#aab` and `nix run .#verify`. Regenerate the release dependency lock after dependency changes.

```sh
nix develop -c nix run --inputs-from . gradle2nix -- -t assembleRelease,bundleRelease
```

## Release automation

The Actions workflows build and test pull requests and pushes. The release workflow uses validated artifacts from this repository. Configure the GitHub environments and secrets referenced in `.github/workflows/release.yml` for signing, R2 storage and Google Play. The Play application ID is `foo.pilz.bettersober`. Release signing and publication require repository-owner credentials.

## License and attribution

The Gradle wrapper, Nix lock, build tooling and workflows were adapted from the GPL-licensed Freaklog Android project, revision `b0d6f7aeeecfbcb82293111b5f92a66260807140`. The journal implementation and offline content were written for Better Sober. See `COPYING` for the GNU GPL version 3. [Upstream build infrastructure](https://github.com/pilz0/freaklog-android/tree/b0d6f7aeeecfbcb82293111b5f92a66260807140)
