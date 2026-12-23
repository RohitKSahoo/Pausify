# Phase 6: UI & Design System

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-23 22:30 IST

---

## 📂 Component & File Registry

### Screens

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt) | `ui.screen` | Main dashboard — service toggle, status indicator, profile selection | `HomeScreen` |
| [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt) | `ui.screen` | Audio tuning controls — sensitivity sliders, threshold adjustments | `ControlsScreen` |
| [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt) | `ui.screen` | App settings — speaker verification toggle, about, preferences | `SettingsScreen` |
| [`ActivityScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt) | `ui.screen` | Activity log — speech detection events, pause/resume history | `ActivityScreen` |
| [`VoiceEnrollmentScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt) | `ui.screen` | Speaker enrollment UI — record voice samples, progress feedback | `VoiceEnrollmentScreen` |
| [`Screens.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/Screens.kt) | `ui.screen` | Navigation route definitions (sealed class) | `Screens` |

### Components

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt) | `ui.components` | 3D-effect animated sphere — pulsing status indicator | `VolumetricSphere` |
| [`WaveformBackground.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/WaveformBackground.kt) | `ui.components` | Animated audio waveform background canvas | `WaveformBackground` |
| [`StatusCard.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/StatusCard.kt) | `ui.components` | Service status display card | `StatusCard` |
| [`PixelRipple.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/PixelRipple.kt) | `ui.components` | Pixel-style ripple touch effect | `PixelRipple` |
| [`GradientRippleEffect.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/GradientRippleEffect.kt) | `ui.components` | Gradient ripple animation on interaction | `GradientRippleEffect` |
| [`ScrambledText.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/ScrambledText.kt) | `ui.components` | Text reveal animation with scramble effect | `ScrambledText` |
| [`PausifyBottomNav.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/PausifyBottomNav.kt) | `ui.components` | Bottom navigation bar | `PausifyBottomNav` |
| [`PausifyHeader.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/PausifyHeader.kt) | `ui.components` | App header / top bar | `PausifyHeader` |

### Theme

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`Theme.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/Theme.kt) | `ui.theme` | Material 3 theme provider | `VoicePauseTheme` |
| [`Color.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/Color.kt) | `ui.theme` | Base color palette | Color constants |
| [`PausifyColors.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/PausifyColors.kt) | `ui.theme` | Custom Pausify brand color scheme | `PausifyColors` |
| [`PausifyTypography.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/PausifyTypography.kt) | `ui.theme` | Custom typography scale | `PausifyTypography` |
| [`PausifyShapes.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/PausifyShapes.kt) | `ui.theme` | Custom shape scheme (rounded corners) | `PausifyShapes` |
| [`Type.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/Type.kt) | `ui.theme` | Material 3 typography definitions | `Typography` |

