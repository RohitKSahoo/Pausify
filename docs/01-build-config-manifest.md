# Module 1 Audit — Build, Configuration & Manifest

> **Scope**: Project setup, Gradle build scripts, version catalog, `gradle.properties`, Git tracking/ignores, `AndroidManifest.xml`, ProGuard/R8 rules, backup rules, and base window theme.
> **Files Audited**:
> - [settings.gradle.kts](file:///d:/Projects/Pausify/settings.gradle.kts)
> - [build.gradle.kts](file:///d:/Projects/Pausify/build.gradle.kts)
> - [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts)
> - [gradle/libs.versions.toml](file:///d:/Projects/Pausify/gradle/libs.versions.toml)
> - [gradle.properties](file:///d:/Projects/Pausify/gradle.properties)
> - [gradle/wrapper/gradle-wrapper.properties](file:///d:/Projects/Pausify/gradle/wrapper/gradle-wrapper.properties)
> - [.gitignore](file:///d:/Projects/Pausify/.gitignore) & [app/.gitignore](file:///d:/Projects/Pausify/app/.gitignore)
> - [app/src/main/AndroidManifest.xml](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml)
> - [app/proguard-rules.pro](file:///d:/Projects/Pausify/app/proguard-rules.pro)
> - [app/src/main/res/xml/backup_rules.xml](file:///d:/Projects/Pausify/app/src/main/res/xml/backup_rules.xml) & [data_extraction_rules.xml](file:///d:/Projects/Pausify/app/src/main/res/xml/data_extraction_rules.xml)
> - [app/src/main/res/values/themes.xml](file:///d:/Projects/Pausify/app/src/main/res/values/themes.xml)

---

## Summary Table

| Severity | Count | Key Themes |
| --- | --- | --- |
| **Critical / Blocker** | 4 | Hardcoded JDK path, untracked `speaker.onnx` model, invalid/risky `mediaPlayback` FGS type, release build not minified/signed |
| **High** | 6 | 16 KB page-size / legacy native packaging risk, 4-ABI bloat + unused native stub build, version catalog mismatch & unused deps, biometric voiceprint auto-backup leak, missing `uses-feature` mic declaration, R8 enum stripping risk (`AudioProfile.valueOf`) |
| **Medium** | 5 | Light window theme flash + API 35 edge-to-edge, hardcoded `ndkVersion`, stale IDE/log/duplicate files tracked in Git, placeholder manifest comments & missing predictive back opt-in, no `BuildConfig`/version sync |
| **Low** | 3 | Missing `org.gradle.parallel=true` / lint config, over-broad ProGuard rules, inconsistent Gradle naming (`VoicePause` vs `Pausify`) |

---

## Detailed Findings & Industry-Level Solutions

### 1.1 Hardcoded Machine-Specific JDK Path
- **Severity**: Critical
- **Location**: [gradle.properties](file:///d:/Projects/Pausify/gradle.properties#L25)
- **Problem**: `org.gradle.java.home=C:\\Program Files\\Android\\Android Studio\\jbr` hardcodes a Windows-only Android Studio path. Any clone on macOS, Linux, GitHub Actions CI, or a Windows machine with a custom install directory immediately fails to run Gradle.
- **Failed Edge Cases**:
  - CI/CD runners fail at Gradle bootstrap.
  - Contributors using JDK 17/21 installed elsewhere or Android Studio Toolbox paths cannot build.
- **Industry-Level Solution**:
  - Remove `org.gradle.java.home` from tracked `gradle.properties`.
  - Use **Gradle Java Toolchains** (`jvmToolchain(17)` or `11`) in `build.gradle.kts` / `app/build.gradle.kts` so Gradle resolves a compatible JDK portably, or let developers set `JAVA_HOME` / Android Studio Gradle JDK locally.

---

### 1.2 `speaker.onnx` Model Asset Is Untracked in Git
- **Severity**: Critical
- **Location**: `app/src/main/assets/speaker.onnx` (20.99 MB, `??` untracked in `git status`)
- **Problem**: `yamnet.tflite` (3.94 MB) is committed, while `speaker.onnx` (20.99 MB) is untracked. A fresh clone compiles cleanly with **no build error**, then fails silently at runtime when `SpeakerVerifier.initialize()` throws `FileNotFoundException` on `context.assets.open("speaker.onnx")`.
- **Failed Edge Cases**:
  - Fresh clones / CI builds ship a broken Speaker Verification & Enrollment feature.
  - Publishing the repo publicly without the model or download instructions leaves users unable to run Plan 2.
- **Industry-Level Solution**:
  - Either track `speaker.onnx` via **Git LFS** (recommended for binaries >10 MB; avoid raw Git blobs bloating repo history), **or** download it on-demand into app files dir with SHA-256 verification, **or** provide a documented Gradle verification task / fetch script that fails the build if the expected model file or checksum is missing.
  - Note the APK size impact: 20.99 MB + 3.94 MB ≈ 25 MB of models alone. Consider shipping an INT8-quantized model or Android **Play Asset Delivery** (on-demand install-time/fast-follow pack) before Play Store publishing.

---

### 1.3 Unjustified `FOREGROUND_SERVICE_MEDIA_PLAYBACK` Declaration
- **Severity**: Critical (Play Store Rejection Risk)
- **Location**: [AndroidManifest.xml](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml#L8) & [AndroidManifest.xml](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml#L36-L39)
- **Problem**: `VoiceMonitorService` declares `android:foregroundServiceType="mediaPlayback|microphone"` and requests `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Pausify **does not play media** — it only requests transient audio focus to pause other apps' playback.
- **Failed Edge Cases**:
  - **Google Play policy rejection** on API 34+ (`targetSdk = 35`): Play Console requires video proof justifying every declared foreground service type.
  - Confusing system FGS task manager categorization and stricter OS scrutiny.
- **Industry-Level Solution**:
  - Remove `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permission and change `VoiceMonitorService` to `android:foregroundServiceType="microphone"` only.
  - When requesting microphone FGS on Android 14+, ensure `RECORD_AUDIO` is granted and the app is in an eligible foreground state before calling `startForeground(...)`, and catch `ForegroundServiceStartNotAllowedException` / `SecurityException`.

---

### 1.4 Release Build Has No Minification, Shrinking, or Signing Config
- **Severity**: Critical (Pre-Publish)
- **Location**: [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L32-L37)
- **Problem**: `buildTypes.release` has `isMinifyEnabled = false`, no `isShrinkResources = true`, and no `signingConfigs` block.
- **Failed Edge Cases**:
  - Release APKs/AABs ship unoptimized bytecode, unused resources, and debug symbols/dead classes, making the binary needlessly huge.
  - Cannot produce a reproducible signed release build cleanly from Gradle / CI.
  - Hidden R8 crashes (see Finding 1.10) remain undiscovered until minification is turned on.
- **Industry-Level Solution**:
  - Enable `isMinifyEnabled = true` and `isShrinkResources = true` in `release`, using `proguard-android-optimize.txt` + tightened `proguard-rules.pro`.
  - Load release keystore credentials from environment variables or an untracked `keystore.properties` file in `signingConfigs.create("release")`.
  - Always verify a real release APK/AAB on device before publishing.

---

### 1.5 Native Packaging (`useLegacyPackaging = true`) & 16 KB Page-Size Compliance
- **Severity**: High
- **Location**: [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L63-L67), [gradle/libs.versions.toml](file:///d:/Projects/Pausify/gradle/libs.versions.toml#L16)
- **Problem**:
  - `jniLibs.useLegacyPackaging = true` forces extraction of `.so` files onto disk during install instead of memory-mapping uncompressed aligned `.so` files from the APK.
  - `onnxruntime-android` is pinned to `1.17.0` and TFLite Task Audio to `0.4.4`. Older prebuilt native `.so` libraries may fail Android 15's **16 KB ELF page-size alignment** requirement (enforced for Google Play updates targeting API 35+).
- **Failed Edge Cases**:
  - App crashes on launch or fails installation on 16 KB page-size Android 15+ devices / emulators.
  - Higher installed storage footprint and slower install/update times due to extracted `.so` copies.
  - Google Play upload rejection for non-16 KB-aligned native libs.
- **Industry-Level Solution**:
  - Switch to `useLegacyPackaging = false` (default modern AGP behavior) and build as an **Android App Bundle (`.aab`)**.
  - Upgrade `onnxruntime-android` to a 16 KB-aligned release (1.20+) and verify **every** `.so` (including TFLite & `c++_shared`) using Android Studio's APK Analyzer or `zipalign -c -P 16 -v 4` / `readelf -l`.
  - Migrate away from deprecated `tensorflow-lite-task-audio:0.4.4` to **LiteRT** (or a 16 KB-aligned MediaPipe / TFLite release) if TFLite `.so` binaries fail alignment checks.

---

### 1.6 4-ABI Build Bloat + Compiling an Unused Native C++ Stub
- **Severity**: High
- **Location**: [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L20-L29), [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L51-L56)
- **Problem**:
  - `abiFilters` includes all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), bundling 4× copies of ONNX Runtime, TensorFlow Lite, `libc++_shared.so`, and `libwebrtc_audio_preprocessing.so`.
  - `externalNativeBuild` compiles `src/main/cpp/webrtc_vad_wrapper.cpp` (a pure energy-based stub) even though `WebRtcVadWrapper.kt` never loads `webrtc_audio_preprocessing` or calls any JNI method.
- **Failed Edge Cases**:
  - Massive universal APK download size (tens of extra MBs of dead native libraries).
  - Unnecessarily slow clean builds and requires NDK `29.0.14206865` + CMake `3.22.1` on every developer/CI machine for code that is never executed.
- **Industry-Level Solution**:
  - Decide explicitly: **either** integrate the real `libwebrtc_vad` C source and wire JNI from Kotlin, **or** remove `externalNativeBuild`, `src/main/cpp/`, and `ndkVersion` completely until needed.
  - Distribute via **AAB** so Google Play delivers only the user's ABI. For direct APK sideloading/testing, configure `splits { abi { ... } }` (e.g., `arm64-v8a` and `armeabi-v7a`) or restrict `x86`/`x86_64` to `debug` builds only.

---

### 1.7 Dependency Version Drift, Unused Dependencies & Fragile LiteRT Exclusions
- **Severity**: High
- **Location**: [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L69-L106), [gradle/libs.versions.toml](file:///d:/Projects/Pausify/gradle/libs.versions.toml#L12-L16)
- **Problem**:
  - `app/build.gradle.kts` hardcodes `org.tensorflow:tensorflow-lite-support:0.4.4` instead of using `libs.tflite.support` (which declares `0.5.0` in `libs.versions.toml`).
  - `tensorflow-lite-gpu-delegate-plugin:0.4.4` is included in dependencies but **never used** in code.
  - `navigation-compose` is included but no `NavHost` exists (see Module 2).
  - `compose-runtime` is declared explicitly alongside `platform(libs.androidx.compose.bom)`, overriding/potentially skewing the BOM-managed Compose runtime version (`1.7.3` vs BOM `2024.09.00`).
  - `configurations.all { exclude(group = "com.google.ai.edge.litert", ...) }` suppresses transitive artifacts globally rather than aligning versions.
  - `core-ktx:1.10.1`, `lifecycle-runtime-ktx:2.6.1`, `activity-compose:1.8.0` are notably older than `compileSdk = 35` / `composeBom:2024.09.00` (e.g., `activity-compose:1.8.0` predates newer edge-to-edge/predictive back fixes).
- **Failed Edge Cases**:
  - Subtle `NoSuchMethodError` / binary incompatibility at runtime from mixing BOM and pinned Compose artifacts.
  - Dead library bloat and avoidable method count / `.so` size (GPU delegate).
  - Global `exclude` hides future upgrades and breaks transitive resolution if migrating to LiteRT.
- **Industry-Level Solution**:
  - Manage **all** dependencies strictly via `gradle/libs.versions.toml` (no hardcoded coordinate strings).
  - Remove `compose-runtime` override (let `compose-bom` govern all Compose artifacts).
  - Remove unused `tensorflow-lite-gpu-delegate-plugin` (and either wire or remove `navigation-compose`).
  - Align `androidx.core:core-ktx`, `lifecycle-runtime-ktx`, and `activity-compose` to current stable versions compatible with API 35.
  - Run `./gradlew dependencies --configuration releaseRuntimeClasspath` after cleanup to verify zero version conflicts or accidental LiteRT pulls.

---

### 1.8 Auto-Backup Leaks Voiceprint Embedding & Restores Stale Service State
- **Severity**: High (Privacy + Bug)
- **Location**: [AndroidManifest.xml](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml#L14-L16), [backup_rules.xml](file:///d:/Projects/Pausify/app/src/main/res/xml/backup_rules.xml), [data_extraction_rules.xml](file:///d:/Projects/Pausify/app/src/main/res/xml/data_extraction_rules.xml)
- **Problem**: `android:allowBackup="true"` is enabled with completely empty/commented-out `backup_rules.xml` and `data_extraction_rules.xml`. Therefore Android backs up **all** of `voice_pause_prefs.xml` to Google Drive / device transfer, including:
  - `user_embedding` (biometric-adjacent speaker voiceprint vector).
  - `service_running` (transient runtime flag!).
- **Failed Edge Cases**:
  - Reinstalling the app or restoring onto a new device shows the service as `ACTIVE` in UI (`Settings.isServiceRunning == true`) when `VoiceMonitorService` is NOT running.
  - Voiceprint embeddings generated on one device's microphone acoustics may be restored onto a different device with different mic response, degrading verification accuracy and raising privacy concerns.
- **Industry-Level Solution**:
  - Define explicit `<include>` / `<exclude>` rules in **both** `backup_rules.xml` (API ≤30) and `data_extraction_rules.xml` (API 31+) — or set `android:allowBackup="false"` if cloud backup isn't needed.
  - If keeping backup for user preferences, exclude `user_embedding` and `service_running` (better: store `service_running` only in-memory or in a separate non-backed-up `SharedPreferences` file, and store biometric/embedding data in `noBackupFilesDir`).

---

### 1.9 Missing Microphone Hardware Feature Declaration
- **Severity**: High (Distribution / Device Compatibility)
- **Location**: [AndroidManifest.xml](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml)
- **Problem**: Requesting `RECORD_AUDIO` implicitly implies `<uses-feature android:name="android.hardware.microphone" android:required="true" />` on some stores, but declaring it explicitly isn't present. No check for Bluetooth/headset or telephony state permissions if those features are added later.
- **Failed Edge Cases**:
  - Ambiguous hardware filtering across Play Store / alternative Android app stores (tablets, TVs, Android Auto, ChromeOS).
- **Industry-Level Solution**:
  - Explicitly add `<uses-feature android:name="android.hardware.microphone" android:required="true" />` in `AndroidManifest.xml`.

---

### 1.10 ProGuard/R8 Missing Rules for `enum.valueOf` & Over-Broad Keep Rules
- **Severity**: High (Latent Release Crash)
- **Location**: [app/proguard-rules.pro](file:///d:/Projects/Pausify/app/proguard-rules.pro#L15-L21)
- **Problem**:
  - `Settings.getSelectedProfile()` persists `AudioProfile.name` and parses it via `AudioProfile.valueOf(name!!)`. When `isMinifyEnabled = true` is enabled, R8 can rename enum fields/constants if not kept, causing every lookup to silently fall back to `AudioProfile.BUSY` (or crash if reflection is used).
  - Conversely, `-keep class ai.onnxruntime.** { *; }` and `-keep class org.tensorflow.lite.** { *; }` keep every class, method, and field unconditionally (plus blanket `-dontwarn`).
- **Failed Edge Cases**:
  - After turning on R8 for release, user's selected profile silently resets to `BUSY` on every launch/read.
  - Unused ML classes aren't stripped, reducing R8's size benefit.
- **Industry-Level Solution**:
  - Persist a stable explicit `id: String` key on `AudioProfile` (decoupled from enum identifier names) or add `-keepclassmembers enum com.rohit.voicepause.audio.AudioProfile { *; }`.
  - Use consumer ProGuard rules shipped inside ONNX Runtime / TFLite AARs first, adding only minimal `-keep` rules for JNI-referenced classes discovered during a real minified release test.

---

### 1.11 Base Window Theme Uses Light Parent + No API 35 Edge-to-Edge Configuration
- **Severity**: Medium
- **Location**: [app/src/main/res/values/themes.xml](file:///d:/Projects/Pausify/app/src/main/res/values/themes.xml#L4), [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L14)
- **Problem**: `Theme.VoicePause` extends `android:Theme.Material.Light.NoActionBar`, even though the entire app UI is pure OLED black (`#000000`). On `targetSdk = 35`, Android 15 enforces **edge-to-edge** rendering by default.
- **Failed Edge Cases**:
  - Bright white flash on cold start before Compose renders its first dark frame.
  - Dark status bar/navigation bar icons rendered on top of the black `#000000` background (invisible system bar icons on Android 15).
- **Industry-Level Solution**:
  - Change parent theme to `android:Theme.Material.NoActionBar` (dark) with `android:windowBackground` set to `@android:color/black`.
  - Add the official **AndroidX SplashScreen** library (`core-splashscreen`) for a clean dark launch screen.
  - Explicitly call `enableEdgeToEdge(...)` with dark `SystemBarStyle` in `MainActivity` (covered in Module 2).

---

### 1.12 Hardcoded `ndkVersion` & `cmake` Version
- **Severity**: Medium
- **Location**: [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L10), [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L54)
- **Problem**: `ndkVersion = "29.0.14206865"` pins an exact local patch version (NDK r29 preview/specific build), while `cmake` pins `3.22.1`.
- **Failed Edge Cases**:
  - Other contributors/CI without that exact NDK build fail sync immediately.
  - If NDK/CMake isn't needed (since native code is a stub), it adds hundreds of MBs of unnecessary setup.
- **Industry-Level Solution**:
  - Remove NDK/CMake entirely if staying Kotlin-only; otherwise pin a standard LTS NDK (e.g., r27 LTS / r28 LTS) and document it in `README.md` + CI setup.

---

### 1.13 Git Hygiene: IDE Files, Error Logs & Stray Duplicate Files Tracked
- **Severity**: Medium
- **Location**: [.gitignore](file:///d:/Projects/Pausify/.gitignore), [app/.gitignore](file:///d:/Projects/Pausify/app/.gitignore), tracked files via `git ls-files`
- **Problem**:
  - 14 `.idea/` files (including `deploymentTargetSelector.xml`, `deviceManager.xml`, `misc.xml`, `gradle.xml`, `compiler.xml`) are tracked in Git and show noisy diffs.
  - `.kotlin/errors/errors-1767901951061.log` is committed to Git.
  - Root-level stray duplicate [ui/screen/Screens.kt](file:///d:/Projects/Pausify/ui/screen/Screens.kt) sits outside `app/src/main/java/` and is tracked in Git.
  - Root `.gitignore` uses `/.cxx` pattern without trailing slash/wildcard nuance for subprojects (`.cxx` matches recursively, though `app/.cxx/` still exists locally).
- **Failed Edge Cases**:
  - Constant merge conflicts when different Android Studio versions touch `.idea/*.xml`.
  - Developers accidentally editing the stray `ui/screen/Screens.kt` instead of the real source file.
  - Compiler crash logs leaking local paths into public GitHub history.
- **Industry-Level Solution**:
  - Add `.idea/`, `.kotlin/`, `*.log`, and `**/build/` to `.gitignore`, then untrack existing ones with `git rm -r --cached .idea .kotlin`.
  - Delete stray root `ui/screen/Screens.kt`.
  - Keep only shared formatter/editor configs if desired (e.g., `.editorconfig`).

---

### 1.14 Predictive Back Opt-In & Outdated Manifest Comment
- **Severity**: Medium
- **Location**: [AndroidManifest.xml](file:///d:/Projects/Pausify/app/src/main/AndroidManifest.xml#L13-L39)
- **Problem**:
  - `android:enableOnBackInvokedCallback="true"` is not configured (important for smooth predictive back animations on Android 14/15 with `targetSdk = 35`).
  - `android:label="@string/app_name"` is duplicated on `<activity>` (already inherited from `<application>`).
  - Manifest comment still calls `VoiceMonitorService` a `(placeholder)`.
- **Industry-Level Solution**:
  - Enable `android:enableOnBackInvokedCallback="true"` once navigation uses predictive-back-compatible APIs (Compose Navigation / `PredictiveBackHandler`).
  - Clean up redundant attributes and stale comments.

---

### 1.15 No Single Source of Truth for App Version (`BuildConfig` / `versionCode`)
- **Severity**: Medium
- **Location**: [app/build.gradle.kts](file:///d:/Projects/Pausify/app/build.gradle.kts#L15-L16), `ControlsScreen.kt`, `SettingsScreen.kt`
- **Problem**: `app/build.gradle.kts` reports `versionCode = 1`, `versionName = "1.0"`, while UI screens hardcode contradictory strings (`ENGINE CONFIGURATION V2.4`, `ENGINE CONFIGURATION V2.6`, `TERMINAL BUILD // 8104`).
- **Failed Edge Cases**:
  - Users and bug reports reference fake version numbers that do not match the APK's actual version metadata.
- **Industry-Level Solution**:
  - Enable `buildFeatures { buildConfig = true }` (disabled by default in AGP 8+) and read `BuildConfig.VERSION_NAME` / `BuildConfig.VERSION_CODE` in UI and crash logs.
  - Automate `versionCode` bumps in CI (e.g., from Git tag/commit count).

---

### 1.16 Low-Severity Build & Hygiene Improvements
- **Build Speed / Quality**: `org.gradle.parallel=true` is commented out (harmless for 1 module, useful if modularized later). No Android Lint baseline, `detekt`, or `ktlint` configured, and `org.gradle.configuration-cache=true` should be verified against `externalNativeBuild` + AGP `8.13.2`.
- **ProGuard Tightening**: Revisit blanket `-dontwarn` and `keep` rules after verifying R8 output on a real device.
- **Naming Consistency**: Gradle root project is `VoicePause`, namespace/package is `com.rohit.voicepause`, and user-facing `app_name` is `Pausify`. Standardize user-facing/doc branding (keep `applicationId` stable if already installed/distributed).
- **Java Compatibility**: `sourceCompatibility` / `targetCompatibility` / `jvmTarget` are `11` while AGP 8.13 requires JDK 17 to run Gradle; upgrading compilation target to Java 17 is standard practice for modern Android projects.

---

## Fix Status (2026-12-23)

| Item | Status | Notes |
| --- | --- | --- |
| 1.1 Hardcoded JDK path | Fixed | Removed `org.gradle.java.home` from `gradle.properties` |
| 1.2 Untracked `speaker.onnx` | Deferred | Needs choice: Git LFS vs on-demand download + SHA-256 |
| 1.3 `mediaPlayback` FGS type | Fixed | Removed permission & set `foregroundServiceType="microphone"` |
| 1.4 Release minify/shrink/signing | Partially Fixed | Enabled `isMinifyEnabled = true` and `isShrinkResources = true`; release `signingConfigs` still needs keystore |
| 1.5 `useLegacyPackaging` / 16 KB page size | Partially Fixed | Set `useLegacyPackaging = false`; ORT/TFLite 16 KB ELF verification still pending |
| 1.6 4-ABI bloat / C++ stub | Deferred | Keep C++ build until Module 6 decides real `libwebrtc_vad` vs Kotlin-only |
| 1.7 Catalog drift & unused deps | Fixed | Aligned `tensorflowLiteSupport = "0.4.4"`, switched to `libs.tflite.*`, removed `compose-runtime` override, `tflite-gpu-plugin`, and `navigation-compose` |
| 1.8 Auto-backup leak | Fixed | Excluded `voice_pause_prefs.xml` in `backup_rules.xml` & `data_extraction_rules.xml` |
| 1.9 `uses-feature` microphone | Fixed | Added `<uses-feature android:name="android.hardware.microphone" android:required="true" />` |
| 1.10 ProGuard enum rule | Fixed | Added `-keepclassmembers enum com.rohit.voicepause.audio.AudioProfile { *; }` |
| 1.11 Dark window theme | Fixed | Switched `Theme.VoicePause` to `android:Theme.Material.NoActionBar` with black `windowBackground` |
| 1.12 Hardcoded `ndkVersion` | Deferred | Tied to 1.6 native build decision |
| 1.13 `.gitignore` / stray duplicate | Partially Fixed | Updated `.gitignore` and deleted stray root `ui/screen/Screens.kt` (tracked `.idea/` & `.kotlin/` still in Git index — untrack with `git rm -r --cached .idea .kotlin`) |
| 1.14 Predictive back / manifest cleanup | Fixed | Added `android:enableOnBackInvokedCallback="true"`, removed duplicate `android:label` and `(placeholder)` comment |
| 1.15 `BuildConfig` version source | Partially Fixed | Enabled `buildFeatures.buildConfig = true`; UI version strings will be wired in UI module |

**Verification**:
- `JAVA_HOME="C:\Program Files\Android\Android Studio\jbr" .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon` → `BUILD SUCCESSFUL in 2m 35s` (52 tasks, configuration cache stored).
- Release R8 build (`:app:assembleRelease`) was not yet executed.
