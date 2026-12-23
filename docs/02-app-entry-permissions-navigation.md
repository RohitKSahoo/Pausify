# Module 2 Audit — App Entry, Permissions & Navigation Shell

> **Scope**: Activity lifecycle, startup model initialization, runtime permissions, service launch/stop triggers, tab/overlay navigation, back handling, and screen route definitions.
> **Files Audited**:
> - [app/src/main/java/com/rohit/voicepause/MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt)
> - [app/src/main/java/com/rohit/voicepause/ui/screen/Screens.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/Screens.kt)
> - [ui/screen/Screens.kt](file:///d:/Projects/Pausify/ui/screen/Screens.kt) *(stray duplicate)*

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 3 | Main-thread synchronous 21 MB ONNX model loading (ANR/slow cold start), duplicate `SpeakerVerifier` instances doubling RAM, missing permission rationale / permanent denial / pre-check handling |
| **High** | 5 | No `enableEdgeToEdge()` / system bar contrast on API 35, uncaught `startForegroundService` exceptions, overlay state lost on rotation/process death (`remember` vs `rememberSaveable`), `beyondViewportPageCount = 1` caching stale UI state, service state desync & no toggle debounce |
| **Medium** | 4 | Dead `rememberNavController()` + ad-hoc boolean overlay navigation, missing predictive back & incomplete back stack semantics, `POST_NOTIFICATIONS` denial silently hides ongoing FGS notification, `Screen.Activity` unused with wrong icon |
| **Low** | 2 | Stray duplicate `ui/screen/Screens.kt`, unused imports & wildcard imports |

---

## Detailed Findings & Industry-Level Solutions

### 2.1 Synchronous 21 MB ONNX Model Loading on the Main Thread
- **Severity**: Critical (ANR & Cold-Start Risk)
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L42-L44)
- **Problem**: `MainActivity.onCreate()` calls `speakerVerifier.initialize()` synchronously on the UI thread, reading the entire 20.99 MB `assets/speaker.onnx` file into a `ByteArray` and compiling an ONNX Runtime session (plus requesting NNAPI initialization).
- **Failed Edge Cases**:
  - Cold startup freezes for hundreds of milliseconds to several seconds on mid-range/low-end phones.
  - Exceeds Android's ANR budget if NNAPI graph compilation stalls on certain chipsets (MediaTek/Exynos/older Qualcomm).
  - Re-runs on **every configuration change** (screen rotation, dark/light toggle, font scale change, split-screen resize).
  - Memory is held even if the user never opens Voice Enrollment.
- **Industry-Level Solution**:
  - Never initialize ML runtimes on the main thread or in `Activity.onCreate()`.
  - Load `SpeakerVerifier` **lazily** on `Dispatchers.IO` inside a shared singleton/repository (scoped to the `Application` or DI graph — Hilt/Koin/manual container) **only when needed** (enrollment opened or service running with speaker verification enabled).
  - Expose an initialization state (`Loading` / `Ready` / `Error`) to `VoiceEnrollmentScreen` so the UI shows a non-blocking loader instead of freezing app launch.

---

### 2.2 Duplicate `SpeakerVerifier` Instances (Double RAM & Double NNAPI Overhead)
- **Severity**: Critical (Memory & Battery)
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L35), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L43) vs `VadProcessor.kt:91`
- **Problem**: `MainActivity` creates and initializes one `SpeakerVerifier` for enrollment UI, while `VadProcessor` (inside `VoiceMonitorService`) creates and initializes a **second** `SpeakerVerifier` simultaneously. Both read `speaker.onnx` (20.99 MB each) into separate `ByteArray` buffers and spin up separate `OrtSession` objects with 2 intra-op threads each.
- **Failed Edge Cases**:
  - ~42+ MB of redundant model memory + duplicate ONNX arena allocations + 4 worker threads; triggers **Low Memory Killer (LMK)** on 4–6 GB devices while music apps (Spotify/YouTube) compete for RAM.
  - Also, `VoiceEnrollmentScreen` does not pause `VoiceMonitorService` before recording — both can fight over the microphone (`AudioRecord`) simultaneously while holding duplicate ONNX sessions.
