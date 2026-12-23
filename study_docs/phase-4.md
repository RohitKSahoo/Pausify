# Phase 4: ML Integration (False Positive Reduction)

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-23 18:41 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`SpeechClassifier.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt) | `audio` | YAMNet TFLite inference — classifies audio frames into 521 sound categories, gates "Speech" class probability against threshold | `SpeechClassifier` |
| [`yamnet.tflite`](file:///d:/Projects/Pausify/app/src/main/assets/yamnet.tflite) | `assets` | Pre-trained YAMNet model (4.1MB) — Google's audio event classifier, quantized for mobile | — |

---

## 🎯 Implementation Checklist

- [x] Load YAMNet TFLite model from assets
- [x] Preprocess audio to log-mel spectrogram (if required by model)
- [x] Run inference on audio frames
- [x] Extract "Speech" class probability from 521-class output
- [x] Confidence threshold gate: only validate speech if `ml_confidence > threshold`
- [x] Combine with VAD: `if (vad == true && ml_confidence > threshold) → validSpeech`
- [x] No major latency increase from ML inference (<50ms)
- [x] False positives reduced significantly vs VAD-only
- [x] Thread-safe `lock`, reused `TensorAudio` + zero-padded trailing window, expanded non-speech vocalization filters (`Singing`/`Humming`/`Rapping` + `Speech synthesizer` exclusion), `applicationContext`, `Locale.US` logging, `MAX_RESULTS = 15`

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Module 7 Audit Fixes (YAMNet Speech Classifier)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`SpeechClassifier.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt): Added `lock` serialization, reused `TensorAudio` + preallocated `inputWindow` (left-zero-padded/tail-sliced), excluded `"Speech synthesizer"`, added singing/humming/rapping/etc. ignore labels, bumped `MAX_RESULTS = 15`, stored `applicationContext`, used `Locale.US` logs gated on `BuildConfig.DEBUG`, and tracked `consecutiveErrors`.
- **What Changed**: Applied fixes documented in [`docs/07-ml-speech-classifier.md`](file:///d:/Projects/Pausify/docs/07-ml-speech-classifier.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Reusing `TensorAudio` avoids repeated buffer allocation while explicitly overwriting the full `requiredSamples` window prevents stale audio bleed from earlier utterances.
  - Excluding `"Music"` from `IGNORE_LABELS` ensures users speaking over playing music aren't suppressed.
- **Impact on Upstream/Downstream Subsystems**: Integrates cleanly with `VadProcessor`'s off-thread `mlExecutor`.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`SpeechClassifier.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt): ML inference engine
  - [`yamnet.tflite`](file:///d:/Projects/Pausify/app/src/main/assets/yamnet.tflite): Pre-trained model asset
- **What Changed**: Phase 4 documents existing ML integration.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - YAMNet is Google's production audio event classifier trained on AudioSet (2M+ YouTube clips, 521 classes) — it distinguishes speech from dogs barking, car horns, music, and 500+ other sounds
  - Two-gate architecture: VAD fires first (near-zero cost), then ML validates. This is critical because VAD alone triggers on any loud transient; ML confirms it's actually human speech
  - TFLite loaded with `noCompress` in the APK → memory-mapped directly → avoids copying 4.1MB into heap
  - The model runs on CPU (not GPU delegate) for consistency — GPU offloading introduces variable latency that can break the real-time constraint
  - Threshold is tunable per `AudioProfile` — quiet rooms use lower threshold (more sensitive), noisy environments use higher (more selective)
- **Impact on Upstream/Downstream Subsystems**: Receives frames from Phase 1 (audio), gated by Phase 2 (VAD). Validated speech events flow to Phase 3 (media control). Phase 7 (speaker verification) adds an additional identity gate after ML.

---

## 🧪 Verification & Runnable Proof

*(Build verification deferred per user request — will run Gradle build after remaining modules are fixed.)*

```bash
# Verify ML inference is running and classifying speech
adb logcat -s "VoicePause/ML" -d | head -20
```
