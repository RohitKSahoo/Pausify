# Module 4 Audit — Background Monitoring & Media Control Service

> **Scope**: Foreground service lifecycle, notification management, thread safety, audio focus negotiation, pause/resume state machine, profile hot-reload, auto-stop policy, and internal broadcasts.
> **Files Audited**:
> - [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 5 | Main-thread 25 MB ML model loading in `onStartCommand()` (ANR), cross-thread race conditions across 3 threads, duplicate `musicMonitorLoop` polling loops, empty `OnAudioFocusChangeListener`, `START_STICKY` mic FGS restart crash on Android 14+ |
| **High** | 6 | Unwired UI controls (`Duck Volume`, `Auto Resume`, `Timeout`, `Sensitivity`, `Engine Mode`), `CUSTOM` `-1` sentinel leak, notification tap kills service instead of opening app, `stopForeground(true)` deprecation & missing `ACTION_STOP_SERVICE` foreground guard, missing phone-call (`MODE_NORMAL`) check, auto-stop never fires if music never starts + `AudioRecord` thrashing on 1s gaps |
| **Medium** | 3 | `reloadProfileLive()` continues after init failure, `onDestroy()` skips `ACTION_SERVICE_STOPPED`, unscoped implicit broadcasts |
| **Low** | 2 | Dead `userVoiceLocked` field, recreating `NotificationChannel` on every update |

---

## Detailed Findings & Industry-Level Solutions

### 4.1 Synchronous 25 MB ML Model Loading on the Main Thread in `onStartCommand()`
- **Severity**: Critical (ANR & Startup Freeze)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L96-L97), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L164-L172)
- **Problem**: `onStartCommand()` runs on the **main thread** and calls `initializeVad()`, which loads `yamnet.tflite` (3.94 MB) **and** `speaker.onnx` (20.99 MB, plus NNAPI graph init) synchronously!
- **Failed Edge Cases**:
  - Tapping Start freezes the entire UI (including the gradient ripple animation) for 1–5+ seconds.
  - Triggers Android **ANR** dialogs on mid-range/low-end phones.
  - Repeated calls while `startForeground` hasn't finished can trip Android 12+'s strict 5–10s `ForegroundServiceDidNotStartInTimeException` window.
- **Industry-Level Solution**:
  - Call `ServiceCompat.startForeground(...)` **immediately** (<5 ms) inside `onStartCommand()`.
  - Post `initializeVad()` and `musicMonitorLoop` onto the `VoicePauseWorker` background `HandlerThread`.

---

### 4.2 Unsynchronized Cross-Thread State Access (3-Thread Race Condition)
- **Severity**: Critical (Crashes & Stuck Media State)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L35-L59), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L303-L335)
- **Problem**: Mutable fields (`pausedByVoice`, `audioFocusRequest`, `resumeRunnable`, `currentProfile`, `vadProcessor`, `pauseHoldMs`, `lastMusicActiveTime`) are mutated across **three** different threads with zero synchronization:
  1. **Main thread**: `onCreate`, `onStartCommand`, `onDestroy`, and `SpeakerVerifier.verify()` callbacks (`withContext(Dispatchers.Main)`).
  2. **`AudioCaptureThread`**: `onSpeechDetected()` (when ML/speaker fallback runs inline) and `onVadError()`.
  3. **`VoicePauseWorker` HandlerThread**: `musicMonitorLoop`, `reloadProfileLive()`, and `resumeRunnable`.
- **Failed Edge Cases**:
  - `vadProcessor.release()` runs on Main/Worker thread while `AudioCaptureThread` calls `onSpeechDetected()` or `reloadProfileLive()` swaps `vadProcessor`.
  - Lost `resumeRunnable` cancellation → music resumes immediately after user starts speaking again, or stays paused forever.
  - Double `requestAudioFocus()` overwriting `audioFocusRequest` so the original request is leaked and never abandoned!
- **Industry-Level Solution**:
  - Apply **single-thread confinement**: marshal all callbacks (`onSpeechDetected`, `onVadError`, `onAudioFocusChange`), lifecycle commands, monitoring ticks, and profile reloads onto `workerHandler` (`VoicePauseWorker`).
  - Use a `@Volatile` `isShuttingDown` guard to ignore late callbacks queued during teardown.

---