- **Industry-Level Solution**:
  - Share a **single ref-counted `SpeakerVerifier` singleton** owned by a custom `Application` subclass (or DI singleton) with thread-safe `acquire()` / `release()` or idle timeout unloading.
  - Alternatively, load `SpeakerVerifier` only inside `VoiceEnrollmentScreen`'s `ViewModel` while pausing the active monitoring service during enrollment, then release it immediately on exit.

---

### 2.3 Incomplete Runtime Permission Flow (Pre-Check, Rationale, Permanent Denial)
- **Severity**: Critical (UX & Compliance)
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L173-L186)
- **Problem**:
  - Calls `permissionLauncher.launch(...)` unconditionally without checking `ContextCompat.checkSelfPermission(...)` first.
  - Does not check `shouldShowRequestPermissionRationale(...)` to explain *why* the microphone and notification permissions are required before prompting.
  - If the user denies `RECORD_AUDIO` (once or permanently via "Don't ask again" / double denial on Android 11+), the callback silently does nothing — no snackbar, dialog, or redirect to App Settings.
  - If the user revokes `RECORD_AUDIO` in Android Settings while the app is alive (or starts enrollment before ever tapping Start on Home), `MainActivity` has no unified permission gate protecting `VoiceEnrollmentScreen`.
- **Failed Edge Cases**:
  - First-time user taps Start, accidentally taps Deny twice → Start button becomes permanently dead with zero explanation.
  - User navigates directly to `Settings → Speaker Verification → Enroll` before granting `RECORD_AUDIO` → enrollment fails with a raw `"Microphone initialization failed"` error instead of prompting for permission.
  - Android 13+ user denies `POST_NOTIFICATIONS` → service runs invisibly with no notification and no warning explaining why the stop control disappeared.
- **Industry-Level Solution**:
  - Build a single reusable permission helper/composable state:
    1. Check `ContextCompat.checkSelfPermission` first; skip launcher if already granted.
    2. Show an in-app rationale sheet when `shouldShowRequestPermissionRationale` is `true` (or before first ask).
    3. On permanent denial, show a clear dialog with an **Open Settings** button (`Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))`).
    4. Gate **both** `VoiceMonitorService` startup and `VoiceEnrollmentScreen` recording behind this same `RECORD_AUDIO` check.
    5. Warn users gently when `POST_NOTIFICATIONS` is denied on Android 13+ (still allow service start, since mic monitoring works, or explain how to re-enable notification controls).

---

### 2.4 Missing `enableEdgeToEdge()` & Broken System Bar Contrast on API 35
- **Severity**: High
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L37-L47), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L87-L94)
- **Problem**: `MainActivity` targets API 35 (where edge-to-edge is enforced by Android 15), yet never calls `enableEdgeToEdge()`. Combined with the light base XML theme (`Theme.Material.Light.NoActionBar`), the system bars do not match the dark `#000000` background. Overlay padding logic also manually zeros out `topPadding` and `bottomPadding` when `showLiveMonitor || showEnrollment`, risking content colliding with the status bar, camera cutout, or gesture navigation pill.
- **Failed Edge Cases**:
  - Gesture-nav phones and punch-hole displays clip headers (`PAUSIFY` / back arrow) or bottom buttons (`DONE`, `END SESSION`) underneath system bars in `ActivityScreen` and `VoiceEnrollmentScreen`.
  - Status bar clock/battery icons turn black on black background and disappear.
- **Industry-Level Solution**:
  - Call `enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))` before `setContent`.
  - Never hardcode `topPadding = 0.dp` / `bottomPadding = 0.dp` for full-screen overlays; apply `WindowInsets.safeDrawing` / `statusBarsPadding()` / `navigationBarsPadding()` properly inside each screen (keeping backgrounds edge-to-edge while keeping interactive content safely inset).

---

