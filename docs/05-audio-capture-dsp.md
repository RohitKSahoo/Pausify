# Module 5 Audit — Real-Time Audio Capture & DSP Features

> **Scope**: `AudioRecord` microphone streaming, frame chunking, thread lifecycle, timestamping, and deterministic PCM feature extraction.
> **Files Audited**:
> - [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt)
> - [AudioFeatureExtractor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioFeatureExtractor.kt)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 3 | Wrong `AudioSource` (`MIC` vs `VOICE_RECOGNITION`), blocking `read()` shutdown order + `AudioRecord` leak on re-init, wall-clock burst timestamps breaking FSM durations |
| **High** | 4 | `Thread.MAX_PRIORITY` starvation risk, infinite busy loop when `read() == 0`, empty-array crash/`NaN` in `AudioFeatureExtractor` + duplicated RMS/ZCR, Android 10+ silent-zero mic contention undetectable |
| **Medium** | 2 | Redundant double-copy per frame (50 allocs/sec), non-`@Volatile` `audioRecord` reference across threads |
| **Low** | 1 | `AudioFeatureExtractor` unused across the codebase |

---

## Detailed Findings & Industry-Level Solutions

### 5.1 Wrong `AudioSource` (`MIC` Instead of `VOICE_RECOGNITION`)
- **Severity**: Critical (Audio Quality & Compatibility)
- **Location**: [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L85)
- **Problem**: Uses `MediaRecorder.AudioSource.MIC`. On many Android OEMs, `MIC` applies aggressive AGC (automatic gain control) pumping and vendor tuning designed for video/memo recording, which distorts quiet speech onsets and boosts background noise floors during pauses.
- **Industry-Level Solution**: Use `MediaRecorder.AudioSource.VOICE_RECOGNITION` (standard for on-device VAD/wake-word/speaker verification pipelines — flat frequency response and minimal unwanted AGC pumping).

---

### 5.2 Shutdown Deadlock Delay & `AudioRecord` Native Handle Leak
- **Severity**: Critical (Lifecycle & Mic Leak)
- **Location**: [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L58-L115), [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L166-L197)
- **Problem**:
  - `stopCapture()` calls `thread.join(1000)` **before** `audioRecord?.stop()`. Because `AudioRecord.read()` is a blocking native call, `join(1000)` stalls for the entire 1 second (and `thread.interrupt()` does not unblock a native HAL read) before stopping the recorder.
  - Calling `initialize()` a second time (e.g., retry in `VoiceEnrollmentManager`) overwrites `audioRecord` **without** releasing the previous instance, leaking a native microphone session.
  - `audioRecord` is not marked `@Volatile`, creating a visibility hazard between `captureLoop` and `stopCapture`/`cleanup`.
- **Industry-Level Solution**:
  - Mark `audioRecord` `@Volatile`.
  - In `stopCapture()`, call `audioRecord?.stop()` **before** `thread.join(...)` so the blocked `read()` returns immediately.
  - In `initialize()`, call `cleanup()` if a prior `audioRecord` exists before allocating a new one.

---

### 5.3 Non-Monotonic Wall-Clock Burst Timestamps
- **Severity**: Critical (Timing Accuracy)
- **Location**: [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L254)
- **Problem**: Every emitted 20ms frame uses `System.currentTimeMillis()`.
  - When `AudioRecord.read()` returns >320 samples (common on HAL bursts), multiple 20ms frames get emitted in the same millisecond with **identical timestamps**, corrupting duration checks in `SpeechStateMachine`.
  - Wall-clock time can jump forwards/backwards via NTP or timezone adjustments, freezing or falsely triggering `minSpeechDurationMs`.
- **Industry-Level Solution**: Use monotonic **`SystemClock.elapsedRealtime()`**, advancing per emitted frame when draining a multi-frame read burst so timestamps always reflect real audio sample spacing (20ms/frame).

---

