# 📚 VoicePause — Study Documentation Index

> **Project**: VoicePause (Pausify)
> **Architecture**: Android-native real-time speech detection → media pause/resume engine
> **Package**: `com.rohit.voicepause`
> **Last Updated**: 2026-10-27 15:30 IST

---

## 🏗️ Phase Overview

| Phase | Domain | Status | Summary |
|-------|--------|--------|---------|
| [Phase 0](phase-0.md) | Project Setup & Foundation | 🟢 Completed | Gradle, manifest, NDK, module structure, dependency management |
| [Phase 1](phase-1.md) | Audio Pipeline | 🟢 Completed | 16kHz mono AudioRecord capture, feature extraction, buffer management |
| [Phase 2](phase-2.md) | VAD Integration | 🟢 Completed | WebRTC VAD via JNI, SpeechStateMachine, temporal density filtering |
| [Phase 3](phase-3.md) | Media Control Engine | 🟢 Completed | Audio focus negotiation, pause/resume decision engine |
| [Phase 4](phase-4.md) | ML Integration | 🟢 Completed | YAMNet TFLite inference, SpeechClassifier, confidence thresholding |
| [Phase 5](phase-5.md) | Foreground Service & Profiles | 🟢 Completed | Persistent service lifecycle, AudioProfile presets, Settings |
| [Phase 7](phase-7.md) | Speaker Verification | ⏸️ Coming Soon | Deferred per audit (`docs/08-speaker-verification-enrollment.md`); disabled in UI & runtime |
| [Phase 8](phase-8.md) | Testing, Tuning & Deployment | 🟡 In Progress | Real-world testing, threshold tuning, APK release |

---

## 📐 Architecture Overview
?
```
┌─────────────────────────────────────────────────────────┐
│                    VoicePause App                        │
├──────────┬──────────┬──────────┬────────────────────────┤
│  UI      │  Service │  Audio   │  ML / Verification     │
│  Layer   │  Layer   │  Layer   │  Layer                 │
├──────────┼──────────┼──────────┼────────────────────────┤
│ Home     │ Voice    │ Audio    │ SpeechClassifier       │
│ Controls │ Monitor  │ Capture  │ (YAMNet/TFLite)        │
│ Settings │ Service  │ VAD      │ SpeakerVerifier        │
│ Activity │          │ State    │ (ONNX Runtime)         │
│ Enroll   │          │ Machine  │ VoiceEnrollment        │
├──────────┴──────────┴──────────┴────────────────────────┤
│              Native Layer (C++ / JNI)                    │
│              WebRTC VAD via webrtc_vad_wrapper.cpp        │
└─────────────────────────────────────────────────────────┘
```

---

## 📊 Data Flow

```
Microphone (16kHz, mono)
    │
    ▼
AudioCapture (AudioRecord)
    │
    ├──▶ AudioFeatureExtractor (RMS / energy)
    │
    ▼
VadProcessor
    ├──▶ WebRtcVadWrapper (JNI → C++ → libwebrtc_vad)
    ├──▶ SpeechStateMachine (temporal density filter)
    │
    ▼
SpeechClassifier (YAMNet TFLite) ← confidence gate
    │
    ├──▶ SpeakerVerifier (ONNX, optional) ← voice lock gate
    │
    ▼
VoiceMonitorService
    ├──▶ AudioFocusRequest → Pause media
    └──▶ Release focus → Resume media
```

---

## 🔗 Cross-Phase Dependencies

```mermaid
graph LR
    P0[Phase 0: Setup] --> P1[Phase 1: Audio]
    P1 --> P2[Phase 2: VAD]
    P2 --> P3[Phase 3: Media Control]
    P1 --> P4[Phase 4: ML]
    P4 --> P3
    P3 --> P5[Phase 5: Service & Profiles]
    P5 --> P6[Phase 6: UI]
    P4 --> P7[Phase 7: Speaker Verification]
    P2 --> P7
    P5 --> P8[Phase 8: Testing & Deployment]
    P6 --> P8
    P7 --> P8
```
