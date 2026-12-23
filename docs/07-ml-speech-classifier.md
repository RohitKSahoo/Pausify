# Module 7 Audit — ML Speech Classification (YAMNet / TFLite)

> **Scope**: On-device TFLite Task Audio speech classifier (`SpeechClassifier.kt`) and `app/src/main/assets/yamnet.tflite` (3.94 MB).
> **Files Audited**:
> - [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt)
> - `app/src/main/assets/yamnet.tflite` (3.94 MB, tracked in Git, `noCompress` enabled)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 2 | Unsynchronized `classify()` vs `release()` native use-after-free risk, `TensorAudio` reallocated on every inference |
| **High** | 3 | Missing non-speech vocalization labels (`Singing`/`Humming`/`Rapping`), stale ring-buffer bleed if loading short windows into reused `TensorAudio`, empty-array input & raw `Context` reference |
| **Medium** | 2 | `String.format` without `Locale.US`, silent fail-open with no repeated-failure visibility |
| **Low** | 1 | `contains()` substring match nuance & redundant `maxResults = 10` tradeoff |

---

## Detailed Findings & Industry-Level Solutions

### 7.1 Unsynchronized `classify()` vs `release()` (Native Segfault Risk)
- **Severity**: Critical
- **Location**: [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L32-L116)
- **Problem**: `classifier` and `isInitialized` are accessed without synchronization across `initialize()`, `confirmSpeech()`, and `release()`. Closing `AudioClassifier` while an inference call is in flight causes native TFLite crashes (`SIGSEGV` / `IllegalStateException`).
- **Industry-Level Solution**: Serialize `initialize()`, `confirmSpeech()`, and `release()` with a private `lock` object and store `context.applicationContext`.

---

### 7.2 `TensorAudio` Reallocated on Every Inference Call
- **Severity**: Critical (Performance & GC Churn)
- **Location**: [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L69-L70)
- **Problem**: `currentClassifier.createInputTensorAudio()` allocates a new `TensorAudio` wrapper and underlying float buffer on **every** `confirmSpeech()` call (up to 2×/second during speech).
- **Industry-Level Solution**: Create `tensorAudio` once in `initialize()`, reuse it under `lock`, and release its reference (`tensorAudio = null`) in `release()`.

---

### 7.3 Missing Non-Speech Vocalization Labels (`Singing`, `Humming`, `Rapping`)
- **Severity**: High (False Positives)
- **Location**: [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L21-L30)
- **Problem**:
  - `IGNORE_LABELS` catches coughs, sneezes, laughter, shouting, etc., but omits **`Singing`**, **`Humming`**, **`Rapping`**, **`Chant`**, **`Babbling`**, and **`Speech synthesizer`** (which currently *matches* `SPEECH_LABELS`'s `"Speech"` substring!).
  - Note: Do **not** add `"Music"` to `IGNORE_LABELS`, because a user speaking while music plays legitimately produces both `"Music"` and `"Speech"` scores simultaneously.
- **Industry-Level Solution**:
  - Exclude `"Speech synthesizer"` from speech matching (or match exact/safe labels cleanly).
  - Add `"Singing"`, `"Humming"`, `"Rapping"`, `"Chant"`, `"Yodeling"`, `"Whimper"`, `"Groan"`, `"Grunt"`, `"Burping"`, `"Hiccup"` to `IGNORE_LABELS`.

---

### 7.4 Short-Buffer Stale Bleed When Reusing `TensorAudio`
- **Severity**: High (Classification Accuracy)
- **Location**: [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L62-L71)
- **Problem**:
  - When reusing `TensorAudio` (internal circular buffer of `15,600` samples = 0.975s at 16kHz), loading a shorter array leaves **old audio samples** from a previous utterance in the buffer.
  - Loading a longer array (24,000 samples = 1.5s) unnecessarily feeds the first 8,400 samples only to overwrite them.
  - Passing `ShortArray(0)` skips meaningful inference.
- **Industry-Level Solution**: Guard `audioData.isEmpty()`. Copy/pad the **most recent** `requiredSamples` (`tensorAudio.tensorBuffer.flatSize`) into a preallocated `FloatArray`/`ShortArray` window so every inference operates purely on fresh audio with zero bleed from earlier utterances.

---

### 7.5 Raw `Context` & Locale-Dependent Logging
- **Severity**: Medium
- **Location**: [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L14), [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L96-L100)
- **Problem**:
  - Holds raw `context` instead of `context.applicationContext`.
  - Uses `String.format("%.2f", ...)` without `Locale.US`, outputting locale-dependent commas (`0,35`) and making log parsing brittle.
  - Fail-open fallback (`return true`) catches all exceptions silently; track `consecutiveErrors` and log at `Log.e` cleanly so persistent model failures are obvious in logcat.

---

### 7.6 Substring Matching & `maxResults = 10` Tradeoff
- **Severity**: Low
- **Location**: [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L45), [SpeechClassifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeechClassifier.kt#L79-L87)
- **Problem**: `maxResults = 10` can drop a relevant ignore label when many ambient classes tie around `0.05–0.20`. Keeping `maxResults = 15` adds negligible overhead since all 521 probabilities are already computed.

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 7.1 Unsynchronized `classify()` vs `release()` | Fixed | Serialized `initialize()`, `confirmSpeech()`, and `release()` with `lock` |
| 7.2 `TensorAudio` reallocated every call | Fixed | Reused single `tensorAudio` + preallocated `inputWindow` across calls; nulled on `release()` |
| 7.3 Missing non-speech vocalization labels | Fixed | Excluded `"Speech synthesizer"`; added `Singing`, `Humming`, `Rapping`, `Chant`, etc. (intentionally kept `"Music"` excluded from ignore list) |
| 7.4 Short-buffer stale bleed / empty input | Fixed | Left-zero-pads or slices trailing `requiredSamples`; returns `false` on empty input |
| 7.5 Raw `Context` / locale logs / error visibility | Fixed | Stores `applicationContext`, formats logs with `Locale.US`, gated debug logs by `BuildConfig.DEBUG`, tracks `consecutiveErrors` |
| 7.6 `maxResults = 10` | Fixed | Raised `MAX_RESULTS` to `15` |

**Verification**: Debug APK build intentionally skipped per user request.
