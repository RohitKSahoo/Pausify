# Module 9 Audit — UI Screens (Jetpack Compose)

> **Scope**: All 5 app screens — dashboard, controls, live activity monitor, settings, and voice enrollment UI.
> **Files Audited**:
> - [HomeScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt)
> - [ControlsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt)
> - [ActivityScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt)
> - [SettingsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt)
> - [VoiceEnrollmentScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 3 | `SettingsScreen` **Background Process** switch fakes state without starting/stopping service, stale `hasEmbedding` & one-shot `remember` prefs across all screens, `ActivityScreen` displays completely fake hardcoded data (`DEEP FOCUS` / `12:45` / `VETERAN`) |
| **High** | 5 | `HomeScreen` 200ms polling loop + dead 1s timer recomposition, `ControlsScreen` slider writes SharedPreferences on every drag frame, `SettingsScreen` incomplete manual Factory Reset with no confirmation dialog, `VoiceEnrollmentScreen` lacks scroll safety on small screens & passes raw `Context`, `ActivityScreen` grid `step.toInt()` divide/infinite-loop guard |
| **Medium** | 3 | Hardcoded fake version strings (`V2.4` / `V2.6` / `8104`), missing accessibility semantics (`Role`, `contentDescription`), hardcoded colors (`Color.Green`) |
| **Low** | 1 | Unused imports (`FontFamily`, `border`, `animation.*`) and magic layout heights |

---

## Detailed Findings & Industry-Level Solutions

### 9.1 `SettingsScreen` "Background Process" Switch Does Not Control the Service
- **Severity**: Critical (Broken Feature)
- **Location**: [SettingsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt#L34), [SettingsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt#L126-L137)
- **Problem**: Toggling **Background Process** only called `Settings.setServiceRunning(context, it)` without starting or stopping `VoiceMonitorService`.
- **Industry-Level Solution**: Bind the switch directly to `isRunning` and `onToggleService` passed from `MainActivity` so it uses the exact same permission-checked, debounced service start/stop path as `HomeScreen`.

---

### 9.2 Stale One-Shot `remember { Settings.get... }` Across `Home`, `Controls`, `Settings`
- **Severity**: Critical (Stale UI State)
- **Location**: [HomeScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt#L45), [ControlsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt#L29-L32), [SettingsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt#L33-L37)
- **Problem**: Every screen reads preferences once inside `remember { ... }`. After Voice Enrollment or Factory Reset, other screens keep displaying outdated flags (e.g., `hasEmbedding` stays `false` even right after enrolling!).
- **Industry-Level Solution**: Observe `Settings.settingsVersion.collectAsState()` and key local state (or re-read) whenever `settingsVersion` changes.

---

### 9.3 `ActivityScreen` Shows Hardcoded Placeholder Data
- **Severity**: Critical (Misleading UI)
- **Location**: [ActivityScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt#L140-L157)
- **Problem**: Displays static `"DEEP FOCUS"`, `"12:45"`, and `"SYNCING WITH MODULE: VETERAN"` regardless of whether the service is running, which profile is active, or how long the session has lasted.
- **Industry-Level Solution**: Bind `ActivityScreen` to `VoiceMonitorService.isRunningFlow`, active `AudioProfile.displayName`, active engine mode (`ADAPTIVE FOCUS` / `STRICT SILENCE`), and a real elapsed `mm:ss` timer while running. Also guard the background grid `step.toInt().coerceAtLeast(1)`.

---

### 9.4 `HomeScreen` 200ms Polling & Dead 1-Second Timer Loop
- **Severity**: High (Battery & Recompositions)
- **Location**: [HomeScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt#L48-L78)
- **Problem**:
  - Polls `Settings.isServiceRunning()` and `audioManager.isMusicActive` every **200ms** (5 IPC calls/sec forever!).
  - Runs an unused `LaunchedEffect(serviceActive)` timer loop updating `currentTime` every 1s (triggering unnecessary full-screen recompositions) even though `timerText` is never rendered!
- **Industry-Level Solution**: Rely directly on `isRunning` from `VoiceMonitorService.isRunningFlow`; poll only `audioManager.isMusicActive` at a lighter interval (`750ms`) **only while `isRunning == true`**, and delete the dead timer state/loop.

---

### 9.5 `ControlsScreen` Writes `SharedPreferences` on Every Slider Frame
- **Severity**: High (I/O & Log Churn)
- **Location**: [ControlsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt#L108-L114)
- **Problem**: `onValueChange` calls `Settings.setCustomVoiceSensitivity()` continuously on every drag pixel, spamming `SharedPreferences.edit().apply()`, `settingsVersion` bumps, and live config reloads.
- **Industry-Level Solution**: Update local slider state in `onValueChange` and persist once in `onValueChangeFinished`.

---

### 9.6 `SettingsScreen` Incomplete Factory Reset & No Confirmation Dialog
- **Severity**: High (Data Loss Risk)
- **Location**: [SettingsScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt#L140-L162)
- **Problem**: Tapping **Factory Reset** immediately wipes the user's enrolled voiceprint with **zero confirmation**, and manually resets 9 keys while forgetting 5 (`custom_min_speech_ms`, `custom_min_energy`, `custom_vad_mode`, `ml_confidence_threshold`, `speaker_similarity_threshold`).
- **Industry-Level Solution**: Show a confirmation `AlertDialog` and call atomic `Settings.resetAll(context)`.

---

### 9.7 `VoiceEnrollmentScreen` Small-Screen Clipping & Lifecycle Caveat
- **Severity**: High
- **Location**: [VoiceEnrollmentScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt#L40), [VoiceEnrollmentScreen.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt#L92-L278)
- **Problem**:
  - Uses raw `context` instead of `context.applicationContext` when instantiating `VoiceEnrollmentManager`.
  - Root `Column` has no `verticalScroll`, risking clipping of the `DONE` button / prompt card on compact screens or landscape orientation.
  - Because `VoiceEnrollmentManager` (Module 8, intentionally untouched for now) has no `cancel()`/`release()` method yet, leaving the screen mid-recording cannot cleanly abort without triggering `stopEnrollment()` processing.
- **Industry-Level Solution**: Pass `context.applicationContext`, add `verticalScroll(rememberScrollState())`, add `contentDescription` on the mic/stop control, and wire `cancel()`/`release()` once Module 8 is updated.

---

### 9.8 Hardcoded Fake Version Strings & Accessibility Gaps
- **Severity**: Medium / Low
- **Location**: `ControlsScreen.kt:49`, `SettingsScreen.kt:57`, `SettingsScreen.kt:171`, `HomeScreen.kt:215-285`
- **Problem**:
  - `ControlsScreen` displays `"ENGINE CONFIGURATION V2.4"`, while `SettingsScreen` displays `"ENGINE CONFIGURATION V2.6"` and `"TERMINAL BUILD // 8104"`.
  - Interactive cards/switches lack `contentDescription` / semantic `Role` labels for TalkBack.
- **Industry-Level Solution**: Use real `BuildConfig.VERSION_NAME` and `BuildConfig.VERSION_CODE`, and add proper `semantics` / `contentDescription` labels.

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 9.1 `SettingsScreen` Background Process switch | Fixed | Wired directly to `isRunning` and `onToggleService` from `MainActivity` |
| 9.2 Stale one-shot `remember` prefs | Fixed | `Home`, `Controls`, `Activity`, and `Settings` observe `Settings.settingsVersion` |
| 9.3 `ActivityScreen` fake placeholder data | Fixed | Shows real `AudioProfile`, `isRunningFlow`, engine mode, and live `mm:ss` timer; guarded `stepPx.coerceAtLeast(1)` |
| 9.4 `HomeScreen` 200ms poll & dead timer | Fixed | Removed `Settings.isServiceRunning` polling and dead timer loop; polls `isMusicActive` every 750ms only while running |
| 9.5 `ControlsScreen` slider write spam | Fixed | Persists sensitivity once in `onValueChangeFinished` |
| 9.6 Incomplete Factory Reset / no confirm | Fixed | Added confirmation `AlertDialog`, stops service if active, calls atomic `Settings.resetAll()` |
| 9.7 `VoiceEnrollmentScreen` scroll / `Context` | Partially Fixed | Uses `applicationContext`, `verticalScroll` (fixed `Spacer(weight)` inside scroll), mic `contentDescription`; `cancel()`/`release()` waits on Module 8 |
| 9.8 Fake version strings & semantics | Fixed | Displays real `BuildConfig.VERSION_NAME` / `VERSION_CODE`; added `Role` / `contentDescription` / `stateDescription` |

**Verification**: Debug APK build intentionally skipped per user request (will run in batch).
