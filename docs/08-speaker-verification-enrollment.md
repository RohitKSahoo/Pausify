# Module 8 Audit — Speaker Verification & Voice Enrollment (ONNX / ECAPA-TDNN)

> **Scope**: Analysis ONLY (no code changes implemented yet per user instruction).
> **Files Audited**:
> - [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt)
> - [VoiceEnrollmentManager.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt)
> - `app/src/main/assets/speaker.onnx` (20.99 MB, **currently untracked in Git**)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 6 | Native `OrtSession.Result` memory leak on every inference, `ortEnv.close()` destroys process-wide singleton, 21 MB JVM `ByteArray` asset load spike, `lens = 1.0f` on zero-padded short audio corrupting embeddings, enrollment runs ONNX synchronously on UI thread & `AudioCaptureThread` + self-join deadlock on `onCaptureError`, dropped callback in `SpeakerVerifier.verify()` |
| **High** | 6 | `VoiceEnrollmentManager` never calls `audioCapture.release()`, unmanaged coroutines & unsynchronized `collectedEmbeddings`, non-atomic enrollment write, mic contention with active `VoiceMonitorService`, NNAPI silent NaN/hang risk on some SoCs, degenerate near-zero vector not rejected in `normalizeVector()` |
| **Medium** | 3 | `calculateCosineSimilarity()` assumes pre-normalized inputs, `rawEmbedding` parser misses flat `FloatArray`, hardcoded `ENERGY_THRESHOLD = 350` & locale-dependent logs |
| **Low** | 2 | Duplicate `calculateRms()` helper, raw `Context` reference |

---

## Detailed Findings & Industry-Level Solutions

### 8.1 Native Memory Leak: `OrtSession.Result` Is Never Closed
- **Severity**: Critical (Native OOM Crash)
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L139-L165)
- **Problem**: `val output = session.run(inputs)` creates a native C++ `OrtSession.Result` holding output tensors. `finally` closes `wavTensor` and `lensTensor`, **but never closes `output`**.
- **Failed Edge Cases**: Long music/voice sessions continuously leak native ONNX tensor memory until Android's Low Memory Killer terminates the app.
- **Industry-Level Solution**: Wrap `session.run(inputs).use { output -> ... }` in Kotlin's `use {}` block (or explicitly close `output` in `finally`).

---

### 8.2 `ortEnv.close()` Destroys the Process-Wide ONNX Singleton
- **Severity**: Critical (Crash Across Concurrent Instances)
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L195-L200)
- **Problem**: `OrtEnvironment.getEnvironment()` returns a **single global instance per process**. Calling `ortEnv?.close()` inside `SpeakerVerifier.release()` (e.g., when closing `VoiceEnrollmentScreen`) destroys/invalidates the environment while `VoiceMonitorService`'s `SpeakerVerifier` may still be alive!
- **Failed Edge Cases**: User opens Enrollment while service is running, closes Enrollment → subsequent speaker verification calls crash or fail permanently.
- **Industry-Level Solution**:
  - **Never** call `ortEnv?.close()` on an instance-owned wrapper (only close `ortSession`).
  - Synchronize `generateEmbedding()` and `release()` with a lock so `ortSession.close()` cannot run mid-inference.
  - Ideally share **one** ref-counted `SpeakerVerifier` instance across the whole app (see Module 2 Finding 2.2).

---

### 8.3 20.99 MB JVM Heap Spike During Model Initialization
- **Severity**: Critical (Memory / OOM on Low-RAM Devices)
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L40-L41)
- **Problem**: `context.assets.open(MODEL_FILE).readBytes()` allocates a **21 MB `ByteArray` on the JVM heap**, and `createSession(modelBytes, options)` copies it into native ONNX memory (~42+ MB peak per instance).
- **Industry-Level Solution**: Extract `speaker.onnx` once (version-checked) to `context.filesDir/models/speaker.onnx` (or use `noBackupFilesDir`) and call `ortEnv.createSession(modelFile.absolutePath, sessionOptions)`. Also consider INT8 quantization to shrink model size ~4×.

---

