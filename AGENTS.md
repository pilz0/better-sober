<!-- Generated from nix/ai/ by `nix run .#ai-sync`. Do not edit by hand. -->

# Better Sober development guide

## Development

Use JDK 17 and Android SDK 37.1. Open the project root in Android Studio or use the checked-in Gradle wrapper. Run `./gradlew :app:testDebugUnitTest detektAll :app:lintDebug` after Kotlin changes. Use `nix develop` for the pinned development shell.

## Repository overview

The application ID is `foo.pilz.bettersober`. Pure Kotlin calculations and cryptography live in `domain`. Room owns the journal and its photos. DataStore owns device preferences. The UI observes Room flows with lifecycle-aware collection.

Keep the merged manifest free of network permissions. Export every Room schema. Restore backups within a single database transaction. Run `nix run .#verify` to exercise the verification suite.