### 4.3 Duplicate `musicMonitorLoop` Polling Loops & Unchecked `ACTION_STOP_SERVICE`
- **Severity**: Critical (Crash & Resource Leak)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L80-L103)
- **Problem**:
  - Every `onStartCommand()` call unconditionally runs `initializeVad()` and `handler.post(musicMonitorLoop)` without checking if already started or removing previous callbacks. Sending two start intents creates **two concurrent 1s loops** (and leaks the previous `VadProcessor` + `AudioRecord` + TFLite + ONNX instances!).
  - If `ACTION_STOP_SERVICE` arrives before `startForeground()` has been called, calling `stopForeground()` / `stopSelf()` throws `ForegroundServiceDidNotStartInTimeException` on Android 12+.
- **Industry-Level Solution**:
  - Track `isForeground` and `isStarted` flags.
  - Always `handler.removeCallbacks(musicMonitorLoop)` before scheduling.
  - If already started, simply refresh notification / config instead of re-initializing `VadProcessor` and leaking native ML models.
  - On `ACTION_STOP_SERVICE`, ensure safe shutdown without crashing when service isn't foregrounded.

---

### 4.4 Empty `OnAudioFocusChangeListener` Ignores Calls & User Overrides
- **Severity**: Critical (Core Media UX Bug)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L249-L250)
- **Problem**: `.setOnAudioFocusChangeListener { }` discards all audio focus loss events.
- **Failed Edge Cases**:
  - User manually hits **Play** in Spotify/YouTube while Pausify holds focus → `pausedByVoice` stays `true`, notification keeps saying *"Voice detected – Music paused"*, and the stale `audioFocusRequest` is never cleared.
  - Incoming phone call / navigation prompt / another assistant takes focus → Pausify continues holding focus state and later tries to abandon a focus it no longer owns.
- **Industry-Level Solution**:
  - Implement a real `AudioManager.OnAudioFocusChangeListener` that posts onto `workerHandler`: on `AUDIOFOCUS_LOSS`, `AUDIOFOCUS_LOSS_TRANSIENT`, or `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK`, cancel any pending `resumeRunnable`, clear `pausedByVoice` and `audioFocusRequest`, and reset notification text to `Listening (...)`.

---

### 4.5 `START_STICKY` Crashes Microphone FGS Restarts on Android 14+
- **Severity**: Critical (Background Crash on API 34/35)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L102)
- **Problem**: `onStartCommand()` returns `START_STICKY` without checking `RECORD_AUDIO` permission or using typed `ServiceCompat.startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)`. On Android 14/15 (`targetSdk = 35`), OS-initiated restarts of a `microphone` foreground service from the background are blocked and throw `ForegroundServiceStartNotAllowedException` / `SecurityException`.
- **Industry-Level Solution**:
  - Return `START_NOT_STICKY` for user-initiated microphone monitoring sessions (the user explicitly taps Start when listening).
  - Verify `RECORD_AUDIO` permission before calling `ServiceCompat.startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)` and catch `SecurityException` / `ForegroundServiceStartNotAllowedException` cleanly.

---

### 4.6 All Engine Controls (`Duck Volume`, `Auto Resume`, `Timeout`, `Sensitivity`, `Engine Mode`) Ignored
- **Severity**: High (Broken Features)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L124-L133), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L174-L191), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L238-L295)
- **Problem**:
  - `Settings.isDuckVolumeEnabled()` is never read → always requests `AUDIOFOCUS_GAIN_TRANSIENT` (full pause), never `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`.
  - `Settings.isAutoResumeEnabled()` is never read → always auto-resumes on silence timeout.
  - `Settings.getCustomPauseDurationMs()` is ignored for `Quiet` / `Busy` / `Outdoors`.
  - `Settings.getCustomVoiceSensitivity()` is ignored for `Quiet` / `Busy` / `Outdoors`.
  - `Settings.getEngineMode()` (`Adaptive Focus` vs `Strict Silence`) is never read.
