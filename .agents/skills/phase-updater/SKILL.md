---
name: phase-updater
description: >-
  Updates each phase in `study_docs/phase-n.md` and `study_docs/README.md` when changes are made.
  Tracks what the changes did, what files changed, their use and location, and comprehensive
  architectural and pedagogical explanations, making study docs dynamic and continuously synced.
---

# Phase Updater Skill (`study_docs/`)

This skill governs the continuous, dynamic synchronization of VoicePause's study documentation in `study_docs/`. Every file creation, modification, refactoring, or test execution MUST be recorded in the corresponding phase document.

---

## 📌 Non-Negotiable Core Protocol: Live Phase Sync

Whenever any change is made to the codebase (audio pipeline, VAD, ML models, speaker verification, media control, UI, service, native C++, config, tests, or assets):

### 1. Identify Target Phase(s)
Map the changed files to the appropriate phase document:
- **Phase 0 (`study_docs/phase-0.md`)**: Project setup & foundation — Gradle config, module structure, AndroidManifest permissions, CMakeLists, dependency management.
- **Phase 1 (`study_docs/phase-1.md`)**: Audio pipeline — `AudioCapture.kt`, `AudioFeatureExtractor.kt`, signal processing, 16kHz mono capture, buffer management.
- **Phase 2 (`study_docs/phase-2.md`)**: VAD integration — `WebRtcVadWrapper.kt` (JNI), `webrtc_vad_wrapper.cpp` (native), `SpeechStateMachine.kt`, `VadProcessor.kt`, temporal density filtering.
- **Phase 3 (`study_docs/phase-3.md`)**: Media control engine — `VoiceMonitorService.kt` audio focus logic, pause/resume decision engine, `ProfileIntent.kt`.
- **Phase 4 (`study_docs/phase-4.md`)**: ML integration — `SpeechClassifier.kt`, YAMNet TFLite model, log-mel spectrogram preprocessing, confidence thresholding, false positive reduction.
- **Phase 5 (`study_docs/phase-5.md`)**: Foreground service & profiles — `VoiceMonitorService.kt` lifecycle, notifications, `AudioProfile.kt`, `Settings.kt`, environment-adaptive profiles.
- **Phase 6 (`study_docs/phase-6.md`)**: UI & design system — Compose screens (`HomeScreen`, `ControlsScreen`, `SettingsScreen`, `ActivityScreen`), theme (`PausifyColors`, `PausifyTypography`, `PausifyShapes`), components (`VolumetricSphere`, `WaveformBackground`, `StatusCard`, `PixelRipple`, `ScrambledText`).
- **Phase 7 (`study_docs/phase-7.md`)**: Speaker verification — `SpeakerVerifier.kt` (ONNX Runtime), `VoiceEnrollmentManager.kt`, `VoiceEnrollmentScreen.kt`, cosine similarity matching, on-device inference.
- **Phase 8 (`study_docs/phase-8.md`)**: Testing, tuning & deployment — real-world testing, threshold tuning, APK build/release, performance profiling, battery optimization.

---

### 2. Update the Target Phase File Registry
In `study_docs/phase-n.md` under `## 📂 Component & File Registry`, ensure every new or modified file is registered:

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`AudioCapture.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/AudioCapture.kt) | `audio` | Real-time 16kHz mono audio streaming via AudioRecord | `AudioCapture` |

Rules for File Registry:
- **Always use clickable markdown links** formatted with forward slashes: `[FileName.kt](file:///d:/Projects/Pausify/path/to/File.kt)`.
- Specify the exact architectural boundary/package.
- Clearly state the purpose and why this file exists in the system.
- List exported classes, functions, interfaces, or constants.

---

### 3. Log the Dynamic Chronological Deep-Dive Entry
Under `## 📝 Dynamic Change Chronology & Deep Dive` in `study_docs/phase-n.md`, prepend/append a new entry with the following strict structure:

```markdown
### 🔄 Update [YYYY-MM-DD] — <Concise Title of Change>
- **Status Transition**: `⚪ Planned` -> `🟡 In Progress` (or `🟡 In Progress` -> `🟢 Completed`)
- **Files Modified / Added**:
  - `[FileName.kt](file:///d:/Projects/Pausify/path/to/FileName.kt)`: <Location & primary function>
- **What Changed**: <Precise summary of code changes, function additions, schema updates>
- **Technical Deep-Dive & Pedagogical Rationale**:
  - <Why this change was designed this way>
  - <How the data flow or algorithmic execution works>
  - <Android-specific rationale: AudioRecord constraints, ONNX vs TFLite tradeoffs, JNI bridging decisions>
- **Impact on Upstream/Downstream Subsystems**: <How this change affects other phases/modules>
```

---

### 4. Update Checklist & Phase Status
1. Check off completed items in `## 🎯 Implementation Checklist` (`- [ ]` -> `- [x]`).
2. Update the Phase Status badge at the top of the file:
   - `⚪ Planned`: Not yet implemented.
   - `🟡 In Progress`: Currently being developed/tested.
   - `🟢 Completed`: Fully implemented, verified with runnable tests.
   - `🔴 Blocked`: Blocked on prerequisite components.
3. Update `Last Updated:` timestamp to current local time.

---

### 5. Sync the Master Index (`study_docs/README.md`)
Whenever a phase status transitions (e.g. from `⚪ Planned` to `🟡 In Progress` or `🟢 Completed`), update the status badge and summary row in [`study_docs/README.md`](file:///d:/Projects/Pausify/study_docs/README.md).

---

### 6. Verification & Runnable Proof
In `## 🧪 Verification & Runnable Proof` of `phase-n.md`, document the exact runnable command and output demonstrating the component works:
```bash
./gradlew :app:testDebugUnitTest --tests "com.rohit.voicepause.*" --info
```
Or for on-device verification:
```bash
adb logcat -s "VoicePause/*" -d | head -50
```
**Strict "No Dummy / No Static Mocks" Doctrine**: Never record mocked fake returns as verification proof. All proof must come from executing live code on the device or emulator.
