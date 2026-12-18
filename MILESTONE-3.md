# Hayag LT8 Milestone 3 — Application Development

## Status

**Complete authorized user journey implemented and verified locally.** From a clean Android launch, a user can sign in with Google (via Credential Manager + Supabase Auth), check Hayag account linkage (`GET /api/auth/me`), explicitly resolve/link an account (`POST /api/auth/session` backed by `public.gs_sign_up_account`), load paginated authorized organizations (`GET /api/organizations`), and reach the primary product outcome (**organization selected**) or the explicit no-membership state (**pending membership**), with sign-out, retry, error handling, and accessibility support.

All automated checks across Android (unit + executed connected UI tests on Android 15 / API 35 emulator), Flask API (`pytest`), and disposable local PostgreSQL 17.12 (`v1.0.0.sql`–`v1.0.3.sql` + `account-resolution.sql`) passed on 2026-12-18. Hosted database deployment, broader Milestone 4 quality-control matrix testing, and Milestone 5 release signing/AAB generation remain separate steps.

## Implemented journey and architecture

The journey follows **API Contract v1.5** (`glass-squid-specs/Design/api/HAYAG_AUTHENTICATION_AND_ORGANIZATION_API_CONTRACT.md`) without inventing endpoints, bypassing server authorization, or trusting client-supplied identity/privilege claims.

### Changed Android screens, states, and data functions

| Concern | File | Summary |
|---|---|---|
| Activity & lifecycle wiring | `app/src/main/java/com/vsudcst/hayag/MainActivity.kt` | Creates the Ktor `HttpClient(Android)` (redirects disabled, 8s connect / 15s request timeouts), wires `HayagJourney` to `MainScreen`, observes Supabase `sessionStatus`, and closes the HTTP client in `onDestroy()`. |
| Journey state holder & business rules | `app/src/main/java/com/vsudcst/hayag/journey/HayagJourney.kt` | Implements `JourneyState` (`Loading`, `SigningOut`, `NeedsResolution`, `PendingMembership`, `Organizations`, `Selected`, `Failed`, `SignInRequired`) and `HayagJourney`: explicit `GET /api/auth/me` check before `POST /api/auth/session` resolution, single refresh-and-replay on 401 (clearing local session on a second 401 while preserving session on temporary refresh failures), full pagination validation (page/pageSize/count bounds, canonical UUID, non-blank name, duplicate rejection, discarding partial pages on failure), organization selection, reload, and sign-out. |
| API client | `app/src/main/java/com/vsudcst/hayag/journey/HayagApi.kt` | Implements `FlaskHayagApi` against `GET /api/auth/me`, `POST /api/auth/session`, and `GET /api/organizations` using `Authorization: Bearer <supabase-access-token>` (no web proxy keys), envelope validation (`feedback.opCode == "OK"`), and status-to-`JourneyProblem` mapping (`401`, `403`, `404` on `/api/auth/me`, `409`, `429`/`5xx`, malformed responses, unconfigured base URL). |
| Session adapter | `app/src/main/java/com/vsudcst/hayag/SupabaseClient.kt` | Implements `HayagSession`: exposes current access token, maps terminal `AuthRestException` codes during refresh to `SIGN_IN_REQUIRED`, clears local session storage, and performs local `signOut()` with guaranteed `clear()`. |
| Compose UI & accessibility | `app/src/main/java/com/vsudcst/hayag/ui/MainScreen.kt` | Renders sign-in states plus `JourneyContent`: loading labels, `NeedsResolution` (*"Resolve account"*), `PendingMembership` (*"No organizations are available for your account yet."* + *"Check again"*), `Organizations` picker, `Selected` confirmation + *"Change organization"*, `Failed` safe messages + conditional *"Try again"* for transient/incomplete responses, `SignInRequired`, and *"Sign out"*. Adds vertical scroll, safe-drawing insets, `heading()` semantics on the app title, and `LiveRegionMode.Polite` on journey status messages. |
| Build & debug network config | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/debug/AndroidManifest.xml`, `app/src/debug/res/xml/debug_network_security.xml` | Adds validated `HAYAG_API_BASE_URL` from ignored `local.properties` (HTTPS-only in release; HTTPS or `http://127.0.0.1` / `http://10.0.2.2` in debug), `ktor-client-mock` test dependency, and debug-only cleartext network security config scoped strictly to `127.0.0.1` and `10.0.2.2`. |

### Corresponding backend and SQL artifacts

