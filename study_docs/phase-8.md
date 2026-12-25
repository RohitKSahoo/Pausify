# Phase 8: Testing, Tuning & Deployment

> **Status**: 🟡 In Progress
> **Last Updated**: 2026-12-24 22:41 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`app/src/test/`](file:///d:/Projects/Pausify/app/src/test) | `test` | Unit tests (JUnit) | — |
| [`app/src/androidTest/`](file:///d:/Projects/Pausify/app/src/androidTest) | `androidTest` | Instrumentation tests (Espresso, Compose UI tests) | — |
| [`CHANGELOG.md`](file:///d:/Projects/Pausify/CHANGELOG.md) | Root | Release notes and version history | — |
| [`SPEAKER_VERIFICATION_ONNX.md`](file:///d:/Projects/Pausify/SPEAKER_VERIFICATION_ONNX.md) | Root | Implementation plan with phases, milestones, risk mitigation | — |

---

## 🎯 Implementation Checklist

### Real-World Testing
- [ ] Quiet room scenario
- [ ] Noisy environment (café, open office)
- [ ] Music playing (through phone speakers vs. earbuds)
- [ ] Multiple people talking simultaneously
- [ ] Earbud mic vs phone mic input
- [ ] Long session stability (>30 min continuous)
- [ ] Battery drain profiling over extended use

### Threshold Tuning & Speaker Verification
- [ ] VAD aggressiveness per profile verified optimal
- [ ] ML confidence threshold per profile calibrated
- [ ] Speech duration threshold validated (currently 400ms)
- [ ] Resume delay tuned per environment
- [ ] Speaker verification threshold calibrated (default 0.68f) across quiet/noisy rooms
- [x] Speech onset buffer slicing validated (avoid passing pre-speech background noise to ECAPA-TDNN)
- [ ] Headphone/Earbud mic vs built-in phone mic speaker verification accuracy checked
- [ ] False positives < 5% across all scenarios

### Deployment
- [ ] Signed release APK build
- [x] ProGuard/R8 minification tested with ONNX Runtime rules preserved
- [ ] APK size optimization (TFLite & INT8 ONNX model stripping, ABI splits)
- [ ] Internal testing on multiple devices
- [ ] No crashes during 24h soak test
- [ ] Play Store listing preparation

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-24 — `v1.1.0` Release Build, Unit Tests & GitHub Release Prep
- **Status Transition**: `🟡 In Progress` -> `🟡 In Progress`
- **Files Modified**:
  - [`app/build.gradle.kts`](file:///d:/Projects/Pausify/app/build.gradle.kts): Bumped `versionCode = 2`, `versionName = "1.1.0"` so existing `v1.0.0` installs detect the update via `UpdateManager`.
  - [`app/proguard-rules.pro`](file:///d:/Projects/Pausify/app/proguard-rules.pro): Added keep rules for Google Filament and SceneView JNI bindings.
- **What Changed**: Verified unit tests and R8-minified release APK (`166.43 MB`, after compacting `7.41 MB` of unused textures out of `headphones.glb`) with both 3D GLB assets, Quick Settings Tile trampoline fix, and album-art backdrop.
- **Impact on Upstream/Downstream Subsystems**: Ready for `testing` branch push and `v1.1.0` GitHub Release upload (still temporarily signed with debug keystore until a private release keystore is configured).

### 🔄 Update 2026-12-23 — Module 11 Audit & Real Core Unit Tests
- **Status Transition**: `🟡 In Progress` -> `🟡 In Progress`
- **Files Added / Deleted**:
  - [`AudioProfileTest.kt`](file:///d:/Projects/Pausify/app/src/test/java/com/rohit/voicepause/audio/AudioProfileTest.kt): Tests aggressiveness ordering, `fromStorage()`, and sentinel-safe `resolve*()` helpers.
  - [`AudioFeatureExtractorTest.kt`](file:///d:/Projects/Pausify/app/src/test/java/com/rohit/voicepause/audio/AudioFeatureExtractorTest.kt): Tests empty guards, RMS, ZCR, and pre-emphasis.
  - [`WebRtcVadWrapperTest.kt`](file:///d:/Projects/Pausify/app/src/test/java/com/rohit/voicepause/audio/WebRtcVadWrapperTest.kt): Tests uninitialized guard, silence/empty frames, mode-scaled energy thresholds, and speech onset preservation.
  - Deleted template `ExampleUnitTest.kt`.
- **What Changed**: Documented in [`docs/11-tests.md`](file:///d:/Projects/Pausify/docs/11-tests.md). `SpeakerVerificationTest.kt` remains deferred pending Module 8 refactoring.
- **Technical Deep-Dive & Pedagogical Rationale**: Tests now execute directly against production Kotlin classes instead of duplicated private helpers or `2 + 2`.
- **Impact on Upstream/Downstream Subsystems**: Ready to verify in batch alongside Gradle debug build & unit tests.

### 🔄 Update 2026-10-28 — Multi-Agent Brainstorming & Voice Verification Integration Roadmap
- **Status Transition**: `🟡 In Progress` -> `🟡 In Progress`
- **Files Modified / Added**: [`study_docs/phase-8.md`](file:///d:/Projects/Pausify/study_docs/phase-8.md)
- **What Changed**: Finalized peer-reviewed integration plan for on-device voice verification using INT8 ECAPA-TDNN and VAD-gated sequential filtering. Added verification items for speech onset buffer slicing, acoustic route discrepancy (earbuds vs built-in mic), and R8/ProGuard preservation for ONNX Runtime.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - **Latency vs. Context Tradeoff**: Raw ECAPA-TDNN expects ~1.5s (24k samples). Waiting a full 1.5s post-onset adds excessive pause latency. The chosen approach leverages the rolling circular buffer anchored to speech onset timestamp minus 100ms pre-roll, allowing accurate speaker verification on 800ms–1500ms speech frames.
  - **Zero New Dependencies**: Reuses existing `ai.onnxruntime:onnxruntime-android` and internal ONNX mel-filterbank graph, avoiding JNI Kaldi/DSP dependencies.
  - **Single User SharedPreferences**: Persists unit-normalized 192-dim float embeddings as Base64 in `Settings.kt`, skipping Room DB overhead.
- **Impact on Upstream/Downstream Subsystems**: Feeds directly into `VadProcessor.kt` and `VoiceMonitorService.kt` tuning, validating Phase 7 and preparing for signed release build.

---

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟡 In Progress`
- **Files Modified / Added**: Test directories and documentation files registered
- **What Changed**: Phase 8 established as the testing and deployment tracking phase.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Testing must happen on physical devices — emulators cannot simulate real microphone input, ambient noise, or audio focus behavior with other apps
  - The priority stack for tuning is: Precision → Latency → Stability → Features
  - Battery profiling is critical because the service runs a foreground service with continuous audio capture + periodic ML inference
  - ProGuard is currently disabled (`isMinifyEnabled = false`) — needs to be enabled for release but requires careful rules to preserve ONNX/TFLite reflection
  - ABI splits can reduce APK size from ~15MB to ~8MB by shipping only the target architecture
- **Impact on Upstream/Downstream Subsystems**: Validates all preceding phases (0–7). Results feed back into threshold adjustments in Phases 2, 4, and 5.

---

## 🧪 Verification & Runnable Proof

```bash
# Verified 2026-12-24 22:41 IST
JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:testDebugUnitTest :app:assembleRelease --no-daemon
# Result: BUILD SUCCESSFUL (app/build/outputs/apk/release/app-release.apk — 166.43 MB)

# Run instrumentation tests
./gradlew :app:connectedDebugAndroidTest --info
```
