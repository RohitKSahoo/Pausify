# Module 3 Audit — Persistent Settings & Profile State

> **Scope**: `SharedPreferences` persistence, acoustic profile presets, custom parameter storage/validation, embedding serialization/caching, and profile broadcast constants.
> **Files Audited**:
> - [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt)
> - [AudioProfile.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioProfile.kt)
> - [ProfileIntent.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ProfileIntent.kt)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 3 | `CUSTOM` profile `-1` sentinel leak, zero validation/clamping (`NaN`/`0`/negative crashes & stuck pauses), inverted `AudioProfile.vadAggressiveness` values |
| **High** | 4 | Uncached CSV parsing of 192-d embedding on hot path + no finiteness check, non-atomic enrollment write & incomplete reset, non-reactive persistence + transient `service_running` stored on disk, UI controls (`Timeout`/`Sensitivity`/`Duck`/`Auto Resume`/`Engine Mode`) disconnected from presets |
| **Medium** | 3 | `Log.i` spam every 1s in production, `DEFAULT_AUTO_RESUME = false` surprise UX when wired, plaintext embedding without model version metadata |
| **Low** | 2 | Dead `ProfileIntent.kt` constants, no-op `Settings.migrate()` & magic integer `engineMode` values |

---

## Detailed Findings & Industry-Level Solutions

### 3.1 `AudioProfile.CUSTOM` Uses `-1` Sentinels That Leak Into Detection Logic
- **Severity**: Critical
- **Location**: [AudioProfile.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioProfile.kt#L50-L57), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L306-L307)
- **Problem**: `AudioProfile.CUSTOM` sets `vadAggressiveness = -1`, `minSpeechMs = -1L`, `minVoiceEnergy = -1`, and `pauseHoldMs = -1L` with a comment warning *"MUST NOT be used directly"*. Yet `VoiceMonitorService.onSpeechDetected()` reads `currentProfile.minVoiceEnergy` directly.
- **Failed Edge Cases**:
  - When `CUSTOM` is selected, `ambientLimit = (-1 * 1.1f).toInt() = -1`. Every audio frame (`rms >= 0`) satisfies `rms >= ambientLimit`, keeping media paused/ducked indefinitely.
  - Any future caller reading `profile.minSpeechMs` or `profile.pauseHoldMs` hits negative durations.
- **Industry-Level Solution**:
  - Provide explicit resolution helpers (`resolveMinVoiceEnergy(customEnergy)`, `resolveMinSpeechMs(customMinSpeechMs)`, `resolveVadAggressiveness(customVadMode)`) or compute a resolved `ResolvedAudioConfig` data class once whenever profile/settings change. Never pass raw sentinel values downstream.

---

### 3.2 Zero Input Validation or Clamping on Numeric Settings
- **Severity**: Critical
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L114-L269)
- **Problem**: Every getter and setter writes/reads raw `Int`, `Long`, and `Float` values without range or finiteness validation.
- **Failed Edge Cases**:
  - `custom_voice_sensitivity <= 0f` or `NaN` → `VadProcessor.applyCustomProfile()` divides `minSpeech / sensitivity`, producing `Infinity`, `NaN`, or negative duration.
  - `custom_pause_sec <= 0` → immediate resume loop on every speech frame.
  - `custom_min_energy <= 0` → triggers speech on complete silence.
  - `custom_vad_mode` outside `0..3` → invalid aggressiveness mode.
  - `ml_confidence_threshold` / `speaker_similarity_threshold` outside `0f..1f` or `NaN` → silently rejects or accepts 100% of audio.
  - `engine_mode` outside `{1, 2}` → undefined behavior.
- **Industry-Level Solution**:
  - Enforce `coerceIn(...)` (and `isFinite()` for floats) inside **both** setters and getters in `Settings.kt`, backed by named constants (`MIN_SENSITIVITY`, `MAX_SENSITIVITY`, `MODE_ADAPTIVE_FOCUS`, `MODE_STRICT_SILENCE`, etc.).

---

### 3.3 Inverted `AudioProfile.vadAggressiveness` Semantics
- **Severity**: Critical (Acoustic Bug)
- **Location**: [AudioProfile.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioProfile.kt#L21-L43)
- **Problem**: The comment states `0 = least, 3 = most` aggressive noise rejection, yet:
  - `QUIET` has `vadAggressiveness = 3` (most aggressive rejection — opposite of what a quiet room needs!).
  - `TRAFFIC` (`Outdoors`) has `vadAggressiveness = 1` (least aggressive — allows the most street noise!).
  - Compare with `CHANGELOG.md`, which explicitly describes Quiet = more sensitive, Traffic = maximum noise rejection.
- **Failed Edge Cases**:
  - Once `WebRtcVadWrapper` (or real `libwebrtc_vad` in Module 6) respects `vadAggressiveness`, `QUIET` would drop soft speech while `TRAFFIC` would trigger constantly on road noise.
- **Industry-Level Solution**:
  - Set `QUIET = 1`, `BUSY = 2`, `TRAFFIC = 3`.
  - Also persist a stable `id: String` (`"quiet"`, `"busy"`, `"traffic"`, `"custom"`) with `AudioProfile.fromStorage(raw)` (no `!!`, safe against enum refactors/R8).

---

### 3.4 Uncached CSV Embedding Parsing & Missing Integrity Checks
- **Severity**: High (Performance + Reliability)
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L156-L171)
- **Problem**:
  - `getUserEmbedding()` splits a comma-separated string of 192 floats and allocates `List<String>` + `List<Float>` + `FloatArray` on **every** speaker verification call.
  - Does not reject empty strings, `NaN`/`Infinity`, or truncated/corrupted vectors.
  - Does not track embedding/model version metadata (replacing `speaker.onnx` later compares incompatible vector spaces silently).
