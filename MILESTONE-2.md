# Hayag LT8 Milestone 2 — Project Foundation

## Status

**Project foundation verified.** The existing Hayag Android application is configured with its established identity and pinned build toolchain, launches the Google sign-in flow already implemented in this project, and restores the existing Supabase authenticated session after a process restart on the connected physical device. The debug build and local unit tests pass. Android instrumentation tests compile, but could not be installed on the connected device due to a device permission restriction (details below).

This milestone record follows the official CSIT 105 LT8 Module 4, Learning Task 8, Procedure 5, Milestone 2 (Project Foundation). The instructor PDF's later application-development, quality-control, and release-preparation procedures remain separate. The Android app bundle and release signing requirements belong to LT8 Milestone 5 and were not attempted here.

## Project foundation

| Setting | Current project value |
|---|---|
| Existing application | Hayag; existing repository retained |
| Application ID / namespace / Kotlin package | `com.vsudcst.hayag` |
| Gradle wrapper | 9.6.0 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin plugins | 2.4.21 for serialization and Compose compiler; AGP built-in Kotlin is used without `org.jetbrains.kotlin.android` |
| Gradle daemon JDK | Oracle JDK 25 (`toolchainVendor=ORACLE`) |
| `compileSdk` / `targetSdk` | 37 / 37 |
| `minSdk` | 26 |
| Java source/target compatibility | 11 |
| Build configuration | Kotlin DSL; version catalog in `gradle/libs.versions.toml` |
| Internet permission | Declared in the source manifest |

The app reads `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, and `GOOGLE_WEB_CLIENT_ID` from ignored root `local.properties`. Gradle validates the Supabase URL and publishable-key shape before generating `BuildConfig`. Values are deliberately omitted from this document. The publishable key is client configuration; a Supabase service-role key must never be placed in Android.

## Current Android implementation and journey boundary

| Concern | Existing implementation |
|---|---|
| Entry point | `app/src/main/java/com/vsudcst/hayag/MainActivity.kt` hosts the Compose screen |
| Screen and visible states | `app/src/main/java/com/vsudcst/hayag/ui/MainScreen.kt`: session restoration, ready, signing in, authenticated, cancelled, and safe failure states |
| State holder | Activity-owned Compose state; Supabase Auth `sessionStatus` is collected in the Activity lifecycle scope |
| Credential and auth operation | Google Credential Manager obtains a Google ID token; the existing flow exchanges it with Supabase Kotlin Auth using a nonce. A Google ID token is not used as the Flask bearer token. |
| Session persistence | Supabase Auth storage auto-load and auto-save remain enabled; automatic background refresh and Auth lifecycle callbacks remain disabled. No parallel token-storage mechanism was added. |
| Backend/data functions | No Flask request or product-data repository is called by this Android flow. |
| Backend endpoint | None used by Android in this milestone. No endpoint or response format was invented. |
| Tests | `app/src/androidTest/java/com/vsudcst/hayag/ui/MainScreenTest.kt` covers the Compose states; `app/src/test/java/com/vsudcst/hayag/ExampleUnitTest.kt` is the local unit test. |

The verified user-visible outcome is the Supabase-authenticated state. It does not establish Hayag account resolution, eligibility, organization membership, or authorization. Those outcomes depend on the v1.5 API contract and its still-gated database resolver. Do not treat Google sign-in as automatic Hayag access or administrator approval.

The previously selected MVP journey continues from Google sign-in to account access and active-organization selection (or the no-organization state). That latter portion is **not implemented**: the contract's `/api/auth/session`, `/api/auth/me`, and authorized organization-list flow are not available as a verified Android API path, and account resolution remains separately gated. The Android work documented here does not substitute local client checks for those server decisions.

## Session restoration evidence

**Physically tested: yes.** On 2026-12-17, an Android 14 device had an existing authenticated Hayag session. I force-stopped and relaunched `com.vsudcst.hayag` without clearing application data. After relaunch, the app displayed its authenticated-state label; the Google sign-in label and session-restoration loading label were absent. The check inspected only these UI-state labels and did not record account information, tokens, credentials, or a device identifier. This verifies restoration for the existing locally persisted session on this device; it does not verify restoration after reinstall/data clearing, token refresh, or a different device/API profile.

## Build and test path

Run from this repository with the configured Oracle JDK 25 and local Gradle cache:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:compileDebugAndroidTestKotlin
.\gradlew.bat :app:connectedDebugAndroidTest
```

Validation on 2026-12-17:

- `:app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin` — **BUILD SUCCESSFUL**. One local unit test passed; Android UI test source compiled.
- `:app:connectedDebugAndroidTest` — Gradle printed **BUILD SUCCESSFUL**, but the instrumentation test did **not** execute. Installation of `app-debug-androidTest.apk` was rejected by Android with `SecurityException` because the device/shell lacks `android.permission.INSTALL_GRANT_RUNTIME_PERMISSIONS`. The generated result reports 0 tests. Treat this as an environment-blocked test, not a passing UI test.
- Physical session restoration — **passed** by the force-stop/relaunch procedure above; this was a manual device check, not an automated test.

The instrumented UI suite can be executed after arranging an approved device/emulator test environment that permits installation of the test APK. No permission, device configuration, or app data was changed as part of this verification.

## Assumptions, drift, risks, and unresolved decisions

- **Instructor/project scope:** LT8 Milestone 2 establishes and documents the existing project foundation. Google authentication was already implemented and was preserved; this work did not rebuild it. The later LT8 Milestone 3 requires a complete product journey with a product outcome and broader failure/retry/accessibility evidence; that work is not claimed complete.
- **Contract alignment:** The API contract is v1.5 (team-approved direction with verification and implementation gates). It does not itself authorize endpoint or database implementation. Account resolution remains blocked on the D01/D17 data-integrity review and separate database-change authorization. No Android organization call was added against the existing API placeholders.
- **Backend drift:** Existing Flask organization routes are not a verified Android authorization contract. Android therefore currently stops at Supabase authentication; account access and organization selection remain unresolved implementation work, not inferred from the authenticated state.
- **Provider facts:** The user reports successful manual Google sign-in, and this project previously reached the authenticated state. This milestone did not alter Google Cloud or Supabase settings and did not repeat a fresh live sign-in. Provider configuration and deployment remain outside this build/session-restoration check.
- **Device coverage:** Session restoration was verified on one Android 14 physical device. Minimum-SDK, target-API, small/large screen, lifecycle recreation, slow/offline network, and malformed/unauthorized backend response checks remain for the later quality-control work.
- **Test limitation:** UI instrumentation compiled but was blocked before test execution by device package-install permissions. Existing unit test and debug packaging passed.
- **Release work:** No signing key, release configuration, or AAB was created. Those are LT8 Milestone 5 activities and require their own authorization and secure credential handling.
- **Repository instructions:** `glass-squid-specs/Development/git-guidelines.md` was not present at the AGENTS.md-requested path; the available guidance is `glass-squid-specs/Deployment/git-guidelines.md`. No commits or pushes were made.

## Exit boundary

The Android project foundation is ready for a separately scoped next step. Do not interpret this status as completion of account resolution, Flask session endpoints, organization membership/selection, or the complete LT8 Milestone 3 product journey. Continue only after the required contract/database gates and user authorization are satisfied.