### Entry Point

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`MainActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt) | Root | Compose activity host — sets up navigation, theme, permission requests | `MainActivity` |

---

## 🎯 Implementation Checklist

- [x] Material 3 / Material You theme with dynamic colors
- [x] Custom Pausify color scheme, typography, and shapes
- [x] HomeScreen with pulsing status indicator and profile cards
- [x] ControlsScreen with audio tuning sliders
- [x] SettingsScreen with preferences
- [x] ActivityScreen with detection event log
- [x] VoiceEnrollmentScreen for speaker registration
- [x] Bottom navigation with route-aware selection
- [x] VolumetricSphere animated status indicator
- [x] WaveformBackground canvas animation
- [x] PixelRipple and GradientRippleEffect touch feedback
- [x] ScrambledText reveal animation
- [x] `LazyColumn` and `InfiniteTransition` animations
- [x] Environment icons (🏠, ☕, 🚗) on profile cards
- [x] Edge-to-edge dark system bars, `safeDrawing` insets, lazy async ONNX loading in `EnrollmentOverlay`, unified permission flow (rationale + permanent denial + Android 13+ notification warning), `rememberSaveable` `AppOverlay` enum, toggle debounce
- [x] Reactive `Settings.settingsVersion` UI binding across all screens, live `ActivityScreen` metrics, real `SettingsScreen` service toggle + atomic Factory Reset dialog, real `BuildConfig` version labels, `ScrambledText`/`PausifyHeader`/`PausifyBottomNav` polish, dead template `Color.kt`/`Type.kt` removed

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Settings Visualizer Toggle, QS Headphones Icon, Enhanced 3D Models & GitHub Updater
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`ic_qs_tile.xml`](file:///d:/Projects/Pausify/app/src/main/res/drawable/ic_qs_tile.xml): Changed QS tile icon to crisp monochrome headphones.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt) & [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Moved 3-way `HOME VISUALIZER` toggle into Settings and added `CHECK FOR UPDATES`.
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Sculpted 3D headphones with animated dotted waveform between earcups + upgraded crystal-lattice 3D prism with dual traveling photon pulses and 6 dispersed spectral rays.
  - [`UpdateManager.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/updater/UpdateManager.kt), [`UpdateCheckJobService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/updater/UpdateCheckJobService.kt), [`UpdateDialog.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/UpdateDialog.kt), [`file_paths.xml`](file:///d:/Projects/Pausify/app/src/main/res/xml/file_paths.xml), [`UpdateManagerTest.kt`](file:///d:/Projects/Pausify/app/src/test/java/com/rohit/voicepause/updater/UpdateManagerTest.kt): Zero-dependency GitHub Releases updater (`RohitKSahoo/Pausify`) with `ETag`/6h cooldown, strict SemVer, ABI asset selection, SHA-256 verification, `FileProvider` installer, daily `JobScheduler` notifications, cold/warm deep-links, and `ON_RESUME` auto-install.
- **What Changed**: Completed all 4 user requests cleanly with zero added dependencies.

### 🔄 Update 2026-12-23 — Heading Consistency, QS Tile Add Button & 3-Way 3D Visualizer
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt) & [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Matched headings (`36sp`, `SemiBold`, `-0.5sp`, `42sp`); added contextual Android 13+ `QUICK SETTINGS TILE` pin row in Settings.
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt) & [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Added `VisualizerStyle` (`SPHERE` / `HEADPHONES` / `PRISM` with animated dotted light beam + dispersed spectrum) and persisted 3-way toggle.
- **What Changed**: Expanded Home centerpiece to 3 interactive 3D dotted models and added in-app Quick Settings Tile pinning.

### 🔄 Update 2026-12-23 — Final UI Polish & Default Typography
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Deleted**:
  - Deleted [`PausifyTypography.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/PausifyTypography.kt) and reverted [`Theme.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/Theme.kt) to standard Material 3 default typography.
  - [`ActivityScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt): Changed center gate to a sleek mobile phone outline with `PAUSIFY` inside; removed `ENGINE OFFLINE · FILTER BYPASSED` subtext and tightened spacing; centered & slightly shrunk the 3-column footer readouts.
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Smoothly returns tilt back to `INITIAL_PITCH` after 2s of idleness.
  - [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt) & [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Removed `ENGINE CONFIGURATION V1.0` subtitle.
- **What Changed**: Applied final user-requested polish tweaks across Monitor, Home, Controls, and Settings.

### 🔄 Update 2026-12-23 — Fixed Header & Interactive 3D VolumetricSphere
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`MainActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt): Hoisted single fixed `PausifyHeader()` above `HorizontalPager` so the brand title stays pinned during tab swipes.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt), [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt), [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Removed duplicate per-page `PausifyHeader()` (removes left back arrow on Settings).
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Added full 2-axis 3D finger rotation with flick inertia, ambient yaw resume, tap-triggered concentric expanding ripple/shell layers (up to 4 overlapping), and `CLOCK_TICK` haptic feedback.
- **What Changed**: Pinned navigation chrome and turned the Home centerpiece into a tactile 3D audio object.
- **Impact on Upstream/Downstream Subsystems**: Zero change to audio/service behavior; drags starting on the sphere rotate it instead of hijacking pager swipes.

### 🔄 Update 2026-12-23 — Hardware Console Redesign & Typography/Visibility Fixes
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`AndroidManifest.xml`](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml): Added `<queries>` for `MAIN`/`LAUNCHER` apps so Android 11+ resolves media app icons & names (fixing raw package names like `echo.music.iad1tya`).
  - [`PausifyTypography.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/theme/PausifyTypography.kt): Mapped every Material 3 slot to Montserrat/Inter (killing serif fallbacks) and exported tabular `MonoTelemetry` style.
  - [`ActivityScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt): Redesigned into a flush hairline audio console (removed 3-card stack), fixed `STANDBY`/`BYPASS` states, added header back button, compact album-art + app-icon strip, hero signal pipeline with numeric `RMS`/`THR`/`OUT` readouts, and 3-column footer strip.
  - [`MainActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt): Wired `onClose` so the back arrow dismisses Live Monitor without stopping the service.
- **What Changed**: Eliminated serif fallback, raw package name leak, contradictory standby labels, and generic card-stack layout.
- **Impact on Upstream/Downstream Subsystems**: Full app now renders consistently with Montserrat/Inter + tabular monospace telemetry.

### 🔄 Update 2026-12-23 — Sensitivity Context, Media Source Card & Filter Stream UI
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt): Fixed Sensitivity subtitle to `SPEECH TRIGGER RESPONSE SPEED`, added `FEWER TRIGGERS` / `FASTER RESPONSE` range hints, and live per-profile ms trigger estimate.
  - [`MediaSessionListenerService.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MediaSessionListenerService.kt): Optional `NotificationListenerService` exposing active playing app icon, name, title, artist, and album art.
  - [`AndroidManifest.xml`](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml): Registered `MediaSessionListenerService`.
  - [`ActivityScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt): Added real `MediaPlayingCard` (with one-tap Notification Access enable prompt if needed) and `SignalFilterCard` showing live mic audio entering the `PAUSIFY` filter and real filtered/ducked/paused media exiting.
- **What Changed**: Upgraded Live Monitor into a real audio-pipeline console and clarified Sensitivity semantics.
- **Impact on Upstream/Downstream Subsystems**: Reads `VoiceMonitorService.liveSignalFlow` and `MediaSessionListenerService.activeMediaFlow`.

### 🔄 Update 2026-12-23 — Duck Level Slider & Dynamic Auto-Restore Label
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt): Added animated `DUCK LEVEL` slider (`10%..90%` in 10% steps) inside the `DUCK VOLUME` card; dynamically renames `AUTO RESUME` → `AUTO RESTORE VOLUME` (`RESTORE LEVEL AFTER SPEECH`) when Duck Volume is enabled.
- **What Changed**: Gave users explicit control over relative ducking depth and clearer mode-aware toggle copy.
- **Impact on Upstream/Downstream Subsystems**: Bound reactively to `Settings.settingsVersion` and `VoiceMonitorService`.

### 🔄 Update 2026-12-23 — Modules 9 & 10 Audit Fixes (UI Screens, Components & Theme)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Deleted**:
  - [`MainActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt): Wired `isRunning` and `onToggleService` to `SettingsScreen`.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Removed 200ms `Settings.isServiceRunning` poll & dead 1s timer; bound profile to `settingsVersion`; polls `isMusicActive` at 750ms only while running; added accessibility semantics.
  - [`ControlsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ControlsScreen.kt): Bound controls to `settingsVersion`; persists sensitivity in `onValueChangeFinished`; real `BuildConfig.VERSION_NAME`.
  - [`ActivityScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/ActivityScreen.kt): Replaced hardcoded placeholders with real profile, running state, engine mode, and live `mm:ss` timer; guarded grid `stepPx`.
  - [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Wired Background Process switch to real service toggle; reactive `settingsVersion`; confirmation dialog + atomic `Settings.resetAll()`; real `BuildConfig` version footer.
  - [`VoiceEnrollmentScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/VoiceEnrollmentScreen.kt): Uses `applicationContext`, added `verticalScroll` (fixed `weight(1f)` spacer), and mic `contentDescription`.
  - [`ScrambledText.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/ScrambledText.kt), [`PausifyHeader.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/PausifyHeader.kt), [`GradientRippleEffect.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/GradientRippleEffect.kt), [`PausifyBottomNav.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/PausifyBottomNav.kt), [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Fixed initial-mount scramble, dead icons, stale ripple origin, tab accessibility semantics, and duplicate `lerp`.
  - Deleted unused template `ui/theme/Color.kt` and `ui/theme/Type.kt`.
- **What Changed**: Applied fixes documented in [`docs/09-ui-screens.md`](file:///d:/Projects/Pausify/docs/09-ui-screens.md) and [`docs/10-ui-components-theme.md`](file:///d:/Projects/Pausify/docs/10-ui-components-theme.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Observing `Settings.settingsVersion` replaces brittle one-shot `remember` caches and keeps `Home`, `Controls`, `Activity`, and `Settings` coherent after enrollment or reset.
  - Persisting slider values on `onValueChangeFinished` avoids dozens of disk writes and live reloads per drag.
- **Impact on Upstream/Downstream Subsystems**: Full end-to-end reactivity between `Settings`, `VoiceMonitorService`, and Compose UI.

### 🔄 Update 2026-12-23 — Module 2 Audit Fixes (App Entry, Permissions & Navigation Shell)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Deleted**:
  - [`MainActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt): Added `enableEdgeToEdge` with dark `SystemBarStyle` and `WindowInsets.safeDrawing`; moved `SpeakerVerifier` loading lazily to `Dispatchers.IO` inside `EnrollmentOverlay` with cancellation-safe cleanup; replaced dual booleans & dead `rememberNavController()` with `rememberSaveable` `AppOverlay` enum; added `RECORD_AUDIO` pre-check, rationale & permanent-denial dialog, `POST_NOTIFICATIONS` once-per-session prompt + snackbar, `ForegroundServiceStartNotAllowedException`/`SecurityException` handling, 750ms toggle debounce, `beyondViewportPageCount = 0`, and explicit imports.
  - [`Screens.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/Screens.kt): Updated `Screen.Activity` icon to `Icons.Default.GraphicEq`.
  - Deleted stray root `ui/screen/Screens.kt`.
- **What Changed**: Applied Module 2 fixes documented in [`docs/02-app-entry-permissions-navigation.md`](file:///d:/Projects/Pausify/docs/02-app-entry-permissions-navigation.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Moving `speaker.onnx` (20.99 MB) session creation off `Activity.onCreate()` onto `Dispatchers.IO` inside `EnrollmentOverlay` eliminates cold-start ANR risk and avoids keeping a duplicate ONNX session in RAM while enrollment isn't open.
  - Instantiating `candidate` before `withContext(Dispatchers.IO)` and releasing on `CancellationException` or `!isActive` prevents native session leaks if the user backs out mid-load.
  - Pre-checking `RECORD_AUDIO`, gating enrollment too, and debouncing `startForegroundService`/`stopService` prevent silent dead-end UX and Android 12+ `ForegroundServiceDidNotStartInTimeException`.
- **Impact on Upstream/Downstream Subsystems**: Enrollment now requires `RECORD_AUDIO` before opening; `SettingsScreen` is no longer kept offscreen-cached via `beyondViewportPageCount`.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**: All 20 UI files listed in registry above.
- **What Changed**: Phase 6 documents the complete UI layer.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Jetpack Compose chosen over XML views for declarative UI and reactive state binding to `isRunningFlow`
  - Material 3 dynamic theming adapts to the user's wallpaper colors on Android 12+
  - Custom design tokens (`PausifyColors`, `PausifyTypography`, `PausifyShapes`) ensure consistency across screens while remaining distinct from generic Material defaults
  - `VolumetricSphere` uses `InfiniteTransition` for continuous pulsing animation — provides immediate visual feedback that the service is alive
  - `WaveformBackground` draws on a Canvas composable with sine wave calculations — gives the app an audio-centric identity
  - `LazyColumn` in HomeScreen prevents recomposition of off-screen profile cards
  - Navigation uses a sealed class `Screens` for type-safe route definitions
- **Impact on Upstream/Downstream Subsystems**: Binds to Phase 5 (`isRunningFlow`, profile selection). VoiceEnrollmentScreen connects to Phase 7. Activity log consumes speech events from Phases 2–4.

---

## 🧪 Verification & Runnable Proof

```bash
# Verified 2026-12-23
JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon
# Result: BUILD SUCCESSFUL in 2m 35s (zero warnings in MainActivity.kt / Screens.kt)
```
