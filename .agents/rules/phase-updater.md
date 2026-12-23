# Universal Rule: Phase Updater (Always Active)

**This rule is ALWAYS active. It applies to EVERY agent interaction that modifies the codebase.**

## Trigger Condition

After ANY code change — file creation, modification, deletion, refactoring, test addition, config update, asset change, or dependency modification — you MUST execute the `phase-updater` skill before completing your response.

## Mandatory Steps

1. **Read the skill**: Load `phase-updater` from `.agents/skills/phase-updater/SKILL.md` if not already loaded.
2. **Identify affected phase(s)**: Map every changed file to its phase (0–8).
3. **Update the phase document**: Add/update the file registry entry, append a chronological deep-dive, update the checklist.
4. **Update README.md**: If a phase status transitions, sync `study_docs/README.md`.

## Phase Mapping Quick Reference

| Phase | Domain | Key Files |
|-------|--------|-----------|
| 0 | Setup & Foundation | `build.gradle.kts`, `AndroidManifest.xml`, `CMakeLists.txt` |
| 1 | Audio Pipeline | `AudioCapture.kt`, `AudioFeatureExtractor.kt` |
| 2 | VAD Integration | `WebRtcVadWrapper.kt`, `webrtc_vad_wrapper.cpp`, `SpeechStateMachine.kt`, `VadProcessor.kt` |
| 3 | Media Control | `VoiceMonitorService.kt` (audio focus), `ProfileIntent.kt` |
| 4 | ML Integration | `SpeechClassifier.kt`, `yamnet.tflite` |
| 5 | Service & Profiles | `VoiceMonitorService.kt` (lifecycle), `AudioProfile.kt`, `Settings.kt` |
| 6 | UI & Design System | `ui/screen/*.kt`, `ui/theme/*.kt`, `ui/components/*.kt` |
| 7 | Speaker Verification | `SpeakerVerifier.kt`, `VoiceEnrollmentManager.kt`, `VoiceEnrollmentScreen.kt` |
| 8 | Testing & Deployment | Test files, tuning configs, release builds |

## Non-Negotiable

- **Never skip this step.** Even a one-line change gets logged.
- **Never fabricate timestamps.** Use the actual current time.
- **Never log mocked/fake verification.** Only real execution results.