### 8.4 `lens = 1.0f` Passed on Zero-Padded Short Audio
- **Severity**: Critical (Verification Accuracy Bug)
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L116-L134)
- **Problem**:
  - When `VadProcessor` sends a 500ms utterance (`8,000` samples), `generateEmbedding()` zero-pads the remaining `16,000` samples (67% silence!) **and still feeds `lens = [1.0f]`**, telling ECAPA-TDNN that the silence is real speech.
  - When `audioBuffer.size > IDEAL_SAMPLES`, it keeps the **oldest** samples (`0 until IDEAL_SAMPLES`) rather than the **most recent** speech!
  - Passing all-zero silence (`ShortArray(24000)`) still outputs a non-zero embedding vector.
- **Failed Edge Cases**: Short commands/greetings (`"hey"`, `"yes"`, `"stop"`) produce distorted embeddings and suffer high false-rejection rates for the enrolled owner.
- **Industry-Level Solution**:
  - Pass the real normalized length: `val validSamples = minOf(audioBuffer.size, IDEAL_SAMPLES); val lensValue = validSamples.toFloat() / IDEAL_SAMPLES`.
  - Trim from the **tail** (most recent `IDEAL_SAMPLES`) when `audioBuffer.size > IDEAL_SAMPLES`.
  - Guard against empty/silent buffers before running inference.

---

### 8.5 Enrollment Inference Blocks UI Thread & `AudioCaptureThread` + Self-Join Deadlock
- **Severity**: Critical (ANR, Dropped Audio & Deadlock)
- **Location**: [VoiceEnrollmentManager.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt#L59), [VoiceEnrollmentManager.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt#L175), [VoiceEnrollmentManager.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt#L198)
- **Problem**:
  - `startEnrollment()` calls `speakerVerifier.generateEmbedding(ShortArray(CHUNK_SIZE))` **synchronously on the UI thread** as a model check (freezes UI for 100–500ms).
  - `onAudioFrame()` calls `speakerVerifier.generateEmbedding(chunk)` **synchronously on `AudioCaptureThread`** (100–500ms inference vs 20ms frame deadline → severe `AudioRecord` buffer overruns!).
  - `onCaptureError()` is called **from inside `AudioCaptureThread`** and calls `audioCapture.stopCapture()`, which calls `thread.join(1_000L)` on **itself** (stalls for 1s and interrupts itself!).
- **Industry-Level Solution**:
  - Add a cheap `speakerVerifier.isReady(): Boolean` check instead of running a dummy forward pass on the UI thread.
  - Push ready 1.5s chunks onto a background `Channel` / single-thread `ExecutorService` so `AudioCaptureThread` never runs ONNX inference.
  - Dispatch `onCaptureError()` cleanup onto a separate coroutine/handler instead of calling `stopCapture()` synchronously inside `AudioCaptureThread`.

---

### 8.6 Dropped Callback & Unmanaged Coroutine Scope in `SpeakerVerifier.verify()`
- **Severity**: Critical (Pipeline Stall / Leaks)
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L27), [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L70-L105)
- **Problem**:
  - When `isVerifying` is already `true`, `verify()` returns **without invoking `onResult`**, forcing callers (like `VadProcessor`) to hit a stale timeout if used concurrently.
  - `scope = CoroutineScope(Dispatchers.Default)` has no `SupervisorJob` and is **never cancelled** in `release()`.
  - Posts result to `Dispatchers.Main` even though `VadProcessor`/`VoiceMonitorService` immediately bounce back to `workerHandler`.
- **Industry-Level Solution**:
  - Add a synchronous `verifySync(audioBuffer: ShortArray): Boolean` method so `VadProcessor`'s single `mlExecutor` executes YAMNet → ECAPA-TDNN sequentially with zero nested callbacks or dropped-callback stalls.
  - Keep `verify()` backed by a `SupervisorJob` cancelled in `release()` if any UI caller needs async verification.

---

