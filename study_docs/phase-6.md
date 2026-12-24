# Phase 6: UI & Design System

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-24 21:39 IST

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
| [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt) | `ui.components` | Interactive Filament (`sceneview:2.3.0`) GLB 3D viewer for textured Kraken headphones | `Model3DViewer`, `hasGlbModelAsset` |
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

### 🔄 Update 2026-12-24 — Fixed glTF `matrix` Conflict on `cassette_headphones.glb` via `CenterPivot`
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/cassette_headphones.glb` (`824.1 KB`): Rebuilt from `assets/models_raw/cassette_headphones_draft.glb` honoring Sketchfab's 4×4 column-major `matrix` transforms (which Filament prioritizes over `translation`/`rotation` per glTF 2.0 spec). Confirmed the original mesh was already upright (`Arc` at `Y=+3.753`, earcups symmetrical at `Z=±1.37`, full `Y=[0.0, 4.545]`), wrapped `node[0]` in a clean `CenterPivot` parent node (`translation=[0.0, -2.272, 0.0]`, zero `matrix` conflict) so vertical center sits at `0.0`, and slightly brightened the Pausify Red accents.
- **What Changed**: Fixed why the Retro cassette headset still appeared pushed upward off the top of the screen and rotating around its bottom edge.
- **Technical Deep-Dive & Pedagogical Rationale**: Per glTF 2.0, `translation`/`rotation`/`scale` are ignored on any node that also defines `matrix`. Wrapping the original root in a dedicated `CenterPivot` node leaves all child matrices intact while guaranteeing exact centering and upright orientation in Filament.
- **Impact on Upstream/Downstream Subsystems**: Asset-only fix; no Kotlin changes needed.

### 🔄 Update 2026-12-24 — Zero-Crash Dual-GLB Switcher, Retro Orientation Fix & Wider/Crisper Art Glow
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Preloaded both `headphones.glb` and `cassette_headphones.glb` inside a single permanent `rememberNodes {}` container and switched instantaneously via `ModelNode.isVisible` driven by `rememberUpdatedState(activeGlbFileName)` (disables touch handlers when `activeGlbFileName == null` so `VolumetricSphere` receives input). Increased dimmed album-art backdrop presence (`blur 18dp → 8dp`, `scale 1.0 → 1.24`, `alpha 0.62/0.38`, wider radial vignette).
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Removed `key(glbFile)` so Filament's `Scene`/`Engine` is never disposed/recreated when switching `STUDIO ↔ RETRO ↔ SPHERE`.
  - `app/src/main/assets/models/cassette_headphones.glb` (`824.1 KB`): Flipped root node 180° around Z (`rot=[0, 0, 1, 0]`) so the headband (`Arc`) sits upright at `+Y` and recentered on the true headphone body (headband + both earcups, ignoring the protruding cable) so its pivot & axes match `headphones.glb` identically (`±Z` earcups, `+Y` headband, center `0,0,0`).
- **What Changed**: Fixed the crash when toggling models live in Settings, matched the retro model's upright orientation/pivot to the studio model, and made the album-art backdrop larger and sharper.
- **Technical Deep-Dive & Pedagogical Rationale**: Using `key(glbFile)` tore down and recreated Filament's native `Scene`/`SurfaceView` on the same Activity window—the same crash trigger as tab-switch disposal. Keeping both nodes alive and toggling `isVisible` achieves 0ms crash-free switching.
- **Impact on Upstream/Downstream Subsystems**: Keeps the lightweight 824 KB cassette model resident in GPU memory alongside the studio model; audio/service pipelines unaffected.

### 🔄 Update 2026-12-24 — Dimmed Vignette Album-Art Backdrop & Dual 3D Models (`STUDIO` + `RETRO`)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - `app/src/main/assets/models/cassette_headphones.glb` (`824.1 KB`, added): Restyled all 15 materials from [`assets/models_raw/cassette_headphones_draft.glb`](file:///d:/Projects/Pausify/assets/models_raw/cassette_headphones_draft.glb) into a Retro-Stealth Pausify palette (obsidian shells, brushed gunmetal hardware, smoked glass cassette windows, glowing red LED indicator, anodized red tape reels & red stripes), stripped non-core Sketchfab extensions (`KHR_materials_transmission`, `KHR_materials_emissive_strength`), and recentered exact transformed vertex bounds to `(0.0, 0.0, 0.0)`.
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Expanded `VisualizerStyle` to 3 options (`SPHERE`, `HEADPHONES` labeled `STUDIO`, and `CASSETTE` labeled `RETRO`); `SettingsScreen`'s toggle updates automatically.
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Removed tap particle ripple `Canvas` and added a `Crossfade` blurred (`18.dp`), dimmed (`0.50` playing / `0.28` paused) album-art backdrop with radial OLED `#000000` vignette and top/bottom fade behind the transparent Filament `Scene`.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Collected `MediaSessionListenerService.activeMediaFlow`, refreshed snapshot on mount, passed `albumArt` to `Model3DViewer`, and wrapped `Model3DViewer` in `key(glbFile)` to cleanly swap between `headphones.glb` and `cassette_headphones.glb`.
- **What Changed**: Replaced tap ripples with a live album-art vignette glow behind the 3D headset and shipped both themed 3D headphone models side by side.
- **Impact on Upstream/Downstream Subsystems**: Reuses existing `MediaSessionListenerService` (requires Notification Access granted in Settings/Live Monitor to display album art); APK grew ~0.8 MB (`190.19 → 190.99 MB`).