### 5.4 `Thread.MAX_PRIORITY` Starvation & No Backoff on Zero Reads
- **Severity**: High
- **Location**: [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L148), [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L276-L279)
- **Problem**:
  - `Thread.MAX_PRIORITY` (Java priority 10) ignores Android's audio scheduling cgroups and can starve UI/main threads on budget cores.
  - If `AudioRecord.read()` persistently returns `0` (broken/wedged HAL state), `captureLoop()` spins every `1ms` indefinitely with no cap or error escalation.
- **Industry-Level Solution**:
  - Use `Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)` inside `captureLoop()` (standard Android audio thread priority).
  - Track consecutive zero-sample reads; sleep `5ms` and report `onCaptureError` after sustained stall (e.g., 200 consecutive zeros ≈ 1s).

---

### 5.5 `AudioFeatureExtractor` Empty-Array Crash, Silent `NaN` & Code Duplication
- **Severity**: High
- **Location**: [AudioFeatureExtractor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioFeatureExtractor.kt#L15-L46)
- **Problem**:
  - `applyPreEmphasis(ShortArray(0))` throws `ArrayIndexOutOfBoundsException`.
  - `calculateZCR(ShortArray(0))` returns `NaN` (`0f / 0`).
  - `calculateRms(ShortArray(0))` computes `sqrt(0.0 / 0) = NaN` (silently coerced to `0` by `.toInt()`).
  - `AudioFeatureExtractor` is **never called**; RMS and ZCR are copy-pasted across `VadProcessor`, `WebRtcVadWrapper`, and `VoiceEnrollmentManager`.
- **Industry-Level Solution**:
  - Guard all functions with `if (samples.isEmpty()) return ...`.
  - Add `calculateRmsDouble(samples)` if sub-integer precision is needed, and reuse `AudioFeatureExtractor` as the single DSP utility across all audio classes.

---

### 5.6 Redundant Double Array Copy Per 20ms Frame
- **Severity**: Medium (GC Churn)
- **Location**: [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt#L241-L254)
- **Problem**: Copies `tempBuffer` → `audioBuffer`, then calls `audioBuffer.clone()` on every frame (50 copies + 50 allocations/sec).
- **Industry-Level Solution**: Copy directly via `tempBuffer.copyOfRange(0, FRAME_SIZE_SAMPLES)` (single copy, zero redundant `audioBuffer` staging array).

---

### 5.7 Android 10+ Silent-Zero Mic Contention (Documented Edge Case)
- **Severity**: High (Platform Behavior)
- **Location**: [AudioCapture.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt)
- **Problem**: On Android 10+ (API 29+), when a higher-priority app (call, Assistant, recorder) claims the microphone, `AudioRecord.read()` may silently deliver all-zero PCM frames instead of failing.
- **Industry-Level Solution**: Register an `AudioManager.AudioRecordingCallback` on API 29+ to observe `isClientSilenced` and surface status or pause processing gracefully (recommended follow-up during real-device tuning in Module 11/testing).

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 5.1 `AudioSource.MIC` vs `VOICE_RECOGNITION` | Fixed | Uses `VOICE_RECOGNITION` with safe fallback to `MIC` if init fails |
| 5.2 Shutdown order & `AudioRecord` leak | Fixed | Marked `audioRecord` `@Volatile`; calls `stop()` **before** `join(1_000L)`; calls `cleanup()` before re-init |
| 5.3 Wall-clock burst timestamps | Fixed | Uses monotonic `SystemClock.elapsedRealtime()` advancing 20ms per emitted frame in bursts |
| 5.4 `MAX_PRIORITY` & zero-read spin | Fixed | Uses `Process.THREAD_PRIORITY_AUDIO`; 5ms backoff + error after 200 consecutive zero reads |
| 5.5 `AudioFeatureExtractor` empty-array/NaN bugs | Fixed | Added empty-array guards and `calculateRmsDouble()`; reused across `VadProcessor` and `WebRtcVadWrapper` |
| 5.6 Redundant double frame copy | Fixed | Emits `tempBuffer.copyOfRange(0, FRAME_SIZE_SAMPLES)` directly |
| 5.7 Android 10+ silent-zero mic contention | Deferred | Recommended follow-up (`AudioRecordingCallback` / `isClientSilenced`) during real-device testing |

**Verification**: Debug APK build intentionally skipped per user request (will build in batch after remaining modules).
