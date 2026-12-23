# Phase 0: Project Setup & Foundation

> **Status**: 🟢 Completed
> **Last Updated**: 2026-12-23 18:52 IST

---

## 📂 Component & File Registry

| File Path | Boundary / Package | Purpose & Responsibility | Key Exported Symbols |
|---|---|---|---|
| [`build.gradle.kts`](file:///d:/Projects/Pausify/build.gradle.kts) | Root | Top-level Gradle build config | — |
| [`app/build.gradle.kts`](file:///d:/Projects/Pausify/app/build.gradle.kts) | `:app` | App module build config — SDK versions, NDK setup, dependencies (TFLite, ONNX, Compose) | — |
| [`settings.gradle.kts`](file:///d:/Projects/Pausify/settings.gradle.kts) | Root | Project name (`VoicePause`), repository config, module includes | — |
| [`gradle.properties`](file:///d:/Projects/Pausify/gradle.properties) | Root | JVM args, AndroidX, Kotlin, Compose compiler flags | — |
| [`AndroidManifest.xml`](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml) | `:app` | Permissions (RECORD_AUDIO, FOREGROUND_SERVICE), service/activity declarations | — |
| [`CMakeLists.txt`](file:///d:/Projects/Pausify/app/src/main/cpp/CMakeLists.txt) | `cpp` | CMake config for native WebRTC VAD JNI library build | — |
| [`.gitignore`](file:///d:/Projects/Pausify/.gitignore) | Root | Git exclusion rules | — |
| [`proguard-rules.pro`](file:///d:/Projects/Pausify/app/proguard-rules.pro) | `:app` | ProGuard/R8 minification rules | — |

---

## 🎯 Implementation Checklist

- [x] Initialize Git repository
- [x] Create Android project with Kotlin + Compose
- [x] Configure NDK (29.0.14206865) and CMake (3.22.1)
- [x] Set up TFLite dependencies (task-audio, GPU delegate, support)
- [x] Set up ONNX Runtime Android dependency
- [x] Configure Compose BOM and Material 3
- [x] Set RECORD_AUDIO and FOREGROUND_SERVICE permissions
- [x] Configure `noCompress` for `.tflite` and `.onnx` assets
- [x] Set JNI legacy packaging and ABI filters (arm64-v8a, armeabi-v7a, x86, x86_64)
- [x] Exclude conflicting LiteRT modules
- [x] Remove hardcoded `org.gradle.java.home`, align version catalog deps, remove unused deps (`compose-runtime` override, GPU delegate, `navigation-compose`)
- [x] Switch to `foregroundServiceType="microphone"`, add mic `uses-feature`, predictive back opt-in, dark launch theme, backup exclusions, and `AudioProfile` R8 rule

---

## 📝 Dynamic Change Chronology & Deep Dive

### 🔄 Update 2026-12-23 — Real WebRTC VAD Dependency & Kotlin 2.2.0 Alignment
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Deleted**:
  - [`settings.gradle.kts`](file:///d:/Projects/Pausify/settings.gradle.kts): Added JitPack repository for `android-vad`.
  - [`gradle/libs.versions.toml`](file:///d:/Projects/Pausify/gradle/libs.versions.toml): Added `android-vad-webrtc = "2.0.10"` and aligned `kotlin = "2.2.0"` to match library metadata.
  - [`app/build.gradle.kts`](file:///d:/Projects/Pausify/app/build.gradle.kts): Added `libs.android.vad.webrtc`; removed `externalNativeBuild` and `ndkVersion`.
  - [`proguard-rules.pro`](file:///d:/Projects/Pausify/app/proguard-rules.pro): Added keep rule for `com.konovalov.vad.webrtc.**`.
  - Deleted unused `app/src/main/cpp/` energy stub.
- **What Changed**: Replaced stub NDK build with real native Google WebRTC GMM VAD (`libvad_jni.so`).
- **Impact on Upstream/Downstream Subsystems**: Faster builds (no CMake/NDK required); `WebRtcVadWrapper` runs native GMM VAD on device.

### 🔄 Update 2026-12-23 — Module 1 Audit Fixes (Build, Config & Manifest)
- **Status Transition**: `🟢 Completed` -> `🟢 Completed`
- **Files Modified / Added**:
  - [`gradle.properties`](file:///d:/Projects/Pausify/gradle.properties): Removed hardcoded Windows `org.gradle.java.home`.
  - [`.gitignore`](file:///d:/Projects/Pausify/.gitignore): Added `.idea/`, `.kotlin/`, `*.log`, `**/build/`, `**/.cxx/`.
  - [`app/build.gradle.kts`](file:///d:/Projects/Pausify/app/build.gradle.kts): Switched TFLite deps to catalog aliases, removed unused deps (`compose-runtime`, GPU delegate, `navigation-compose`), set `useLegacyPackaging = false`, enabled `buildConfig = true`, enabled `isMinifyEnabled = true` and `isShrinkResources = true` for `release`.
  - [`gradle/libs.versions.toml`](file:///d:/Projects/Pausify/gradle/libs.versions.toml): Aligned `tensorflowLiteSupport = "0.4.4"` and removed unused entries.
  - [`AndroidManifest.xml`](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml): Removed `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, changed FGS type to `microphone`, added `uses-feature` mic and `android:enableOnBackInvokedCallback="true"`, removed duplicate label/stale comment.
  - [`backup_rules.xml`](file:///d:/Projects/Pausify/app/src/main/res/xml/backup_rules.xml) & [`data_extraction_rules.xml`](file:///d:/Projects/Pausify/app/src/main/res/xml/data_extraction_rules.xml): Excluded `voice_pause_prefs.xml` from backup and transfer.
  - [`themes.xml`](file:///d:/Projects/Pausify/app/src/main/res/values/themes.xml): Switched parent theme to `android:Theme.Material.NoActionBar` with black `windowBackground`.
  - [`proguard-rules.pro`](file:///d:/Projects/Pausify/app/proguard-rules.pro): Preserved `AudioProfile` enum names for `valueOf`.
- **What Changed**: Applied all safe, verified Module 1 fixes documented in [`docs/01-build-config-manifest.md`](file:///d:/Projects/Pausify/docs/01-build-config-manifest.md).
- **Technical Deep-Dive & Pedagogical Rationale**:
  - Removing `mediaPlayback` prevents Play Store rejection since Pausify only requests transient audio focus.
  - Excluding `voice_pause_prefs.xml` prevents leaking voiceprint embeddings and restoring stale `service_running = true` state.
  - `useLegacyPackaging = false` prepares uncompressed `.so` mmap loading for smaller installs and faster startup.
- **Impact on Upstream/Downstream Subsystems**: `BuildConfig` is now available for UI version display; `navigation-compose` removal aligns with Module 2's simplified `AppOverlay` enum.

### 🔄 Update 2026-10-27 — Initial Phase Documentation
- **Status Transition**: `⚪ Planned` -> `🟢 Completed`
- **Files Modified / Added**: All foundation files listed in registry
- **What Changed**: Phase 0 documents the existing foundation. Project was already set up with full Gradle config, NDK integration, and all dependencies.
- **Technical Deep-Dive & Pedagogical Rationale**:
  - `compileSdk = 35` / `targetSdk = 35` targets latest Android API for modern audio APIs
  - `minSdk = 26` chosen for AudioRecord reliability and foreground service support (API 26+)
  - NDK 29 with C++17 enables modern native code for WebRTC VAD JNI bridge
  - LiteRT modules excluded to avoid classpath conflicts with the standalone TFLite task-audio library
  - ONNX and TFLite assets kept uncompressed (`noCompress`) for memory-mapped loading — avoids decompression overhead at inference time
- **Impact on Upstream/Downstream Subsystems**: All subsequent phases depend on this foundation being stable.

---

## 🧪 Verification & Runnable Proof

```bash
# Verified 2026-12-23 (with real WebRTC VAD + Kotlin 2.2.0)
JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon
# Result: BUILD SUCCESSFUL in 1m 54s (44 actionable tasks, APK: 142.98 MB, 15/15 unit tests passed)
```
