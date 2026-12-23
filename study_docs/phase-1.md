# Phase 1: Audio Pipeline

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-23 18:39 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`AudioCapture.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt) | `audio` | Real-time 16kHz mono audio streaming via Android's AudioRecord API | `AudioCapture` |
| [`AudioFeatureExtractor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioFeatureExtractor.kt) | `audio` | Signal processing — RMS energy computation, basic threshold detection | `AudioFeatureExtractor` |

---

## 🎯 Implementation Checklist

- [x] Implement AudioRecord at 16kHz, mono, PCM 16-bit
- [x] Process audio in 10–30ms frames
- [x] Compute RMS / energy per frame
- [x] Basic silence vs sound threshold detection
- [x] Continuous audio stream without buffer overflows
- [x] Stable real-time capture on physical devices
- [x] `VOICE_RECOGNITION` source (MIC fallback), monotonic `elapsedRealtime()` burst timestamps, `stop()`-before-`join()` teardown, `THREAD_PRIORITY_AUDIO`, zero-read backoff, empty-array-safe `AudioFeatureExtractor`

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Module 5 Audit Fixes (Audio Capture & DSP)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`AudioCapture.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt): Switched to `VOICE_RECOGNITION` (fallback `MIC`), added `@Volatile audioRecord`, `cleanup()` on re-init, `stop()` before `join(1_000L)`, `Process.THREAD_PRIORITY_AUDIO`, monotonic burst-spread `SystemClock.elapsedRealtime()` timestamps, single-copy frame emission, and zero-read stall detection.
  - [`AudioFeatureExtractor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioFeatureExtractor.kt): Added empty-array guards and `calculateRmsDouble()`.
- **What Changed**: Applied fixes documented in [`docs/05-audio-capture-dsp.md`](file:///d:/Projects/Pausify/docs/05-audio-capture-dsp.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - `VOICE_RECOGNITION` reduces vendor AGC pumping and preserves cleaner speech onsets for ML/VAD.
  - Calling `AudioRecord.stop()` before `join()` unblocks native `read()` immediately instead of stalling 1s on shutdown.
  - Monotonic timestamps eliminate NTP/burst-read distortions inside `SpeechStateMachine`.
- **Impact on Upstream/Downstream Subsystems**: `VadProcessor` and `WebRtcVadWrapper` now reuse `AudioFeatureExtractor` and receive monotonic timestamps.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`AudioCapture.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt): Core audio capture engine
  - [`AudioFeatureExtractor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioFeatureExtractor.kt): Signal processing utilities
- **What Changed**: Phase 1 documents existing audio pipeline implementation.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - 16kHz sample rate is the standard for speech processing — sufficient bandwidth for voice frequencies (300Hz–3.4kHz) while keeping buffer sizes manageable
  - Mono channel reduces processing overhead by 50% vs stereo with no speech quality loss
  - RMS energy serves as a fast pre-filter before expensive VAD/ML inference — frames below energy threshold are skipped entirely
  - Buffer size tuned to avoid overflows during garbage collection pauses on Android
- **Impact on Upstream/Downstream Subsystems**: Feeds raw frames to Phase 2 (VAD) and Phase 4 (ML). Frame format and sample rate must remain consistent.

---

## 🧪 Verification & Runnable Proof

*(Build verification deferred per user request — will run Gradle build after remaining modules are fixed.)*

```bash
# Verify audio capture outputs stable frames
adb logcat -s "VoicePause/Audio" -d | head -30
```
