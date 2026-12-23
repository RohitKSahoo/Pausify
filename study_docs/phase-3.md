# Phase 3: Media Control Engine

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-23 19:26 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt) | Root | Audio focus negotiation — requests transient focus to pause media players, releases to resume. Implements `VadProcessorListener` | `VoiceMonitorService` |
| [`ProfileIntent.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ProfileIntent.kt) | Root | Intent-based profile switching for the service | `ProfileIntent` |

---

## 🎯 Implementation Checklist

- [x] Implement AudioFocusRequest for transient audio focus
- [x] Request focus → pause external media (Spotify, YouTube, etc.)
- [x] Release focus → resume external media
- [x] Connect to VadProcessor via `VadProcessorListener`
- [x] Decision engine combining VAD + temporal logic
- [x] Clean pause/resume transitions with no jitter
- [x] `pausedByVoice` state tracking to avoid redundant focus requests
- [x] Music activity monitoring (`musicEverPlayed`, `lastMusicActiveTime`)
- [x] Ambient factor (1.1x) for threshold adjustment
- [x] Auto-stop timeout (60s without music)
- [x] Real `OnAudioFocusChangeListener` handling focus loss, `duckVolume` (`MAY_DUCK` vs `GAIN_TRANSIENT`), `autoResume`, `engineMode`, and phone-call (`MODE_NORMAL`) guard

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Gradual Volume Restore & Live Telemetry Flow
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt): Kept ducking instantaneous; added smooth step-by-step `startGradualVolumeRestore()` (~800ms total) cancelling cleanly on new speech, manual volume changes, calls, or stop. Added `liveSignalFlow` (`micRms`, `speechDetected`, `mediaAction`, `outputGainRatio`, `minVoiceEnergy`).
  - [`VadProcessor.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/audio/VadProcessor.kt): Added throttled (~16 Hz) `onAudioLevel()` callback on `VadProcessorListener`.
- **What Changed**: Smooth fade-in volume restore and real-time filter telemetry.
- **Impact on Upstream/Downstream Subsystems**: Drives `ActivityScreen`'s live signal-through-filter visualizer.

### 🔄 Update 2026-12-23 — Relative Duck Volume Percentage Control
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`Settings.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/Settings.kt): Added `duck_level_percent` (`10..90%`, default `30%`).
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt): Ducks `STREAM_MUSIC` proportionally to the user's current volume (`original * percent / 100`), falls back to `MAY_DUCK` on fixed-volume devices, updates live if slider moves while ducked, and safely restores on silence timeout, toggle-off, phone calls, or teardown without overriding manual volume button changes.
- **What Changed**: Replaced opaque app-controlled `MAY_DUCK` percentage with true user-controlled relative ducking.
- **Impact on Upstream/Downstream Subsystems**: `ControlsScreen` exposes the percentage slider when Duck Volume is enabled.

### 🔄 Update 2026-12-23 — Module 4 Audit Fixes (Media Control & Threading)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt): Confined all audio focus and pause/resume state to `workerHandler`; added real `OnAudioFocusChangeListener`; wired `duckVolume`, `autoResume`, `pauseHoldMs`, `sensitivity`, and `engineMode` via `ActiveConfig`; guarded focus against phone/VoIP calls (`MODE_NORMAL`); only schedules resume when focus request succeeds.
  - [`ProfileIntent.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ProfileIntent.kt): Marked `@Deprecated` (in-process updates flow via `Settings.settingsVersion`).
- **What Changed**: Applied Module 3/4 fixes documented in [`docs/04-background-monitoring-media-control.md`](file:///d:/Projects/Pausify/docs/04-background-monitoring-media-control.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Without a real `OnAudioFocusChangeListener`, manual media resume or incoming calls left `pausedByVoice = true` indefinitely.
  - `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` makes Duck Volume genuinely attenuate instead of hard-pausing.
- **Impact on Upstream/Downstream Subsystems**: `ControlsScreen` switches/modes and `SettingsScreen` timeout now take real effect live without recreating ML sessions.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`VoiceMonitorService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/VoiceMonitorService.kt): Audio focus + decision engine
  - [`ProfileIntent.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ProfileIntent.kt): Profile switching intents
- **What Changed**: Phase 3 documents existing media control engine.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Android `AudioFocusRequest` with `AUDIOFOCUS_GAIN_TRANSIENT` is the OS-level mechanism to signal other apps to pause — this is the same API the dialer uses, ensuring universal compatibility
  - `pausedByVoice` flag prevents re-requesting focus on consecutive speech frames (idempotent pause)
  - `musicEverPlayed` + `lastMusicActiveTime` implements a smart auto-stop: if no music app has been active for 60s, the service stops itself to save battery
  - Ambient factor (1.1x) slightly raises the energy threshold to compensate for environments where the baseline noise floor is higher
  - The service implements `VadProcessorListener` directly — when `onSpeechStarted()` fires, it requests focus; when `onSpeechEnded()` fires, it releases
- **Impact on Upstream/Downstream Subsystems**: Consumes VAD events from Phase 2. Phase 5 wraps this in a foreground service lifecycle. Phase 6 UI displays the running state via `isRunningFlow`.

---

## 🧪 Verification & Runnable Proof

*(Build verification deferred per user request — will run Gradle build after remaining modules are fixed.)*

```bash
# Verify audio focus transitions in logcat
adb logcat -s "VoicePause/Service" -d | grep -i "focus\|pause\|resume" | head -20
```
