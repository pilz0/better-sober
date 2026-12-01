# Security Policy

## Supported Versions

Only the latest release on [GitHub Releases](https://github.com/pilz0/better-sober/releases)
and the current `main` branch receive security updates.

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub issues,
pull requests, or discussions.**

Instead, report vulnerabilities confidentially through GitHub Private
Vulnerability Reporting:

1. Open a private security advisory at
   https://github.com/pilz0/better-sober/security/advisories/new.
2. Include the affected version, reproduction steps, affected component
   (e.g. PIN lock, biometric unlock, encrypted backup ZIP, Room restore
   validation, or CI/CD workflow), and expected impact.

Coordinated disclosure timelines:

- Initial acknowledgement within 7 days.
- Triage and severity assessment within 14 days.
- Fix or mitigation targeted within 90 days depending on severity.

## Security Architecture

Better Sober (`foo.pilz.bettersober`) is an offline-only Android recovery journal:

- **No network access**: `INTERNET` and `ACCESS_NETWORK_STATE` permissions are
  forbidden in the merged manifest and verified in CI, and
  `network_security_config.xml` disables cleartext traffic.
- **Device-bound data**: `allowBackup="false"` and `extraction_rules.xml`
  exclude app data from cloud backups and device-to-device transfers.
- **Cryptography**: App PIN records and encrypted backup archives (`BSG1`) derive
  256-bit keys with PBKDF2-HMAC-SHA256 (600,000 iterations) and encrypt with
  AES-256-GCM with header AAD. Strong biometric unlock binds an
  `AndroidKeyStore` AES-GCM key (`AUTH_BIOMETRIC_STRONG`).
- **Build and supply-chain verification**: Actions are SHA-pinned, workflows
  use deny-all default permissions and `harden-runner`, releases produce SLSA
  provenance attestations, and `gradle.lock` dependencies are scanned with
  CycloneDX + OSV-Scanner.