### 8.7 `VoiceEnrollmentManager` Resource Leaks, Race Conditions & Non-Atomic Save
- **Severity**: High
- **Location**: [VoiceEnrollmentManager.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VoiceEnrollmentManager.kt#L29-L148)
- **Problem**:
  - **`audioCapture.release()` is never called anywhere** in `VoiceEnrollmentManager` — closing `VoiceEnrollmentScreen` leaks the native `AudioRecord` handle!
  - No `release()` / `cancel()` lifecycle method; anonymous `CoroutineScope(Dispatchers.Default)` jobs outlive the screen.
  - `collectedEmbeddings` is a plain `MutableList` mutated on `AudioCaptureThread` and read on `Dispatchers.Default` (**thread race**).
  - Double-tapping Start has no `Recording`/`Processing` guard.
  - Calls `Settings.setUserEmbedding()` and `Settings.setSpeakerVerificationEnabled(true)` in two separate calls instead of atomic `Settings.saveEnrollment()`.
  - Does not coordinate microphone ownership with an active `VoiceMonitorService`.
  - If `audioFrame.size > audioAccumulator.size - accumulatorPtr`, incoming samples are silently truncated.
- **Industry-Level Solution**:
  - Add `cancel()` and `release()` methods called from `VoiceEnrollmentScreen`'s `DisposableEffect`.
  - Use a managed `CoroutineScope(SupervisorJob() + Dispatchers.Default)` cancelled on `release()`.
  - Synchronize `collectedEmbeddings` (or confine chunk processing to a single worker).
  - Call `Settings.saveEnrollment(context, avgEmbedding, true)` (already added in Module 3).
  - Pause/stop `VoiceMonitorService` cleanly before starting enrollment recording.

---

### 8.8 NNAPI Acceleration Risk on Fragmented Android SoCs
- **Severity**: High
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L35-L39)
- **Problem**: `addNnapi()` is wrapped in `try/catch`, which catches init failures — **but not** chipsets where NNAPI initializes cleanly and then hangs, falls back painfully slowly, or emits `NaN` embeddings at runtime.
- **Industry-Level Solution**: Default to CPU with `intraOpNumThreads = 2` (or XNNPACK) for reliable cross-device latency/accuracy; enable NNAPI only via an opt-in benchmark flag or verified device allowlist.

---

### 8.9 Degenerate Vector & Cosine Similarity Edge Cases
- **Severity**: High / Medium
- **Location**: [SpeakerVerifier.kt](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/SpeakerVerifier.kt#L140-L192)
- **Problem**:
  - `normalizeVector()` returns the raw unnormalized vector when `norm <= 1e-6f` instead of returning `null`, letting degenerate zero/near-zero embeddings pass as valid.
  - `calculateCosineSimilarity()` assumes pre-normalized inputs and ignores `NaN` values (`dotProduct` only).
  - `rawEmbedding` extractor only matches `Array<Array<FloatArray>>` and `Array<FloatArray>`, failing silently on flat `FloatArray` outputs.
- **Industry-Level Solution**:
  - Return `null` from `normalizeVector()` if `norm <= 1e-6f` or any element is non-finite.
  - Compute full safe cosine similarity (or assert unit norm) and return `0f` on non-finite results.
  - Handle flat `FloatArray` output shape cleanly.

---

### 8.10 Minor Hygiene & Tuning Items
- **Severity**: Medium / Low
- Hardcoded `ENERGY_THRESHOLD = 350` in `VoiceEnrollmentManager` does not adapt to quiet vs noisy rooms or earbud mic gain.
- `String.format` without `Locale.US` in `SpeakerVerifier.kt:88` and `VoiceEnrollmentManager.kt:129`.
- `VoiceEnrollmentManager.calculateRms()` duplicates `AudioFeatureExtractor.calculateRms()`.
- `SpeakerVerifier` stores raw `context` instead of `context.applicationContext`.
- **Note on tests**: `SpeakerVerificationTest.kt` duplicates cosine/normalize math locally instead of calling `SpeakerVerifier` directly (covered in Module 11).

---

## Status

> **Status: Coming Soon** — Per user decision (2026-12-23), Speaker Verification & `speaker.onnx` are kept in the repo as a **Coming Soon** feature. `SettingsScreen` displays `"COMING SOON"` (enrollment navigation disabled) and `VadProcessor` skips loading `speaker.onnx` so runtime sessions aren't affected by the issues above.
