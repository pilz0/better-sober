## Repository overview

The application ID is `foo.pilz.bettersober`. Pure Kotlin calculations and cryptography live in `domain`. Room owns the journal and its photos. DataStore owns device preferences. The UI observes Room flows with lifecycle-aware collection.

Keep the merged manifest free of network permissions. Export every Room schema. Restore backups within a single database transaction. Run `nix run .#verify` to exercise the verification suite.