- **Industry-Level Solution**:
  - Apply `Settings` centrally inside `resolveActiveConfig()`:
    - **Duck vs Pause**: `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` when `duckVolume == true`, `AUDIOFOCUS_GAIN_TRANSIENT` when `false`.
    - **Auto Resume**: schedule `resumeRunnable` only when `isAutoResumeEnabled == true`; otherwise stay paused/ducked until the user resumes (which fires `AUDIOFOCUS_LOSS`) or stops the service.
    - **Sensitivity**: scale `minSpeechMs = (baseMinSpeechMs / sensitivity).toLong().coerceIn(100L, 2000L)` (neutral at default `1.0f`).
    - **Timeout**: always read `Settings.getCustomPauseDurationMs()` for post-speech hold delay.
    - **Engine Mode**: `MODE_ADAPTIVE_FOCUS` uses `ambientFactor = 1.1f` + near-voice gate; `MODE_STRICT_SILENCE` uses tighter hold (`ambientFactor = 1.0f`, `vadMode = 3`).
  - Also hot-reload when **any** relevant setting changes (via `Settings.settingsVersion`), not just profile enum changes!

---

### 4.7 `CUSTOM` Profile `-1` Sentinel Leak in `onSpeechDetected()`
- **Severity**: High
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L306-L307)
- **Problem**: Uses `currentProfile.minVoiceEnergy` directly (`-1` for `CUSTOM`), causing `ambientLimit = -1`.
- **Industry-Level Solution**: Use resolved `activeMinVoiceEnergy` (from `Settings.getCustomMinEnergy` when `isCustom == true`, else `profile.minVoiceEnergy`).

---

### 4.8 Notification Tap Accidentally Kills the Service
- **Severity**: High (UX Bug)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L373-L389)
- **Problem**: `setContentIntent(stopPendingIntent)` makes tapping the notification body **immediately stop monitoring**, instead of opening the app. There is no distinct Stop action button. Also uses deprecated `stopForeground(true)`.
- **Industry-Level Solution**:
  - Wire `contentIntent` to open `MainActivity` (`FLAG_ACTIVITY_SINGLE_TOP or FLAG_ACTIVITY_CLEAR_TOP`).
  - Add an explicit `.addAction(0, "Stop", stopPendingIntent)` button on the notification.
  - Replace `stopForeground(true)` with `ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)`.

---

### 4.9 No Phone Call / VoIP Mode Guard
- **Severity**: High (Real-World Edge Case)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L207-L263)
- **Problem**: Service does not check `audioManager.mode`. During cellular or VoIP calls (`MODE_IN_CALL`, `MODE_IN_COMMUNICATION`, `MODE_RINGTONE`), running `AudioRecord` fights the call audio pipeline and requesting audio focus disrupts calls.
- **Industry-Level Solution**: Check `audioManager.mode == AudioManager.MODE_NORMAL` inside `musicMonitorLoop` and `pauseMusic()` — temporarily pause VAD capture during active calls/ringing and resume automatically when the call ends.

---

### 4.10 Auto-Stop Never Fires Without Initial Music & 1s Gaps Thrash `AudioRecord`
- **Severity**: High (Battery & Stability)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L210-L229)
- **Problem**:
  - Because auto-stop requires `musicEverPlayed == true`, starting Pausify without ever playing music leaves the foreground mic service running indefinitely.
  - Calling `vadProcessor.stop()` the instant `isMusicActive` flips `false` tears down `AudioCaptureThread` during brief track skips or buffering pauses.
- **Industry-Level Solution**:
  - Drop the `musicEverPlayed` gate (`lastMusicActiveTime` is already initialized on start) so idle sessions always auto-stop after 60s.
  - Add a small grace period (`VAD_IDLE_GRACE_MS = 5_000L`) before stopping `vadProcessor` when music temporarily pauses/buffers.

---

### 4.11 `pauseMusic()` Schedules Resume Even When Focus Request Fails
- **Severity**: High (State Bug)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L316-L328)
- **Problem**: If `requestAudioFocus()` returns `AUDIOFOCUS_REQUEST_FAILED` or `DELAYED`, `pausedByVoice` remains `false`, yet `onSpeechDetected()` still calls `scheduleResume()`.
- **Industry-Level Solution**: Only call `scheduleResume()` when `pausedByVoice == true` (and `isAutoResumeEnabled == true`).

---

### 4.12 `reloadProfileLive()` Continues After `initializeVad()` Failure
- **Severity**: Medium (Crash/Error Handling)
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L148-L157)
- **Problem**: If `initializeVad()` returns `false`, it calls `stopServiceCompletely("VAD init failed")`, but `reloadProfileLive()` keeps executing `applyCustomControlsIfNeeded()` and `vadProcessor.start()` on a stopped service.
- **Industry-Level Solution**: Return `Boolean` from `initializeVad()` and immediately `return` from `reloadProfileLive()` on failure.