| Repository | Files | Summary |
|---|---|---|
| `glass-squid-api` | `app.py`, `api/services/auth_session.py`, `api/services/user_access.py`, `api/services/organization_access.py`, `api/services/organizations.py`, `api/services/proxy_auth.py`, `api/services/supabase_token_verifier.py` | Implements `POST /api/auth/session` (confirmed-email check + `gs_sign_up_account` RPC + conflict/archive redaction), `GET /api/auth/me` (read-only linked account lookup), live membership-scoped paginated `GET /api/organizations` (excluding archived memberships/organizations), `X-Request-ID` + `Cache-Control: no-store`, strict optional proxy-pair validation (`allow_direct=True` for user endpoints), and `email_confirmed_at` / network-error handling in the Supabase verifier. |
| `glass-squid-specs` | `Development/migration/v1.0.3.sql`, `Testing/account-resolution.sql` | Forward migration for isolated development review defining `public.gs_sign_up_account(uuid, text, text)` (canonical email collision guard, `SHARE ROW EXCLUSIVE` table lock under Read Committed, archived/conflict/linking/creation handling, `service_role`-only `EXECUTE`), plus rollback-safe SQL assertion suite. |

## State coverage summary

- **Loading:** `SignInState.LoadingSession`, `SignInState.SigningIn` (with `contentDescription = "Signing in"`), `JourneyState.Loading` (*"Checking account"*, *"Resolving account"*, *"Loading organizations"*), `JourneyState.SigningOut`.
- **Empty:** `JourneyState.PendingMembership` with explicit empty message and *"Check again"* reload action.
- **Invalid / denied / conflict / unconfigured:** `JourneyProblem.ACCESS_DENIED` (403 / unverified email / archived account), `JourneyProblem.IDENTITY_CONFLICT` (409), `JourneyProblem.NOT_CONFIGURED` (empty API base URL), `JourneyProblem.INVALID_RESPONSE` (malformed envelope, mismatched pagination metadata, non-canonical/duplicate organization UUIDs, blank names).
- **Failed request & retry:** `JourneyProblem.UNAVAILABLE` (429/5xx/network) and `JourneyProblem.INVALID_RESPONSE` surface safe messages with *"Try again"*; `SignInState.Cancelled` and `SignInState.Failed` also surface safe messages with *"Try again"*.
- **Accessibility:** `semantics { heading() }` on *"Hayag"*, `semantics { liveRegion = LiveRegionMode.Polite }` on `JourneyMessage`, `contentDescription = "Signing in"` on sign-in progress, `verticalScroll`, and `WindowInsets.safeDrawing`.

## Verification evidence (2026-12-18)

### 1. Android build and local unit tests
Command:
```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
```
- **Result:** `BUILD SUCCESSFUL`
- **`ExampleUnitTest`:** `1/1 passed`, 0 failures, 0 skipped (`app/build/test-results/testDebugUnitTest/TEST-com.vsudcst.hayag.ExampleUnitTest.xml`)
- **`HayagJourneyTest`:** `11/11 passed`, 0 failures, 0 skipped (`app/build/test-results/testDebugUnitTest/TEST-com.vsudcst.hayag.HayagJourneyTest.xml`) — covers explicit resolution (`GET /api/auth/me` → `POST /api/auth/session` → `GET /api/organizations`), restored pending-membership without POST, multi-page exact-multiple pagination, page-2 failure discarding partial results and retrying from page 1, invalid page metadata rejection, duplicate organization ID rejection, single 401 refresh & replay, second 401 session clear without re-refresh, temporary refresh failure preserving session, 403 skipping organization load, and sign-out discarding selected organization.

### 2. Android instrumented UI tests
Command:
```powershell
$env:ANDROID_SERIAL = "emulator-5554"
.\gradlew.bat :app:connectedDebugAndroidTest
```
- **Emulator run (`hayag_api35` AVD, Android 15 / API 35, `x86_64`, `google_apis_playstore`, headless WHPX):**
  - **Result:** `BUILD SUCCESSFUL` — **7/7 tests executed and passed, 0 failures, 0 skipped** (`app/build/outputs/androidTest-results/connected/debug/TEST-hayag_api35(AVD) - 15.xml`).
  - `ExampleInstrumentedTest`: `useAppContext` (1/1 passed).
  - `MainScreenTest` (6/6 passed):
    - `welcomeScreenShowsAppNameAndMessage`
    - `signingInShowsProgress`
    - `authenticatedStateChecksHayagAccess`
    - `cancelledStateOffersRetry`
    - `failureStateShowsSafeMessageAndRetry`
    - `signedInUserResolvesAnAccountAndSelectsAnOrganization` *(primary Milestone 3 outcome: clicks "Sign in with Google" → waits for "Resolve account" → clicks "Resolve account" → selects "Hayag Test Organization" → verifies "Organization selected" and organization name displayed).*