### 🔄 Update 2026-12-24 — Larger Scale, Tap Particle Ripple & Screen-Space Quaternion Trackball
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Increased `scaleToUnits` (`1.48f → 1.64f`), added a transparent-backed Compose `Canvas` shockwave ripple (2 concentric expanding rings + 32 radial Pausify Red/white spark particles, up to 4 overlapping ripples, `1,100ms` fade) rendered directly behind `Scene` on tap, and replaced Euler `Rotation(pitch, yaw, 0)` with pure screen-space quaternion arcball math (`axisAngleQuat`/`mulQuat` applied to `ModelNode.quaternion`) so drags tilt naturally from any angle including dead front-faced, with smooth upright self-righting (`localUp × worldUp`) after 2s of idle while keeping continuous yaw rotation.
- **What Changed**: Eliminated Euler axis-swap when front-faced, added reactive particle bursts behind the headphones on tap, and boosted default size.
- **Impact on Upstream/Downstream Subsystems**: Visual/interaction-only polish inside `Model3DViewer.kt`; zero audio/service changes.

### 🔄 Update 2026-12-24 — Larger Default Scale, Natural Pitch Drag, Idle Levitation Spin & Bidirectional Toggle Spin
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Increased `scaleToUnits` (`1.08f → 1.48f`), negated vertical drag (`dPitch = -dragAmount.y * sens`) to fix inverted tilt, replaced static sway with continuous slow Y-axis rotation (`20°/s` following `idleYawDir`) plus seamless vertical levitation (`bobY = sin(phase) * 0.055f`) and pitch drift (`cos(phase) * 2.5f`), and added `spinDirection` (`+1` activate / `-1` deactivate) so deactivation spins down in the opposite direction with haptic feedback and smoothly hands off into matching idle rotation.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Replaced `awaitingStartSpin` with signed `awaitingSpinDir` (`1` / `-1`) and passed `spinDirection` to `Model3DViewer` so only Homepage button starts/stops trigger directional spin+haptic once `isRunning` confirms the state change.
- **What Changed**: Polished final sizing, touch ergonomics, ambient floating feel, and symmetric start/stop kinetic feedback.
- **Impact on Upstream/Downstream Subsystems**: Visual/interaction-only polish; zero audio/service changes.

### 🔄 Update 2026-12-24 — Centered Headphone Origin/Pivot & Fixed `onFrame` Scale Overwrite Bug
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (`16.12 MB`): Computed exact world-space transformed vertex bounds of the `Sphere.001` subtree (`min=[-1.015, 0.689, -4.039]`, `max=[1.002, 5.307, 0.622]`, `ctr=[-0.007, 2.998, -1.708]`) and shifted `node[18]` (`Sphere.001`) translation so the exact geometric center is `[0.0, 0.0, 0.0]` (`[-0.038, 1.4286, 0.0107]`).
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Captured `baseScaleRef[0] = node.scale.x` immediately after `ModelNode(scaleToUnits = 1.08f, ...)` construction (verified synchronous in SceneView 2.3.0 `ModelNode` bytecode) and multiplied pulse scaling by `baseScaleRef[0]` inside `onFrame` instead of overwriting `node.scale` back to `1.0f`; set `node.position = Position(0f, 0f, 0f)` and `cameraNode.position.y = 0f`.
- **What Changed**: Fixed why the headphones were zoomed ~4.4× too large, pushed off the top-left of the screen, and orbiting off-center when dragged.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - `ModelNode(scaleToUnits = 1.08f)` sets `node.scale` to `1.08 / 4.66 ≈ 0.232f` inside its constructor. Our `onFrame` previously wrote `node.scale = Direction(totalScale)` with `totalScale ≈ 1.0f`, wiping out `scaleToUnits` on frame 1 (masked earlier on the pre-normalized `2.0`-unit Kraken mesh, severe on the `4.66`-unit Blender GLB).
  - Shifting `node[18]` so the exact transformed vertex bbox center sits at `(0, 0, 0)` aligns both the resting framing and the interactive yaw/pitch rotation axis directly through the center of the headphones.