- **Failed Edge Cases**:
  - Corrupted preference string `"1.0,NaN,0.5"` parses successfully without throwing, causing cosine similarity to return `NaN` (`NaN >= threshold` is always `false`, rejecting even the enrolled owner forever!).
  - Frequent GC allocations on real-time audio path.
- **Industry-Level Solution**:
  - Cache the parsed `FloatArray?` in memory (`@Volatile` / synchronized) and return a defensive copy (or read-only usage), invalidated only on `setUserEmbedding()`, `saveEnrollment()`, `clearUserEmbedding()`, or `resetAll()`.
  - Reject empty lists and any non-finite float (`!v.isFinite()`).
  - For future-proofing (post-MVP), store embedding alongside a `modelVersion`/hash in binary (`noBackupFilesDir`) rather than plaintext CSV.

---

### 3.5 Non-Atomic Enrollment Write & Incomplete Reset
- **Severity**: High (Data Integrity)
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L164-L171), `SettingsScreen.kt:152-160`
- **Problem**:
  - `VoiceEnrollmentManager` writes `setUserEmbedding()` and `setSpeakerVerificationEnabled(true)` in two separate `SharedPreferences.edit().apply()` calls.
  - `Settings` has no `resetAll(context)` method, so `SettingsScreen` manually resets 9 keys and **forgets** 5 (`custom_min_speech_ms`, `custom_min_energy`, `custom_vad_mode`, `ml_confidence_threshold`, `speaker_similarity_threshold`).
- **Failed Edge Cases**:
  - Process death between the two writes leaves an enrolled embedding marked disabled or vice versa.
  - Factory Reset leaves stale custom thresholds and ML/speaker thresholds intact.
- **Industry-Level Solution**:
  - Add atomic `saveEnrollment(context, embedding, enabled = true)` and `resetAll(context)` methods using a single `.edit()...apply()` transaction.

---

### 3.6 Transient `service_running` Persisted to Disk & Non-Reactive Settings
- **Severity**: High (Stale State & UX Bug)
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L81-L94)
- **Problem**:
  - Storing `service_running` in `SharedPreferences` means an OS force-stop, crash, or battery-killer termination leaves `service_running = true` permanently on disk.
  - `HomeScreen` polls `Settings.isServiceRunning()` every 200ms, fighting with `VoiceMonitorService.isRunningFlow`.
  - No reactive signal exists when preferences change, so `SettingsScreen` stays stale after voice enrollment or factory reset.
- **Failed Edge Cases**:
  - App killed by OEM battery manager → relaunch shows `ACTIVE.` when the service is dead.
- **Industry-Level Solution**:
  - Make `VoiceMonitorService.isRunningFlow` the **single source of truth** for runtime running state (`Settings.isServiceRunning` delegates to it; `KEY_SERVICE_RUNNING` is cleared during migration).
  - Expose `Settings.settingsVersion: StateFlow<Long>` bumped on every write so UI screens & the service can react without polling loops. (Long-term migration option: Jetpack DataStore Preferences.)

---

### 3.7 Disconnected Settings Keys vs `HomeScreen` / `ControlsScreen` / `SettingsScreen`
- **Severity**: High (Broken Feature Wiring)
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L173-L269), `ControlsScreen.kt`, `SettingsScreen.kt`
- **Problem**:
  - `ControlsScreen`'s **Sensitivity** writes `custom_voice_sensitivity`.
  - `SettingsScreen`'s **Timeout** writes `custom_pause_sec`.
  - `ControlsScreen`'s **Duck Volume**, **Auto Resume**, and **Engine Modes** write their respective keys.
  - Previously, `VoiceMonitorService` ignored **all five** when using `QUIET`/`BUSY`/`TRAFFIC` (and `HomeScreen` hides `CUSTOM`, so users could never reach custom mode).
- **Industry-Level Solution**:
  - Apply `sensitivity` as a multiplier on top of the selected profile's `minSpeechMs` (neutral at default `1.0f`).
  - Always honor `custom_pause_sec` (Timeout), `duck_volume_enabled`, `auto_resume_enabled`, and `engine_mode` in `VoiceMonitorService` (see Module 4 fixes).

---

