# Module 6 Audit — Voice Activity Detection (VAD) & Native C++ / JNI Layer

> **Scope**: `VadProcessor` orchestration & circular buffer, `SpeechStateMachine` FSM, `WebRtcVadWrapper`, and native C++/JNI build (`CMakeLists.txt`, `webrtc_vad_wrapper.cpp`).
> **Files Audited**:
> - [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt)
> - [SpeechStateMachine.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechStateMachine.kt)
> - [WebRtcVadWrapper.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt)
> - [CMakeLists.txt](file:///d:/Projects/Pausify/app/src/main/cpp/CMakeLists.txt)
> - [webrtc_vad_wrapper.cpp](file:///d:/Projects/Pausify/app/src/main/cpp/webrtc_vad_wrapper.cpp)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 5 | `VadProcessor` drops silent frames before FSM (gets stuck in `SPEECH_PENDING`/`SPEECH_ACTIVE`), YAMNet runs synchronously on `AudioCaptureThread` every 20ms during async speaker verify (buffer overflow + stranger-voice leak), `vadAggressiveness` never passed/honored, `WebRtcVadWrapper` impulse check kills speech onsets, native C++ library is an unreferenced energy stub |
| **High** | 4 | Zero micro-pause/consonant hangover in FSM, stale audio left in `mlBuffer` across stop/start + unsynchronized ring buffer, mixed wall-clock vs monotonic timestamps, post-release callback leak |
| **Medium** | 2 | `VadProcessor` keeps raw `context` (potential Activity leak), `WebRtcVadWrapper` hardcoded tiny energy threshold (`30.0`) & duplicate RMS/ZCR math |
| **Low** | 1 | `SpeechStateMachine` leaves stale `speechStartTime` after cancel/end |

---

## Detailed Findings & Industry-Level Solutions

### 6.1 Silent Frames Dropped Before `SpeechStateMachine.processFrame()`
- **Severity**: Critical (Core Detection Bug)
- **Location**: [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L191)
- **Problem**: `if (rms < minVoiceEnergy) return` exits early **before** calling `speechStateMachine.processFrame(audioFrame, timestamp)`.
- **Failed Edge Cases**:
  - User speaks 100ms → FSM enters `SPEECH_PENDING` (`speechStartTime = t0`). User stays silent for 30 seconds (all frames dropped before reaching FSM). User coughs or says one syllable at `t0 + 30s` → `timestamp - speechStartTime >= 450ms` immediately triggers `SPEECH_ACTIVE` and **falsely pauses music**.
  - Once in `SPEECH_ACTIVE`, silence never resets the FSM back to `IDLE`, so `onSpeechEnded()` **never fires** during normal silence.
- **Industry-Level Solution**: **Always** call `speechStateMachine.processFrame(audioFrame, timestamp, hasEnergy = rms >= minVoiceEnergy)`. When `hasEnergy == false`, treat the frame as non-speech so `SPEECH_PENDING` cancels and `SPEECH_ACTIVE` ends reliably.

---

### 6.2 Synchronous YAMNet Inference on `AudioCaptureThread` + Stranger-Voice Bypass
- **Severity**: Critical (Frame Drops & Security/Accuracy Bug)
- **Location**: [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L246-L299)
- **Problem**:
  - `validateAndNotify()` runs `classifier.confirmSpeech()` **synchronously on `AudioCaptureThread`**, even though YAMNet takes ~30–100 ms and the frame deadline is **20 ms** → causes `AudioRecord` buffer overruns and dropped audio.
  - Because `lastMlInferenceTime` is only updated *after* async `SpeakerVerifier.verify()` returns **true**, every subsequent 20ms frame inside `onSpeechActive()` sees `now - lastMlInferenceTime >= 500ms` and **re-runs YAMNet continuously on the capture thread**.
  - When `SpeakerVerifier.verify()` returns **false** (stranger rejected), if a previous user frame succeeded within the last 500ms, `onSpeechActive()` **still emits `onSpeechDetected()`** on the fast path!
- **Industry-Level Solution**:
  - Offload ML validation (`SpeechClassifier` → `SpeakerVerifier`) onto a dedicated single-thread `ExecutorService` (`mlExecutor`) guarded by an `AtomicBoolean` (`isValidating`), leaving `AudioCaptureThread` non-blocking and real-time.
  - Record `lastValidationAttemptMs` immediately when dispatching validation.
  - Track `lastValidationAccepted` + `lastAcceptedMs` explicitly: the fast path during active speech may only emit `onSpeechDetected()` if the **most recent** completed validation was **accepted** (and within the validity window). Clear both on `onSpeechEnded()`, `stop()`, and `release()`.

---

### 6.3 `vadAggressiveness` Never Wired to `WebRtcVadWrapper`
- **Severity**: Critical (Profiles & Engine Mode Broken)
- **Location**: [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L63), [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L121), [WebRtcVadWrapper.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt#L27-L31)
- **Problem**:
  - `VadProcessor.initialize()` calls `vadWrapper.initialize(AudioCapture.SAMPLE_RATE)` without passing `profile.vadAggressiveness`.
  - `applyCustomProfile()` stores `vadAggressiveness = vadMode` without updating `vadWrapper`.
  - `WebRtcVadWrapper.initialize()` accepts `aggressiveness` and completely ignores it.
- **Industry-Level Solution**: Add `setAggressiveness(mode: Int)` on `WebRtcVadWrapper` (clamped `0..3`), pass the resolved mode from `VadProcessor.initialize()` and `applyCustomProfile()`, and scale VAD thresholds/ZCR bands by mode.

---

### 6.4 `WebRtcVadWrapper` Impulse Rejection Kills Normal Speech Onsets
- **Severity**: Critical (Recall Bug)
- **Location**: [WebRtcVadWrapper.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt#L45-L49)
- **Problem**:
  - `if (lastRms > 0 && rms > lastRms * SPIKE_MULTIPLIER)` rejects **any** sudden loudness jump >3.5× between consecutive 20ms frames.
  - Transitioning from a quiet room (`RMS = 80`) into normal speech (`RMS = 800`) is a **10× jump** — so the wrapper drops the onset of normal words!
  - `ENERGY_THRESHOLD = 30.0` (~-60 dBFS) triggers on microphone self-noise and gentle fans.
- **Industry-Level Solution**:
  - Scale `energyThreshold`, `zcrMin`, and `zcrMax` cleanly by `aggressiveness` (`0..3`).
  - Only reject isolated ultra-sharp spikes (very high jump >8× **AND** outside speech ZCR band) rather than rejecting speech-like ZCR jumps! Reuse `AudioFeatureExtractor.calculateRmsDouble` / `calculateZCR`.

---

### 6.5 Native C++ Library (`webrtc_vad_wrapper.cpp`) Is an Unreferenced Energy Stub
- **Severity**: Critical (Architecture / Misleading Docs)
- **Location**: [CMakeLists.txt](file:///d:/Projects/Pausify/app/src/main/cpp/CMakeLists.txt), [webrtc_vad_wrapper.cpp](file:///d:/Projects/Pausify/app/src/main/cpp/webrtc_vad_wrapper.cpp)
- **Problem**:
  - `study_docs/` and comments claim the app runs native WebRTC VAD via JNI.
  - In reality, `webrtc_vad_wrapper.cpp` contains **energy-based stub functions** (no `libwebrtc_vad` source is linked or present in the repo), and `WebRtcVadWrapper.kt` never loads `webrtc_audio_preprocessing` or declares `external fun`.
  - Still costs full NDK/CMake compile time across 4 ABIs on every clean build and ships dead `.so` binaries in every APK.
- **Industry-Level Solution (Decision Required Before Release)**:
  - **Option A (Recommended for MVP/Publishing)**: Replace the stub with **real** `libwebrtc_vad` C source (`webrtc/common_audio/vad`, BSD-licensed) **or** a lightweight **Silero VAD ONNX** model (reusing the already-bundled ONNX Runtime — far higher accuracy than classical WebRTC VAD!).
  - **Option B (Minimalist)**: Remove `app/src/main/cpp/`, `externalNativeBuild`, and `ndkVersion` from Gradle so builds are 10× faster and APK shrinks noticeably while Kotlin VAD + YAMNet handle detection.
  - *(We intentionally did **not** delete `src/main/cpp/` yet pending your choice of Option A vs B.)*

---

### 6.6 `SpeechStateMachine` Has Zero Hangover / Micro-Pause Tolerance
- **Severity**: High (Real-World Usability)
- **Location**: [SpeechStateMachine.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechStateMachine.kt#L70-L118)
- **Problem**:
  - A **single** 20ms non-speech frame (consonant closure like `"t"`, `"p"`, `"k"`, or brief breath) during `SPEECH_PENDING` resets straight back to `IDLE`.
  - A **single** 20ms dip during `SPEECH_ACTIVE` immediately emits `onSpeechEnded()`.
  - Contrary to `CHANGELOG.md` and `study_docs/phase-2.md`, there is **no** temporal density/hangover filter in the actual code.
- **Industry-Level Solution**: Add lightweight consecutive-silence hangover counters (`PENDING_SILENCE_HANGOVER_FRAMES = 3` → 60ms, `ACTIVE_SILENCE_HANGOVER_FRAMES = 6` → 120ms) and always reset `speechStartTime = 0L` when returning to `IDLE`.

---

### 6.7 Unsynchronized `mlBuffer`, Stale Audio Across Restarts & Mixed Timebases
- **Severity**: High (Audio Corruption & Race)
- **Location**: [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L46-L49), [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L201-L231), [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L275-L280)
- **Problem**:
  - `mlBuffer` / `mlBufferPtr` are mutated on `AudioCaptureThread` and read without locking when running ML asynchronously.
  - `start()` resets `mlBufferPtr = 0` **without zeroing `mlBuffer`**, so old speech from a previous session leaks into the first 1.5s of YAMNet/speaker input!
  - `validateAndNotify()` compares `System.currentTimeMillis()` against `speechStartTime` (which should be monotonic `SystemClock.elapsedRealtime()`).
- **Industry-Level Solution**:
  - Guard ring-buffer read/write with `synchronized(mlBufferLock)`.
  - Zero `mlBuffer.fill(0)` on `start()`.
  - Use `SystemClock.elapsedRealtime()` consistently everywhere (matching `AudioCapture`).

---

### 6.8 Post-Release Callbacks & Raw `Context` Reference
- **Severity**: High / Medium
- **Location**: [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L56-L61), [VadProcessor.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt#L162-L173)
- **Problem**:
  - Async `SpeakerVerifier.verify()` callbacks can fire after `release()` is called.
  - Stores raw `context` instead of `context.applicationContext`.
- **Industry-Level Solution**:
  - Store `context.applicationContext`.
  - Check `isRunning.get() && !isReleased` before invoking `listener?.onSpeechDetected(...)` in both sync and async paths, and shut down `mlExecutor` cleanly in `release()`.

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 6.1 Silent frames dropped before FSM | Fixed | `VadProcessor.onAudioFrame()` always invokes `speechStateMachine.processFrame(..., hasEnergy)` |
| 6.2 Sync YAMNet on capture thread + stranger bypass | Fixed | Offloaded ML/speaker dispatch to single-thread `mlExecutor` with `isValidating` (+5s stale guard); records `lastValidationAttemptMs` on dispatch; fast path checks `lastValidationAccepted` |
| 6.3 `vadAggressiveness` ignored | Fixed | Added `setAggressiveness(mode)` on `WebRtcVadWrapper`; wired from `VadProcessor.initialize()` & `applyCustomProfile()` |
| 6.4 Impulse check clipping speech onsets | Fixed | Scaled energy/ZCR thresholds by mode `0..3`; rejects only extreme spikes (`>8x`) outside core speech ZCR |
| 6.5 Native C++ energy stub | Fixed (Option A) | Replaced dead `src/main/cpp/` energy stub & NDK build with real Google WebRTC GMM VAD (`com.github.gkonovalov.android-vad:webrtc:2.0.10`, `libvad_jni.so`); kept heuristic fallback for host JVM tests |
| 6.6 Zero FSM hangover tolerance | Fixed | Added 3-frame (60ms) pending & 6-frame (120ms) active silence hangovers; resets `speechStartTime` on cancel/end |
| 6.7 Unsynchronized `mlBuffer`, stale audio, mixed clocks | Fixed | Synchronized ring buffer with `mlBufferLock`, zeroed on `start()`, switched to `SystemClock.elapsedRealtime()` everywhere |
| 6.8 Post-release callbacks & raw `Context` | Fixed | Stores `applicationContext`; checks `isRunning && !isReleased`; `awaitTermination(500L)` before closing native ML sessions |

**Verification**: Debug APK build intentionally skipped per user request (will build in batch after remaining modules).