- **Impact on Upstream/Downstream Subsystems**: Visual/interaction fix only; audio, service, and tab-switch crash fix unaffected.

### 🔄 Update 2026-12-24 — Stealth Pausify + Anodized Red Restyle of `headphones.glb`
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (`16.12 MB`): Restyled all materials in-place (preserving original vertex/normal/UV buffers and `Cube.003` deletion) by appending 2 seamless 256×256 procedural PNG textures (`Obsidian_Carbon_BaseColor` diagonal 2×2 carbon twill for outer earcup shells, `Charcoal_Fabric_BaseColor` heathered dark cloth keeping the 1K Denim normal+roughness maps), converting solid `baseColorFactor` values to glTF linear RGB (`Metal` brushed dark gunmetal `#787D87`, `Dark Charcoal Cloth` `#262930`, `Matte Graphite` `#1A1C21`, `Matte Leatherette` `#16181C`), and assigning 2 new subtle accent materials (`Pausify Red Ring` anodized `#E0052B` on `Sphere.prim[2]` outer earcup bezel, `Pausify Red Cord` `#C20828` on `BezierCurve.003`/`004` braided cords).
- **What Changed**: Replaced the original brown wood, blue denim, and white cotton palette with a cohesive Stealth Pausify + subtle red accent finish matching the dark OLED app theme.
- **Technical Deep-Dive & Pedagogical Rationale**: Appending new PNG `bufferViews` to the end of the GLB binary chunk leaves every existing accessor/bufferView offset untouched; keeping the original `Metal` and `Denim` normal/roughness maps retains photorealistic surface micro-detail under Filament PBR lighting.
- **Impact on Upstream/Downstream Subsystems**: Visual-only asset update (`190.08 → 190.19 MB`); no Kotlin or service changes.

### 🔄 Update 2026-12-24 — Physically Removed `Cube.003` Backdrop from `headphones.glb`
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (`16.01 MB`): Physically popped `Cube.003` from `gltf.nodes` (`20 → 19`), `gltf.meshes` (`15 → 14`), and the purple `Material` from `gltf.materials` (`7 → 6`), verifying zero remaining references directly inside the packaged APK (`hasCube=False`).
- **What Changed**: Previously `Cube.003` was only removed from `scenes[0].nodes`, and Filament `gltfio` still created/rendered the entity from `gltf.nodes`/`meshes`, causing the purple studio wall to appear and skew framing.
- **Technical Deep-Dive & Pedagogical Rationale**: Filament's `createModelInstance` loads entities from the asset's full node/mesh arrays, not just `scenes[0].nodes`. Removing the root reference alone leaves unparented meshes rendered; physically deleting the trailing `Cube.003` node, mesh, and material cleanly fixes both visibility and `ModelNode` bounding-box centering without shifting any earlier indices.
- **Impact on Upstream/Downstream Subsystems**: Fixes purple backdrop and restores proper centering of the wood/metal/denim headphones; no Kotlin changes needed.