- **Physical device check (Xiaomi Android 16 / SDK 36):**
  - Attempted `:app:connectedDebugAndroidTest` prior to the emulator run; installation of `app-debug-androidTest.apk` was blocked by HyperOS with `SecurityException` (`android.permission.INSTALL_GRANT_RUNTIME_PERMISSIONS`), resulting in 0 executed tests on that device. Recorded as a device-policy environment limitation, resolved for automated UI execution via the local Android 35 emulator.

### 3. Flask API automated tests
Command (in `glass-squid-api`):
```powershell
.\.venv\Scripts\pytest.exe -v
```
- **Result:** **88 passed, 0 failed** (1 upstream deprecation warning from `supabase` importing `gotrue`).
- Includes `tests/test_auth_session.py`, `tests/test_auth.py`, `tests/test_organizations.py`, `tests/test_supabase_token_verifier.py`, `tests/test_idempotency_new.py`, `tests/test_idempotency_actor_scope.py`, `tests/test_cors.py`, `tests/test_envelope.py`, `tests/test_health.py`, and `tests/test_supabase.py`.

### 4. SQL migration and account-resolution verification
Target: Fresh disposable local PostgreSQL 17.12 instance (isolated scratch data directory, deleted after run; production `glass-squid-db` was not touched).
- Applied `v1.0.0.sql`, `v1.0.1.sql`, `v1.0.2.sql`, and `v1.0.3.sql` in order with `ON_ERROR_STOP=1` — **all applied cleanly**.
- Ran `glass-squid-specs/Testing/account-resolution.sql` with `ON_ERROR_STOP=1` — **passed all `ASSERT` checks** (function execute privileges restricted to `service_role`, linked-account email conflict, non-conflicting email change, ambiguous cross-column collision, archived linked/unlinked accounts denied, single-account two-column match linked, already-linked email conflict, brand-new account creation with `is_admin = false` and no memberships, and idempotent repeat lookup) and rolled back cleanly.

## Local configuration requirements

Teammates building this milestone locally must provide their own ignored `glass-squid-android/local.properties` containing:
- `sdk.dir`
- `SUPABASE_URL` (valid `https://*.supabase.co` URL)
- `SUPABASE_PUBLISHABLE_KEY` (`sb_publishable_*` client key only — never a service-role key)
- `GOOGLE_WEB_CLIENT_ID`
- `HAYAG_API_BASE_URL` (optional during compilation; must be an HTTPS origin, or `http://127.0.0.1[:port]` / `http://10.0.2.2[:port]` for debug builds; release builds strip non-HTTPS values)

Never commit `local.properties` or copy any secret/URL values into documentation, logs, or tests.

## Unresolved issues and remaining LT8 scope

1. **Hosted database & deployment gate:** `v1.0.3.sql` (and `v1.0.2.sql`) are verified on a disposable local PostgreSQL 17.12 database only; they have not been approved for or applied to a hosted Supabase database, and live end-to-end Android ↔ hosted Flask ↔ hosted Supabase execution remains for Milestone 4 / deployment review.
2. **Lifecycle recreation (`ViewModel`):** `HayagJourney` is currently owned by `MainActivity` rather than a lifecycle-surviving `ViewModel`, so a configuration change (e.g., screen rotation) recreates the activity and restarts the journey instead of preserving the selected organization. Flagged for Milestone 4 lifecycle verification/remediation.
3. **Additional UI state assertions:** `MainScreenTest` verifies sign-in states and the primary resolution-to-selection journey; `PendingMembership`, `JourneyState.Failed`, and `SignInRequired` business rules are covered in `HayagJourneyTest` (unit), and additional Compose UI assertions can be added during Milestone 4 QC.
4. **School-domain policy & remaining product modules:** `allowed_school_email_domains` remains deferred per `v1.0.2.sql`; `POST /api/organizations` remains a stub; and broader product modules (categories, transactions, receipts, dashboard, fines) are outside the LT8 Milestone 3 vertical slice.
5. **Milestone 4 & Milestone 5 remaining:** Min-SDK (API 26) + target-API + small/large screen profile testing, live network/failure/lifecycle QC evidence (Milestone 4), and release keystore setup, dynamic `signingConfigs`, signed `app-release.aab`, SHA-256 checksum, release notes, and submission email (Milestone 5) have not started.