### 2.5 Uncaught Service Start Exceptions on Modern Android
- **Severity**: High (Crash Risk)
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L188-L196)
- **Problem**: `startForegroundService(intent)` is called without guarding against platform exceptions introduced in Android 12–15 (`ForegroundServiceStartNotAllowedException`, `SecurityException`, `IllegalStateException`). Also `stopService(...)` assumes success without reflecting stopping state.
- **Failed Edge Cases**:
  - Permission revoked between permission result delivery and service start (rare race, or user revokes mid-dialog via split screen) → `SecurityException` crash in `startForeground()`.
  - OEM background-restriction modes / instant app launch timing issues → `ForegroundServiceStartNotAllowedException` crash on API 31+.
- **Industry-Level Solution**:
  - Wrap `ContextCompat.startForegroundService(this, intent)` in a `try/catch` handling `ForegroundServiceStartNotAllowedException` (API 31+) and `SecurityException`, re-verifying `RECORD_AUDIO` immediately before launch and surfacing a user-facing error snackbar on failure.
  - Note: `ContextCompat.startForegroundService` already handles the API 26+ branch cleanly, removing the manual `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O` check.

---

### 2.6 Overlay & Tab Navigation State Lost on Rotation or Process Death
- **Severity**: High
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L53-L54)
- **Problem**: `showLiveMonitor` and `showEnrollment` use `remember { mutableStateOf(false) }` instead of `rememberSaveable` (or a real navigation back stack).
- **Failed Edge Cases**:
  - Rotating the device while inside `ActivityScreen` or `VoiceEnrollmentScreen` silently closes the screen and dumps the user back to `Home`.
  - Backgrounding the app during enrollment and returning after OS process recreation loses the current screen state.
- **Industry-Level Solution**:
  - Replace boolean overlay flags with a typed **Navigation Compose `NavHost`** (or `rememberSaveable` route state if keeping pager-only navigation). Navigation Compose automatically persists the back stack across configuration changes and process death.

---

### 2.7 `HorizontalPager(beyondViewportPageCount = 1)` Keeps Stale Screen State Alive
- **Severity**: High (UI Bug)
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L96-L101)
- **Problem**: `beyondViewportPageCount = 1` keeps neighboring tabs composed and retained in memory (e.g., `SettingsScreen` stays composed even while on `Controls`). Any screen using one-shot `remember { Settings.get... }` does not refresh when returning from `VoiceEnrollmentScreen` or after `Factory Reset` / OS changes.
- **Failed Edge Cases**:
  - User enrolls their voice in `VoiceEnrollmentScreen`, taps `DONE` → returns to `SettingsScreen` which **still displays `"Setup required: Record voice profile"`** because `hasEmbedding` was cached once with `remember`.
  - Service auto-stops while `Home` is off-screen; returning can briefly show stale state.
- **Industry-Level Solution**:
  - Move persistent settings into a **reactive `StateFlow`** inside a repository / `ViewModel` (backed by `SharedPreferences.OnSharedPreferenceChangeListener` or **DataStore Preferences**), so every screen updates immediately on change regardless of pager caching.

---

### 2.8 Service Toggle Has No Debouncing & Can Desync from Actual Service Lifecycle
- **Severity**: High
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L49), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L106-L109), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L194-L196)
- **Problem**:
  - `onToggleService` flips directly based on `isRunning` without a transitional `Starting`/`Stopping` state or debounce.
  - `VoiceMonitorService.isRunningFlow` is only updated inside the service process, while `MainActivity` also mixes it with `Settings.isServiceRunning` (polled every 200ms in `HomeScreen`).
- **Failed Edge Cases**:
  - Rapid double-tap on the `LISTENING` card sends two `startForegroundService()` intents before the service sets `isRunningFlow = true`, or sends `stopService()` immediately after start (leaving the service crashing with `ForegroundServiceDidNotStartInTimeException` on Android 12+!).
  - **Android 12+ crash trap**: Calling `startForegroundService()` followed quickly by `stopService()` before `Service.startForeground()` executes throws `ForegroundServiceDidNotStartInTimeException` in `ActivityThread`.