### 🔄 Update 2026-12-24 — Native PBR `HEADPHONES.glb` Integration & Service-Start Spin-Down Animation
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (`16.01 MB`, `62,451` verts, `74,904` tris): Replaced the converted Kraken mesh with [`assets/models_raw/HEADPHONES.glb`](file:///d:/Projects/Pausify/assets/models_raw/HEADPHONES.glb), preserving all 9 embedded PBR textures (`Wood063_2K`, `Denim_Fabric`, `Metal`, plus `White Cotton` & `Black Plastic`) byte-for-byte while filtering out `Cube.003` (the giant 52×24×136-unit purple Blender studio backdrop box) from `scenes[0].nodes` and stripping the 2 embedded Blender turntable animations (`Sphere.001Action`, `Cube.003Action`).
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Switched resting yaw to `58°` / pitch `6°` (earcups lie along Z in this model), set `autoAnimate = false`, tuned neutral 3-point PBR studio lighting (`68k` key, `46k` cool rim, `30k` warm-neutral fill), added `spinTrigger` prop that triggers `CONFIRM`/`VIRTUAL_KEY` haptic + `1,080°/s` spin with frame-rate-independent exponential deceleration (`0.962^(60·dt)`), scale pop, and shortest-angle wrapping (`wrapAngleNear`) back to rest.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Added `awaitingStartSpin` + `spinTrigger` so the spin+haptic burst fires strictly when starting the service from the Homepage `LISTENING` button and `isRunning` actually becomes `true`.
- **What Changed**: Swapped in the user's high-res PBR Blender GLB cleanly and added celebratory spin-down feedback when engaging monitoring on Home.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Without filtering `Cube.003` out of the scene root, `ModelNode(scaleToUnits = 1.06f)` would fit the 136-unit backdrop box instead of the headphones, making them invisible inside a purple cube.
  - Wrapping `yawDeg` modulo `360°` around `REST_YAW_DEG` after spin-down prevents the idle return animation from unwinding backwards.
- **Impact on Upstream/Downstream Subsystems**: Debug APK grew ~12.2 MB (`177.88 → 190.08 MB`) due to embedded 2K/1K PBR textures; audio/VAD/service pipelines unaffected.

### 🔄 Update 2026-12-24 — glTF Linear Color Fix, Glowing Red Logo & Smaller Resting Framing
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (`3.81 MB`, `89,876` verts, `228,491` tris): Converted every non-textured `baseColorFactor` from sRGB to **LINEAR** (fixing washed-out silver-grey frames/yokes/hinges), colored **all 5 `Mat.6` logo meshes** (`Logo`, `Rounding_1`, `Cap_1_2`, `Rounding_2`, `Cap_2_2`) glowing Pausify Red (`#FF1744` linear + emissive `[1.0, 0.04, 0.14]`) at high clustering precision (`grid = 320`), and offset the logo `+0.008` units along `Central_part`'s outward normal `(±0.949, -0.314, 0)` to eliminate Z-fighting/clipping.
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Decreased `scaleToUnits` from `1.24f` to `1.06f`, rotated resting angle to `(yaw = -40°, pitch = 6°)` (matching the reference angle so the glowing red logo faces forward), and softened 3-point lighting (`48k` key, `36k` cool rim, `22k` underside fill) with mirrored light directions.
- **What Changed**: Fixed why solid-color parts appeared light grey instead of dark charcoal, revealed the missing logo in glowing red, and shrank the model slightly.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - glTF 2.0 defines `baseColorFactor` in linear RGB, while embedded PNG textures are decoded from sRGB→linear by Filament—so raw `0.20–0.26` factors rendered ~5× brighter (~50–57% sRGB grey), whereas the textured headband/cushions looked dark and accurate.
  - All 5 `Mat.6` sub-meshes form the logo and sat almost flush (`x ≈ ±0.815`) with `Central_part` (`x ≈ ±0.8147`); coloring only `Logo_Mat.6` and leaving it coplanar hid/clipped it.
- **Impact on Upstream/Downstream Subsystems**: Visual-only update; tab-switch crash fix and audio/service pipelines unaffected.

### 🔄 Update 2026-12-24 — Textured Razer Kraken GLB & Tab-Switch Filament Crash Fix
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (`3.69 MB`): Rebuilt from `assets/models_raw/Kraken Headphones.obj` (`83.08 MB`) preserving artist `vn` normals and `vt` UVs, embedding 3 zero-dependency procedural PNG textures (`fabric` 256×256 heathered charcoal weave for ear cushions, `leather` 256×256 mottled matte black for outer headband, `grille` 128×128 black perforated metal mesh for `g=off`), matte gunmetal-charcoal frames/yokes/rings, deep matte black inner pad/center cap, and glowing neon green Razer logo (`#2CE62C`).
  - [`MainActivity.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/MainActivity.kt): Set `HorizontalPager(beyondViewportPageCount = 2)` so switching away from `HomeScreen` keeps the Filament `Scene`/`SurfaceView` alive instead of tearing it down on every swipe (safe because all tabs observe `Settings.settingsVersion` reactively).
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Removed manual `rememberView(engine)` so `Scene` owns its own `View`, consolidated `ModelNode` + rim/underside `LightNode`s inside a single `rememberNodes {}` block (using the no-arg `sceneview:2.3.0` overload) to prevent native double-destroy crashes, moved rotation/scale updates strictly inside `Scene(onFrame = { ... })`, and retuned 3-point lighting (`65k` key, `48k` cool rim, `28k` underside fill) for matte black separation on OLED `#000000`.
- **What Changed**: Fixed the crash when navigating off `HomeScreen` and matched the 3D headphone asset to the user's Razer Kraken reference render.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Google Filament's `gltfio` loader only supports `.glb`/`.gltf`, not `.obj`; converting offline from the 83.08 MB plain-text `.obj` to a compact `3.69 MB` binary `.glb` with embedded PNG textures prevents mobile parse stalls and keeps memory/GPU footprint practical.
  - Separating `Scene` teardown from tab switches (`beyondViewportPageCount = 2`) plus consolidating node ownership under a single `rememberNodes {}` container eliminates the native Filament double-free / detached-EGL race on Android.
- **Impact on Upstream/Downstream Subsystems**: Slightly increases idle composition retention (all 3 tabs stay composed in memory); audio/VAD/service pipelines are unaffected.

### 🔄 Update 2026-12-24 — High-Detail Colored Kraken GLB, Sphere+Headphones Only & Lowered Home Controls
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified**:
  - `app/src/main/assets/models/headphones.glb` (3.26 MB, 85,507 verts, 225,145 tris): Regenerated with normal-preserving clustering + artist `vn` normals, per-group materials (obsidian black shells/cushions, brushed titanium grilles/yokes, anodized crimson rings/caps/braided cable, glowing `#FF0033` logo & outer rim).
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Removed dotted headphones & prism models completely; kept only `SPHERE` and `HEADPHONES`.
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Pulled camera back (`z = 2.95`), scaled model down (`1.24`), and tuned low-key 3-point lighting (`46k`/`32k`/`28k`) so dark obsidian & red accents pop.
  - [`HomeScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/HomeScreen.kt): Removed dead 46dp timer spacer so `SOUND ENVIRONMENT` and `LISTENING` sit closer to the bottom navbar.
  - [`SettingsScreen.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/screen/SettingsScreen.kt): Simplified `HOME VISUALIZER` to 2-way toggle (`SPHERE` | `HEADPHONES`).
- **What Changed**: Fixed washed-out/low-poly headphone look, removed extra dotted shapes, shrunk model slightly, and lowered Home controls.

### 🔄 Update 2026-12-24 — Solid 3D Kraken Headphones GLB + Interactive Filament Viewer
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - `app/src/main/assets/models/headphones.glb` (0.83 MB): Converted from 83.08 MB `Kraken Headphones.obj` (800,562 → 48,391 tris) with multi-material graphite/leather/metallic shell and `#FF0033` Pausify Red emissive accent trim.
  - [`Model3DViewer.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/Model3DViewer.kt): Interactive Google Filament (`sceneview:2.3.0`, `filament:1.56.0`) GLB viewer with 3-point studio lighting, transparent OLED black backdrop, 2-axis finger drag rotation, flick inertia, tap haptics + scale pop, music-reactive pulse, and smooth 2s idle auto-return to resting angle.
  - [`VolumetricSphere.kt`](file:///d:/Projects/Pausify/app/src/main/java/com/rohit/voicepause/ui/components/VolumetricSphere.kt): Added exhaustive `VisualizerStyle.AUTO` branches for fallback rendering.
  - [`libs.versions.toml`](file:///d:/Projects/Pausify/gradle/libs.versions.toml) & [`app/build.gradle.kts`](file:///d:/Projects/Pausify/app/build.gradle.kts): Pinned `sceneview:2.3.0` (`compileSdk = 35` compatible) and `noCompress += "glb"`.
- **What Changed**: Replaced the single-model test placeholder with the real solid shaded Kraken Headphones mesh; other `.glb` models (`sphere`, `earbuds`, `wired`, `speaker`, `prism`) automatically fall back to the dotted 3D renderer until added.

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
# Verified 2026-12-24 21:39 IST
JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug --no-daemon
# Result: BUILD SUCCESSFUL in 9s (app/build/outputs/apk/debug/app-debug.apk — 190.99 MB)
# Verified inside APK: CenterPivot root node[98] translation=[0.0, -2.272474410255079, 0.0]

# Earlier unit + debug verification (2026-12-23)
JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon
# Result: BUILD SUCCESSFUL in 2m 35s
```
