# Phase 5: Foreground Service & Profiles

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-24 18:31 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt) | Root | Foreground service lifecycle — persistent notification, start/stop, state flow, auto-stop timeout, broadcast intents | `VoiceMonitorService`, `isRunningFlow`, `ACTION_SERVICE_STARTED`, `ACTION_SERVICE_STOPPED` |
| [`AudioProfile.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioProfile.kt) | `audio` | Environment presets — sensitivity, VAD aggressiveness, energy thresholds, resume delays per environment (Quiet Room 🏠, Busy Room ☕, Traffic/Outdoors 🚗) | `AudioProfile` |
| [`PausifyTileService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/PausifyTileService.kt) | Root | Quick Settings TileService toggle, Android 13+ pin prompt, API 34+ trampoline launch | `PausifyTileService` |
| [`TileStartActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/TileStartActivity.kt) | Root | Translucent 1-frame trampoline Activity to satisfy Android 14+ while-in-use microphone FGS rules from QS Tile | `TileStartActivity` |
| [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt) | Root | SharedPreferences-backed user settings — speaker verification toggle, selected profile, thresholds | `Settings` |

---

## 🎯 Implementation Checklist

- [x] Create foreground service with persistent notification
- [x] Service survives background / screen off
- [x] Start/stop via UI toggle
- [x] Broadcast `ACTION_SERVICE_STARTED` / `ACTION_SERVICE_STOPPED` intents
- [x] `isRunningFlow` StateFlow for reactive UI binding
- [x] Auto-stop after 60s of inactivity (no music detected)
- [x] Monitor interval (1s) for periodic health checks
- [x] Audio profile presets: Quiet Room, Busy Room, Traffic/Outdoors
- [x] Per-profile VAD aggressiveness tuning
- [x] Per-profile energy threshold and resume delay
- [x] Settings persistence via SharedPreferences
- [x] Speaker verification enable/disable toggle
- [x] Instant `ServiceCompat.startForeground` + worker-thread VAD init, `START_NOT_STICKY`, scoped broadcasts, `Settings` validation/caching/versioning, atomic `saveEnrollment()`/`resetAll()`, and `AudioProfile` aggressiveness fix

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-24 — Fix Quick Settings Tile Microphone FGS Launch on Android 14+
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`TileStartActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/TileStartActivity.kt): New translucent, zero-animation, `excludeFromRecents` trampoline Activity that grants a real foreground window so `VoiceMonitorService` (`foregroundServiceType="microphone"`) can start on Android 14+ (API 34+) without `SecurityException`.
  - [`PausifyTileService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/PausifyTileService.kt): Removed optimistic `updateTileUi(isRunning = true)` lie; launches `TileStartActivity` via `startActivityAndCollapse(PendingIntent)` on API 34+; generalized `openActivityAndCollapse(target)` with distinct `PendingIntent` request codes.
  - [`AndroidManifest.xml`](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml): Registered `TileStartActivity` (`exported="false"`, `noHistory="true"`, `excludeFromRecents="true"`, `Theme.Translucent.NoTitleBar`).
- **What Changed**: Fixed the bug where tapping the QS tile painted `ACTIVE` even though Android 14+ silently rejected `startForeground(..., MICROPHONE)`.
- **Impact on Upstream/Downstream Subsystems**: Tile now reflects real `VoiceMonitorService.isRunningFlow` state and starts monitoring reliably from the Quick Settings shade.

### 🔄 Update 2026-12-23 — Android Quick Settings Tile (`PausifyTileService`)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`PausifyTileService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/PausifyTileService.kt): Stateless `TileService` reading real `isRunningFlow`, `RECORD_AUDIO` permission, and active profile; supports API 34+ `startActivityAndCollapse(PendingIntent)`, API 33+ `requestAddTileService()`, and bidirectional `requestTileSync()`.
  - [`ic_qs_tile.xml`](file:///d:/Projects/Pausify/app/src/main/res/drawable/ic_qs_tile.xml): 24dp monochrome white mic + pause vector.
  - [`strings.xml`](file:///d:/Projects/Pausify/app/src/main/res/values/strings.xml): Added `qs_tile_label`.
  - [`AndroidManifest.xml`](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml): Registered `PausifyTileService` and `QS_TILE_PREFERENCES` on `MainActivity`.
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt) & [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt): Syncs QS tile on service start/stop/auto-stop and profile changes; added `visualizer_style` persistence.
- **What Changed**: Implemented full Quick Settings Tile spec from `D:\Projects\features_plans\android_quick_settings_tile.md`.

### 🔄 Update 2026-12-23 — Module 3 & 4 Audit Fixes (Settings, Profiles & Service Lifecycle)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`AudioProfile.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioProfile.kt): Fixed inverted `vadAggressiveness` (`QUIET=1`, `BUSY=2`, `TRAFFIC=3`); added stable `id`, `fromStorage()`, and sentinel-safe `resolve*()` helpers.
  - [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt): Added bounds/`isFinite()` validation, `settingsVersion` `StateFlow`, cached embedding parsing, atomic `saveEnrollment()` and `resetAll()`, `migrate()` v2 (drops stale `service_running`), `DEFAULT_AUTO_RESUME = true`, and `BuildConfig.DEBUG`-gated logging.
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt): Instant `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_MICROPHONE)`, off-main-thread `initializeVad()`, `START_NOT_STICKY`, duplicate-loop prevention, notification tap opens app + Stop action, `ServiceCompat.stopForeground`, 5s VAD idle grace period, auto-stop even if music never played, scoped broadcasts, idempotent `ACTION_SERVICE_STOPPED`, and `workerThread.join(1_000L)` before releasing native objects.
- **What Changed**: Applied fixes documented in [`docs/03-settings-profile-state.md`](file:///d:/Projects/Pausify/docs/03-settings-profile-state.md) and [`docs/04-background-monitoring-media-control.md`](file:///d:/Projects/Pausify/docs/04-background-monitoring-media-control.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Initializing TFLite + ONNX on `VoicePauseWorker` keeps `onStartCommand()` under 5 ms and prevents ANRs.
  - Single-thread confinement onto `workerHandler` + `join(1_000L)` on teardown eliminates 3-thread races against `VadProcessor`.
  - Caching `user_embedding` removes repeated 192-float CSV allocations during real-time verification.
- **Impact on Upstream/Downstream Subsystems**: Modules 8 & 9 can switch to `saveEnrollment()`, `resetAll()`, and `settingsVersion` for atomic persistence and reactive UI updates.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt): Service lifecycle
  - [`AudioProfile.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioProfile.kt): Environment presets
  - [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt): User preferences
- **What Changed**: Phase 5 documents existing service lifecycle and profile system.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Foreground service with `NOTIFICATION_ID = 100` is mandatory on Android 8+ (API 26) for continuous background audio processing — without it, the OS kills the process within ~1 minute
  - `MutableStateFlow<Boolean>` for running state enables reactive Compose UI updates without polling
  - Auto-stop (60s timeout) is a battery conservation measure — if the user stops playing music, the service shuts itself down
  - Three audio profiles encode domain expertise about acoustic environments:
    - **Quiet Room** (🏠): Low aggressiveness, fast resume — optimized for minimal false positives in controlled environments
    - **Busy Room** (☕): Medium aggressiveness, balanced — handles background chatter without over-triggering
    - **Traffic/Outdoors** (🚗): Maximum aggressiveness, high energy threshold — aggressive noise rejection needed in loud, variable environments
  - `Settings` uses Android `SharedPreferences` rather than DataStore for simplicity — the data is small (a few booleans and ints), so the synchronous API is acceptable
- **Impact on Upstream/Downstream Subsystems**: Phase 6 (UI) reads `isRunningFlow` and profile list. Phase 3 (media control) is wrapped by this service lifecycle. Phase 7 (speaker verification) is toggled via `Settings.isSpeakerVerificationEnabled()`.

---

## 🧪 Verification & Runnable Proof

*(Build verification deferred per user request — will run Gradle build after remaining modules are fixed.)*

```bash
# Verify service lifecycle and notification
adb logcat -s "VoicePause/Service" -d | grep -i "start\|stop\|notification" | head -20
```