- **Industry-Level Solution**:
  - Model service state as an enum/sealed state: `Stopped` → `Starting` → `Running` → `Stopping`. Disable/debounce toggle taps during transitions.
  - Expose a **single source of truth** (`VoiceMonitorService.serviceStateFlow`) rather than mixing `StateFlow` + `SharedPreferences` polling.

---

### 2.9 Dead `rememberNavController()` & Ad-Hoc Boolean Overlay Navigation
- **Severity**: Medium
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L48), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L60-L62), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L133-L158)
- **Problem**: `MainActivity` allocates `rememberNavController()` and observes `currentBackStackEntryAsState()` (`currentRoute`) even though **no `NavHost` exists** and `currentRoute` is never read. Meanwhile, full-screen destinations (`ActivityScreen`, `VoiceEnrollmentScreen`) are managed with separate `Boolean` flags and `AnimatedVisibility` blocks stacked over `HorizontalPager`.
- **Failed Edge Cases**:
  - Impossible to support deep links (e.g., tapping the foreground notification to open `ActivityScreen` / Live Monitor instead of stopping the service).
  - Mutually incompatible overlay states are representable (`showLiveMonitor == true && showEnrollment == true`).
  - `SettingsScreen.onBack` hardcodes scrolling to page `0` instead of true back navigation.
- **Industry-Level Solution**:
  - Choose **one** clean navigation pattern:
    - **Recommended**: Use **Type-Safe Navigation Compose (`NavHost` with `@Serializable` routes)** for `MainTabs` (pager for Home/Controls/Settings), `LiveMonitor`, and `VoiceEnrollment`, supporting deep links from notifications and clean per-destination `ViewModelStoreOwner` scoping.
    - **Minimal alternative**: Delete `navigation-compose` dependency, `rememberNavController()`, and `currentBackStackEntryAsState()` completely, and replace the two booleans with a single `enum class Overlay { NONE, LIVE_MONITOR, ENROLLMENT }` stored in `rememberSaveable`.

---

### 2.10 Incomplete Back Handling & No Predictive Back Support
- **Severity**: Medium
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L64-L68)
- **Problem**:
  - Uses legacy `BackHandler` only for closing overlays; no predictive back gesture animation on Android 14/15 (`targetSdk = 35`).
  - Pressing Back from `Controls` or `Settings` exits the app immediately rather than returning to `Home` (standard bottom-tab UX varies, so decide intentionally).
  - Pressing Back during active voice enrollment exits without asking for confirmation or displaying that recording was cancelled.
- **Industry-Level Solution**:
  - With Navigation Compose 2.8+, predictive back works out of the box when `android:enableOnBackInvokedCallback="true"` is enabled.
  - Guard Back while enrollment is `Recording` with a quick confirmation or an explicit cancel snackbar/cleanup path.

---

### 2.11 `POST_NOTIFICATIONS` Denial Is Handled Silently
- **Severity**: Medium
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L175-L185)
- **Problem**: The permission callback checks only `permissions[Manifest.permission.RECORD_AUDIO] == true` and completely ignores `POST_NOTIFICATIONS`.
- **Failed Edge Cases**:
  - On Android 13+, users who deny notifications start monitoring with no visible notification indicator and no way to know the mic is actively listening from the shade.