### 3.8 Production `Log.i` Spam on Every Poll Cycle
- **Severity**: Medium
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L70), [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L186)
- **Problem**: `getSelectedProfile()` emits `Log.i` every single second from `musicMonitorLoop` continuously, and `getCustomPauseDurationMs()` emits `Log.i` on every read.
- **Industry-Level Solution**:
  - Gate debug logs behind `BuildConfig.DEBUG` and remove unconditional `Log.i` from getters called on loops.

---

### 3.9 `DEFAULT_AUTO_RESUME = false` Causes Confusing UX Once Wired
- **Severity**: Medium
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L42)
- **Problem**: `DEFAULT_AUTO_RESUME` is `false`. Previously this had no effect because `VoiceMonitorService` always resumed automatically. Once `VoiceMonitorService` actually honors `isAutoResumeEnabled()`, a `false` default would leave first-time users' music **permanently paused** after a single word!
- **Industry-Level Solution**:
  - Change `DEFAULT_AUTO_RESUME` to `true` (matches the core promise of Pausify — pause while talking, resume after silence — while letting users explicitly turn it off for manual resume).

---

### 3.10 Plaintext Voiceprint Storage Without Model Version Metadata
- **Severity**: Medium (Security / Future Upgrade Path)
- **Location**: [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L24), [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L156-L171)
- **Problem**: Biometric-adjacent voiceprint embeddings are stored as plaintext comma-separated floats inside `SharedPreferences` (already excluded from cloud backup in Module 1).
- **Industry-Level Solution**:
  - Keep excluded from backup (done in Module 1). For a production Play Store release, migrate embedding storage to a binary file in `context.noBackupFilesDir` encrypted via Android Keystore / `EncryptedFile` with a model-version header so future ONNX model updates cleanly prompt re-enrollment.

---

### 3.11 Dead `ProfileIntent.kt`, No-Op `migrate()`, and Magic Numbers
- **Severity**: Low
- **Location**: [ProfileIntent.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ProfileIntent.kt), [Settings.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt#L275-L278)
- **Problem**:
  - `ProfileIntent` constants are never sent or received anywhere in the codebase.
  - `Settings.migrate()` is an empty `Log.i` call with no schema version key.
  - `engineMode` uses magic integers `1` / `2` with no named constants.
- **Industry-Level Solution**:
  - Add `KEY_PREFS_VERSION` and clear stale `KEY_SERVICE_RUNNING` during `migrate()`.
  - Export `MODE_ADAPTIVE_FOCUS = 1` and `MODE_STRICT_SILENCE = 2` constants.
  - Mark `ProfileIntent` clearly as legacy/deprecated (same-process profile hot-reload uses `Settings` + `VoiceMonitorService`).

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 3.1 `CUSTOM` `-1` sentinel leak | Fixed | Added `resolveMinVoiceEnergy` / `resolveMinSpeechMs` / `resolveVadAggressiveness` / `resolvePauseHoldMs` helpers on `AudioProfile` |
| 3.2 Zero numeric validation | Fixed | Added `coerceIn(...)` and `isFinite()` sanitization on all numeric getters and setters with named bounds |
| 3.3 Inverted `vadAggressiveness` | Fixed | Corrected `QUIET = 1`, `BUSY = 2`, `TRAFFIC = 3`; added stable `id` + `AudioProfile.fromStorage()` |
| 3.4 Uncached embedding CSV & NaN check | Fixed | Added `@Volatile` in-memory cache (returning defensive copy) and `isFinite()` / non-empty checks |
| 3.5 Non-atomic enroll & incomplete reset | Fixed (API ready) | Added atomic `saveEnrollment()` and `resetAll()`; callers (`VoiceEnrollmentManager`, `SettingsScreen`) will switch to them in Modules 8/9 |
| 3.6 Persisted `service_running` & non-reactive | Fixed | `Settings.isServiceRunning` delegates to `VoiceMonitorService.isRunningFlow.value`; `migrate()` drops stale key; added `settingsVersion: StateFlow<Long>` |
| 3.7 Disconnected UI controls | Fixed | `VoiceMonitorService` now honors `duckVolume`, `autoResume`, `pauseHoldMs`, `sensitivity`, and `engineMode` |
| 3.8 `Log.i` spam in loop | Fixed | Removed getter loop logs; gated verbose logs behind `BuildConfig.DEBUG` |
| 3.9 `DEFAULT_AUTO_RESUME = false` | Fixed | Changed default to `true` and migrated unset v1 prefs |
| 3.10 Plaintext embedding storage | Deferred | Excluded from cloud backup (Module 1); encrypted `noBackupFilesDir` + model version header recommended pre-Play Store |
| 3.11 Dead `ProfileIntent`, no-op `migrate()`, magic ints | Fixed | Added `KEY_PREFS_VERSION` migration, `MODE_ADAPTIVE_FOCUS`/`MODE_STRICT_SILENCE` constants, and `@Deprecated` KDoc on `ProfileIntent` |

**Verification**: Debug APK build intentionally skipped per user request (will build in batch after remaining modules).
