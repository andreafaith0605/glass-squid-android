# Hayag LT8 Milestone 5 — Release Preparation

## Status

**Release-signed Android App Bundle (AAB) generated and verified locally on 2026-12-18.** The application identity, SDK range, and version were preserved unchanged, signing keys and credentials are excluded from version control and referenced dynamically via environment variables or ignored `local.properties`, and `:app:bundleRelease` succeeded with a verified signature.

**Publication boundary:** This AAB has **not** been uploaded or published to Google Play or any distribution channel. Share or upload only after explicit team and instructor approval.

## Preserved application identity and toolchain

| Setting | Value |
|---|---|
| Application name | Hayag |
| Application ID / namespace / package | `com.vsudcst.hayag` |
| `versionCode` / `versionName` | `1` / `1.0` |
| `minSdk` / `targetSdk` / `compileSdk` | `26` / `37` / `37` |
| Gradle wrapper / AGP / Kotlin | `9.6.0` / `9.5.3` / `2.4.21` |
| Gradle daemon JDK | Oracle JDK 25 |
| Release optimization | Enabled (`androidx.**`, `kotlin.**`, `kotlinx.**`) |

## Signing configuration and secret protection

- **`.gitignore` exclusions:** `/android/app/`, `*.p12`, `*.jks`, `*.keystore`, `*.pem`, `keystore.properties`, `signing.properties`, `/app/release/`, `*.aab`, and `local.properties` are excluded and verified via `git check-ignore -v`.
- **Dynamic credential references (`app/build.gradle.kts`):** `signingConfigs.create("release")` reads signing settings dynamically (never hardcoded):
  - `HAYAG_RELEASE_STORE_FILE` env var or `RELEASE_STORE_FILE` in `local.properties` (defaults to `android/app/release-key.p12`)
  - `HAYAG_RELEASE_STORE_PASSWORD` env var or `RELEASE_STORE_PASSWORD` in `local.properties`
  - `HAYAG_RELEASE_KEY_PASSWORD` env var or `RELEASE_KEY_PASSWORD` in `local.properties`
  - `HAYAG_RELEASE_KEY_ALIAS` env var or `RELEASE_KEY_ALIAS` in `local.properties` (defaults to `release`)
- **Upload keystore & certificate (local only, never committed):**
  - Keystore: `android/app/release-key.p12` (PKCS12, RSA 2048-bit, alias `release`)
  - Exported public certificate: `android/app/upload_certificate.pem`
  - Public certificate subject: `CN=Kyle Letigio, OU=Hayag Dev Team, O=VSU DCST, L=Baybay City, ST=Leyte, C=PH`
  - Public certificate validity: `2026-12-18` to `2054-05-05`
  - Public certificate SHA-256 fingerprint: `EB:AE:53:71:5A:A3:B3:4D:1C:B2:DD:69:0D:C6:DB:89:E2:C9:B9:90:77:05:6D:BA:79:93:A5:7A:3D:FE:B4:A4`

## Release artifact verification (2026-12-18)

Command:
```powershell
.\gradlew.bat :app:bundleRelease
```

| Field | Verified Value |
|---|---|
| Build result | `BUILD SUCCESSFUL` (`:app:lintVitalRelease`, `:app:minifyReleaseWithR8`, `:app:packageReleaseBundle`, `:app:signReleaseBundle`, `:app:bundleRelease`) |
| AAB output path | `app/build/outputs/bundle/release/app-release.aab` |
| File size | `8,056,309` bytes (~7.68 MiB) |
| **AAB SHA-256 checksum** | `8AD3B1F6E9B493544F5FFDD4884AB8C5478CE4F55D67D0CA093C795954D12636` |
| Signature verification (`jarsigner -verify -certs`) | `jar verified.` (self-signed upload certificate; expected for Play App Signing upload keys) |

## Release notes — Hayag v1.0 (`versionCode 1`)

- **Google Sign-In & Supabase Session Persistence:** Credential Manager explicit button sign-in (`GetSignInWithGoogleOption`) with Google ID-token exchange, safe error categorization, session restoration, single-refresh 401 replay, and local sign-out.
- **Authorized Account Resolution & Organization Selection:** Implements API Contract v1.5 (`GET /api/auth/me`, explicit `POST /api/auth/session`, paginated `GET /api/organizations`) with loading, empty (`PendingMembership`), invalid/conflict/denied, retry, and accessibility states.
- **Hayag Branding & Material 3 UI:** Ocean Teal / Warm Sand / Slate light and dark themes aligned with the Hayag web design system, Hayag vector logo and adaptive launcher icons, responsive card layout, and ≥48dp tap targets.
- **Reliability & Security Hardening (Milestone 4):** `HayagViewModel` preserves sign-in and organization state across configuration changes, `android:allowBackup="false"` plus explicit backup/device-transfer exclusions protect persisted auth storage, and release builds enforce HTTPS-only `HAYAG_API_BASE_URL`.

## Known issues and pre-publication gates

1. **HTTPS backend configuration for release builds:** Release builds strip non-HTTPS `HAYAG_API_BASE_URL` values; before distributing for live internal testing, rebuild with the approved hosted HTTPS Hayag API origin configured in `local.properties` (otherwise the app safely shows *"The Hayag server is not configured on this build."*).
2. **Hosted database & API deployment gate:** SQL migrations `v1.0.2.sql` and `v1.0.3.sql` and the Flask endpoints (`POST /api/auth/session`, `GET /api/auth/me`, live `GET /api/organizations`) have been verified locally only and require separate team/owner approval before hosted deployment.
3. **Core slice scope:** This release implements the authorized authentication, account-resolution, and organization-selection slice. Inner organization modules (dashboard, categories, transactions, receipts, audit history, CSV export, and fines) are scheduled for subsequent milestones.
4. **Target API 37 emulator & HyperOS physical-device test-APK policy:** Automated QC verified API 26 (`minSdk`) small/tablet profiles and API 35 phone/upgrade profiles; API 37 emulator execution was skipped due to local C: drive space, and HyperOS Android 16 blocked `-g` test-APK installs.
5. **Upload approval required:** Do not upload `app-release.aab` or `upload_certificate.pem` to Google Play Console without team approval. Keep `android/app/release-key.p12` and its password backed up securely outside version control.