- **Industry-Level Solution**:
  - Check both keys in the result map. Still allow starting when `RECORD_AUDIO` is granted, but show a concise banner/snackbar noting that notifications are disabled (so status & quick-stop won't appear in the notification shade), with an action to open notification settings.

---

### 2.12 Unused `Screen.Activity` Route & Wrong Icon
- **Severity**: Medium
- **Location**: [Screens.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/Screens.kt#L13), [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L129)
- **Problem**: `Screen.Activity` is declared inside the sealed `Screen` class with `Icons.Default.Home` (copy-paste icon), forcing a dead `else -> Unit` branch in `MainActivity`'s `when` expression. Meanwhile, `Screen.VoiceEnrollment` isn't represented in `Screen` at all.
- **Industry-Level Solution**:
  - Separate top-level bottom-nav tab definitions (`MainTab`) from full-screen destinations (`Route`: `Home`, `Controls`, `Settings`, `Activity`/`LiveMonitor`, `VoiceEnrollment`). Use an appropriate icon (e.g., `Icons.Default.GraphicEq`) if `Activity` displays an icon.

---

### 2.13 Stray Duplicate File `ui/screen/Screens.kt`
- **Severity**: Low
- **Location**: [ui/screen/Screens.kt](file:///d:/Projects/Pausify/ui/screen/Screens.kt)
- **Problem**: A duplicate `Screens.kt` sits at the repository root (`D:\Projects\Pausify\ui\screen\Screens.kt`), outside the Gradle `app/src/main/java/` source set.
- **Industry-Level Solution**: Delete it from the repo.

---

### 2.14 Unused Imports & Wildcard Imports
- **Severity**: Low
- **Location**: [MainActivity.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt#L4-L31)
- **Problem**: Unused imports (`android.content.Context`, `android.content.pm.PackageManager`, `PaddingValues`) and broad wildcard imports (`animation.*`, `runtime.*`, `ui.screen.*`).
- **Industry-Level Solution**: Remove unused imports and enable Android Studio / `ktlint` auto-optimize imports.

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 2.1 Main-thread ONNX load | Fixed | Removed `SpeakerVerifier.initialize()` from `MainActivity.onCreate()`; loads lazily on `Dispatchers.IO` only inside `EnrollmentOverlay` with cancellation-safe cleanup |
| 2.2 Duplicate `SpeakerVerifier` at rest | Partially Fixed | `MainActivity` no longer keeps an `OrtSession` alive outside enrollment; full singleton sharing with `VadProcessor` + mic handoff deferred to Modules 4/8 |
| 2.3 Permission pre-check / rationale / denial | Fixed | Pre-checks `RECORD_AUDIO`, gates both service start & enrollment, shows rationale/permanent-denial `AlertDialog` with **Open Settings** |
| 2.4 `enableEdgeToEdge()` & insets | Fixed | Called `enableEdgeToEdge` with dark `SystemBarStyle` and applied `WindowInsets.safeDrawing` to both tabs and overlays |
| 2.5 Uncaught FGS start exceptions | Fixed | Re-checks `RECORD_AUDIO` before `ContextCompat.startForegroundService`; catches `SecurityException` and `ForegroundServiceStartNotAllowedException` with snackbar feedback |
| 2.6 Overlay state lost on rotation | Fixed | Replaced booleans with `rememberSaveable` `AppOverlay` enum |
| 2.7 `beyondViewportPageCount = 1` stale cache | Fixed (Interim) | Set `beyondViewportPageCount = 0`; reactive `StateFlow` settings planned for Module 3 |
| 2.8 Toggle debounce | Fixed (Partial) | Added 750ms debounce in `handleServiceToggle`; unified `Starting`/`Running`/`Stopping` service state planned for Module 4 |
| 2.9 Dead `NavController` & booleans | Fixed | Removed `rememberNavController()`, `currentBackStackEntryAsState()`, and dual booleans in favor of `AppOverlay` enum |
| 2.10 Back handling | Fixed (Partial) | Back pops overlay first, then returns to `Home` tab before exiting; enrollment-recording cancel confirm deferred to Module 9 |
| 2.11 `POST_NOTIFICATIONS` denial handling | Fixed | Prompts at most once per session on Android 13+; shows snackbar with **Settings** action if denied |
| 2.12 `Screen.Activity` icon | Fixed | Changed icon to `Icons.Default.GraphicEq` |
| 2.13 Stray `ui/screen/Screens.kt` | Fixed | Deleted stray root file |
| 2.14 Unused / wildcard imports | Fixed | Replaced with explicit imports |

**Verification**:
- `JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon` → `BUILD SUCCESSFUL in 2m 35s` (zero warnings in `MainActivity.kt` / `Screens.kt`).