---

### 4.13 `onDestroy()` Missing `ACTION_SERVICE_STOPPED` & Unscoped Broadcasts
- **Severity**: Medium
- **Location**: [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L89), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L105-L116), [VoiceMonitorService.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt#L350)
- **Problem**:
  - `sendBroadcast(Intent(ACTION_SERVICE_STARTED))` is unscoped (sent to all apps on the device).
  - Stopping via `stopService()` from `MainActivity` skips `stopServiceCompletely()`, so `ACTION_SERVICE_STOPPED` is never sent.
- **Industry-Level Solution**:
  - Scope all internal broadcasts with `.setPackage(packageName)`.
  - Emit `ACTION_SERVICE_STOPPED` once via an idempotent `stoppedBroadcastSent` flag inside `onDestroy()` / `stopServiceCompletely()`.

---

### 4.14 Minor Hygiene Issues
- **Severity**: Low
- **Dead `userVoiceLocked` field**: Written and logged, never read (`VoiceMonitorService.kt:35`). Remove it.
- **Repeated `NotificationChannel` creation**: `createNotification()` calls `createNotificationChannel()` on every pause/resume update instead of once in `onCreate()`.
- **Notification `SecurityException` safety**: Guard `notificationManager.notify(...)` on API 33+ when notifications are disabled.

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 4.1 Main-thread 25 MB ML init | Fixed | Calls `ServiceCompat.startForeground` immediately; posts `initializeVad()` onto `VoicePauseWorker` |
| 4.2 3-thread race conditions | Fixed | All mutable state confined to `workerHandler`; `@Volatile isShuttingDown` guard + `workerThread.join(1_000L)` before `release()` in `onDestroy()` |
| 4.3 Duplicate `musicMonitorLoop` & stop guard | Fixed | Removes prior `musicMonitorLoop` before posting; tracks `isForeground` & `vadInitialized`; handles `ACTION_STOP_SERVICE` safely |
| 4.4 Empty `OnAudioFocusChangeListener` | Fixed | Resets `pausedByVoice` & `audioFocusRequest` and cancels resume on focus loss |
| 4.5 `START_STICKY` mic FGS crash | Fixed | Returns `START_NOT_STICKY`, checks `RECORD_AUDIO`, uses `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_MICROPHONE)` with exception handling |
| 4.6 Unwired engine controls | Fixed | Wires `duckVolume` (`MAY_DUCK` vs `GAIN_TRANSIENT`), `autoResume`, `pauseHoldMs`, `sensitivity`, and `engineMode` via `ActiveConfig` snapshot + lightweight hot-apply |
| 4.7 `CUSTOM` `-1` sentinel leak | Fixed | Uses `ActiveConfig.minVoiceEnergy` resolved via `AudioProfile.resolveMinVoiceEnergy()` |
| 4.8 Notification tap kills service | Fixed | Tap opens `MainActivity`; added explicit `"Stop"` action button; replaced deprecated `stopForeground(true)` with `ServiceCompat.stopForeground` |
| 4.9 No phone call / VoIP guard | Fixed | Checks `audioManager.mode == MODE_NORMAL`; pauses VAD and releases focus during calls/VoIP |
| 4.10 Auto-stop & `AudioRecord` thrash | Fixed | Auto-stops after 60s idle even if music never started; added 5s `VAD_IDLE_GRACE_MS` |
| 4.11 Resume scheduled on failed focus | Fixed | `pauseMusic()` returns `Boolean`; `scheduleResume()` called only if focus granted and `autoResume` enabled |
| 4.12 `reloadProfileLive()` continues on error | Fixed | Immediately calls `stopServiceOnWorker()` and returns if `initializeVad()` fails |
| 4.13 `onDestroy()` stopped broadcast & scoping | Fixed | Scoped broadcasts with `.setPackage(packageName)`; idempotent `emitStoppedBroadcastOnce()` in `onDestroy()` |
| 4.14 Dead field & repeated channel creation | Fixed | Removed `userVoiceLocked`; creates `NotificationChannel` once in `onCreate()`; guarded `notify()` against `SecurityException` |

**Verification**: Debug APK build intentionally skipped per user request (will build in batch after remaining modules).
