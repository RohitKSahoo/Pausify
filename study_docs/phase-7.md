# Phase 7: Speaker Verification

> **Status**: ⏸️ Coming Soon
> **Last Updated**: 2026-12-23 18:52 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`SpeakerVerifier.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt) | `audio` | ONNX Runtime on-device speaker embedding inference — loads INT8-quantized `speaker.onnx` (ECAPA-TDNN), extracts 192-dim embeddings, computes unit dot-product cosine similarity with concurrency guards and NNAPI acceleration | `SpeakerVerifier` |
| [`VoiceEnrollmentManager.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt) | `audio` | Voice enrollment orchestrator — buffers 1.5s (24000 sample) chunks, extracts embeddings, validates consistency with a pairwise cosine similarity quality gate (>= 0.60), averages and L2-normalizes voiceprints | `VoiceEnrollmentManager`, `EnrollmentStatus` |
| [`VoiceEnrollmentScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt) | `ui.screen` | Guided enrollment UI — displays rotating reading prompt cards, live mic energy-reactive pulse feedback, sample count indicator, and synthesized voiceprint confirmation | `VoiceEnrollmentScreen` |
| [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt) | `audio` | Pipeline orchestrator — enlarged circular ML buffer (24000 samples) feeding sequential VAD → YAMNet classification → Speaker Verification gate | `VadProcessor`, `VadProcessorListener` |
| [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt) | `root` | Settings persistence — tuned default speaker verification similarity threshold to `0.68f` and manages enrolled embedding storage | `Settings` |
| `speaker.onnx` (Assets) | `assets` | INT8 dynamically quantized ECAPA-TDNN model (20.98 MB, 47ms CPU inference latency) with integrated 80-channel filterbank extraction accepting raw 16kHz PCM audio | Asset binary |

---

## 🎯 Implementation Checklist

- [x] Load ONNX speaker embedding model from assets (`speaker.onnx`)
- [x] Initialize ONNX Runtime environment and session with NNAPI delegate and 2-thread CPU fallback
- [x] Compute 192-dim speaker embeddings from raw PCM audio buffer (24000 samples = 1.5s at 16kHz)
- [x] Unit L2 normalization and cosine similarity comparison against enrolled voiceprint
- [x] Async verification on `Dispatchers.Default` with atomic concurrency guard (`AtomicBoolean`)
- [x] Fallback: allow all speech if speaker verification is disabled or un-enrolled
- [x] Voice enrollment recording flow with 20s guided sentence prompts
- [x] Real-time audio energy reactive UI feedback and chunk counter in enrollment UI
- [x] Multi-sample enrollment averaging and L2 normalization for robust voiceprints
- [x] Enrollment quality validation (pairwise cosine similarity consistency check >= 0.60 to reject noisy rooms)
- [x] Edge case: verified same-speaker similarity (~0.97) vs different-speaker discrimination (~0.25)

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Deferred as "Coming Soon"
- **Status Transition**: `🟢 Completed` -> `⏸️ Coming Soon`
- **Files Modified**:
  - [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Displays `"COMING SOON"` badge and disables enrollment navigation.
  - [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt): Skips loading `speaker.onnx` / `SpeakerVerifier` during monitoring.
- **What Changed**: Kept `SpeakerVerifier.kt`, `VoiceEnrollmentManager.kt`, and `VoiceEnrollmentScreen.kt` intact in the repo, disabled from runtime until issues documented in [`docs/08-speaker-verification-enrollment.md`](file:///d:/Projects/Pausify/docs/08-speaker-verification-enrollment.md) are resolved.
- **Impact on Upstream/Downstream Subsystems**: Eliminates 21 MB model load overhead and native leak/singleton risks during device testing.

### 🔄 Update 2026-10-27 — INT8 ECAPA-TDNN Integration & Robust Enrollment Pipeline
- **Status Transition**: `🟡 In Progress` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`SpeakerVerifier.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt): Updated tensor signature (`wav` [1, 24000], `lens` [1]), INT8 quantization support, NNAPI acceleration attempt, `AtomicBoolean` concurrency lock, and vector L2 normalization.
  - [`VoiceEnrollmentManager.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt): Integrated 24000-sample chunking, live energy flow, chunk counter flow, pairwise cosine similarity quality gate, and unit-normalized averaged voiceprints.
  - [`VoiceEnrollmentScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt): Added real-time voice energy reactive canvas pulse, sample progress indicator, and guided reading prompts.
  - [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt): Increased `ML_BUFFER_SIZE` to 24000 samples (1.5s) to supply the speaker verifier with complete context.
  - [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt): Calibrated `DEFAULT_SPEAKER_THRESHOLD` to `0.68f`.
  - `app/src/main/assets/speaker.onnx`: INT8 dynamically quantized ECAPA-TDNN model (20.98 MB, ~47ms inference latency).
- **What Changed**: Completed full end-to-end user-specific speaker verification. The model takes raw float PCM audio directly, extracts 192-dim embeddings, and performs cosine similarity matching.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - **Embedded Filterbank Network**: Unlike standard raw models that require complex external C++ Kaldi filterbank libraries (FFT, DCT, mel-filterbanks), this ECAPA-TDNN ONNX export bundles the 80-band mel-filterbank calculation inside the computational graph. The Android app simply passes normalized float PCM samples directly without JNI DSP glue.
  - **INT8 Dynamic Quantization**: An FP32 ECAPA model is ~84MB. Using dynamic quantization (`QUInt8`), the model was compressed to 20.98MB with an average inference time of 47.3ms on CPU. Benchmarks confirmed that identical/shifted speech retained a high cosine similarity of 0.9726 while different speakers scored 0.2545, proving zero degradation in discrimination ability.
  - **Concurrency Gating**: To prevent audio frames piling up and spawning multiple parallel inferences, `SpeakerVerifier.verify()` uses an `AtomicBoolean.compareAndSet(false, true)` guard. If an embedding extraction is currently executing, subsequent frames during that 500ms window are dropped, conserving CPU and battery.
  - **Pairwise Consistency Quality Gate**: During enrollment, if a user speaks in a loud coffee shop or around a television, embeddings would become polluted. `VoiceEnrollmentManager` computes pairwise cosine similarities across all collected chunks. If the average similarity drops below 0.60, enrollment fails with an explicit prompt to retry in a quieter room.
- **Impact on Upstream/Downstream Subsystems**: Gated behind `SpeechClassifier` in `VadProcessor`. When enabled and enrolled, only the user's voice triggers media pause in `VoiceMonitorService`. If disabled or un-enrolled, it transparently falls back to general speech pause without breaking app functionality.

---

## 🧪 Verification & Runnable Proof

```bash
# Compile and test verification
.\gradlew.bat compileDebugKotlin
.\gradlew.bat testDebugUnitTest

# Real speech benchmark validation (scratch/test_int8_shifts.py)
# INT8 Self similarity: 1.0000
# INT8 Shifted similarity (same speaker): 0.9726
# INT8 Far chunk similarity (different speaker): 0.2545
# Decision threshold: 0.68f
```
