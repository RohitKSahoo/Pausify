# Phase 2: VAD Integration

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-23 18:52 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`WebRtcVadWrapper.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt) | `audio` | Kotlin JNI bridge to native WebRTC VAD — loads `libwebrtc_vad`, exposes `isSpeech()` | `WebRtcVadWrapper` |
| [`webrtc_vad_wrapper.cpp`](file:///d:/Projects/Pausify/app/src/main/cpp/webrtc_vad_wrapper.cpp) | `cpp` | C++ JNI implementation — wraps WebRTC VAD C API, frame processing | Native JNI functions |
| [`SpeechStateMachine.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechStateMachine.kt) | `audio` | Temporal smoothing FSM — IDLE→SPEECH_PENDING→SPEECH_ACTIVE transitions, 400ms min-duration gate, density filtering | `SpeechStateMachine`, `SpeechStateListener` |
| [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt) | `audio` | Orchestrates AudioCapture → VAD → StateMachine pipeline, owns the processing thread | `VadProcessor`, `VadProcessorListener` |
| [`CMakeLists.txt`](file:///d:/Projects/Pausify/app/src/main/cpp/CMakeLists.txt) | `cpp` | CMake build for native VAD shared library | — |

---

## 🎯 Implementation Checklist

- [x] Integrate WebRTC VAD via JNI (C++ → Kotlin bridge)
- [x] Feed 16kHz audio frames to VAD
- [x] Get speech/non-speech binary output per frame
- [x] Implement SpeechStateMachine with 3-state FSM
- [x] Temporal density filter (300ms window, speech density check)
- [x] Configurable `minSpeechDurationMs` (default 400ms)
- [x] VadProcessor orchestration with listener pattern
- [x] No rapid toggling in noisy environments
- [x] Silence frames always advance FSM, hangover tolerance (60ms pending / 120ms active), mode-scaled `WebRtcVadWrapper`, async off-capture-thread `mlExecutor` validation, synchronized zeroed `mlBuffer`, `awaitTermination` teardown

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Real WebRTC GMM VAD Integration (`android-vad:webrtc:2.0.10`)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Deleted**:
  - [`WebRtcVadWrapper.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt): Integrated real `VadWebRTC` (`libvad_jni.so`, `SampleRate.SAMPLE_RATE_16K`, `FrameSize.FRAME_SIZE_320`, `Mode` 0–3) with `synchronized(lock)` and heuristic fallback for host JVM unit tests.
  - Deleted stub `app/src/main/cpp/CMakeLists.txt` and `webrtc_vad_wrapper.cpp`.
- **What Changed**: Replaced the unreferenced C++ energy stub with real Google WebRTC GMM VAD (Option A).
- **Technical Deep-Dive & Pedagogical Rationale**: Native GMM VAD runs in <1ms per 20ms frame with proper `NORMAL` / `LOW_BITRATE` / `AGGRESSIVE` / `VERY_AGGRESSIVE` modes, while JVM fallback keeps `WebRtcVadWrapperTest` runnable without Android native libs.
- **Impact on Upstream/Downstream Subsystems**: Zero NDK/CMake build dependency; `VadProcessor` now receives real WebRTC VAD speech decisions.

### 🔄 Update 2026-12-23 — Module 6 Audit Fixes (VAD, FSM & Pipeline Orchestration)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`WebRtcVadWrapper.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt): Added `setAggressiveness(mode)` scaling energy/ZCR bands across `0..3`; fixed impulse filter to stop dropping normal speech onsets; reused `AudioFeatureExtractor`.
  - [`SpeechStateMachine.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechStateMachine.kt): Added `hasEnergy` parameter, 3-frame pending / 6-frame active silence hangovers, and clean `speechStartTime` resets.
  - [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt): Always forwards silent frames to FSM; offloaded ML/speaker validation to `mlExecutor` with `isValidating` (+5s stale guard) and explicit `lastValidationAccepted` tracking; synchronized & zeroed ring buffer; switched to `SystemClock.elapsedRealtime()`; stored `applicationContext`; waits via `awaitTermination(500L)` before closing native sessions.
- **What Changed**: Applied fixes documented in [`docs/06-vad-native-jni.md`](file:///d:/Projects/Pausify/docs/06-vad-native-jni.md). Note: `webrtc_vad_wrapper.cpp` remains an unreferenced energy stub pending Option A vs B decision.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Dropping low-energy frames before the FSM left `SPEECH_PENDING` stuck indefinitely across silence.
  - Running YAMNet off `AudioCaptureThread` avoids 30–100ms stalls against the 20ms frame deadline.
  - Tracking `lastValidationAccepted` explicitly ensures a rejected stranger voice cannot leak through the fast path.
- **Impact on Upstream/Downstream Subsystems**: Module 8 (`SpeakerVerifier`) can add a synchronous `verifySync()` helper so `mlExecutor` executes YAMNet + ONNX sequentially with zero callback nesting.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`WebRtcVadWrapper.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/WebRtcVadWrapper.kt): JNI bridge
  - [`webrtc_vad_wrapper.cpp`](file:///d:/Projects/Pausify/app/src/main/cpp/webrtc_vad_wrapper.cpp): Native VAD implementation
  - [`SpeechStateMachine.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechStateMachine.kt): Temporal FSM
  - [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt): Pipeline orchestrator
- **What Changed**: Phase 2 documents existing VAD integration.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - WebRTC VAD chosen for sub-5ms latency and battle-tested noise robustness (used in Chrome, Android dialer)
  - JNI bridge avoids Java overhead — frame processing stays in native land, only the boolean result crosses the JNI boundary
  - 3-state FSM (`IDLE → SPEECH_PENDING → SPEECH_ACTIVE`) eliminates jitter: a frame of speech doesn't immediately trigger; it must persist for `minSpeechDurationMs` (400ms default)
  - Temporal density filter uses a `LinkedList` frame buffer: speech must be "dense" (>60% of frames positive) over a 300ms sliding window, effectively ignoring coughs, sneezes, and transient sounds
  - Listener pattern decouples VAD decisions from media control — `VoiceMonitorService` implements `VadProcessorListener`
- **Impact on Upstream/Downstream Subsystems**: VAD output feeds into Phase 3 (media control) and is gate-checked by Phase 4 (ML confidence). SpeechStateMachine's `SpeechStateListener` is the contract for downstream consumers.

---

## 🧪 Verification & Runnable Proof

```bash
# Verified 2026-12-23
JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon
# Result: BUILD SUCCESSFUL in 1m 54s — WebRtcVadWrapperTest (4/4), AudioFeatureExtractorTest (4/4), AudioProfileTest (3/3), SpeakerVerificationTest (4/4)
```
