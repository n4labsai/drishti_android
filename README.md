# Drishti for Android

**See any file, instantly — now on Android, powered by [Blood](https://github.com/anomalyco/blood).**

**Status and handoff:** see [STATUS.md](STATUS.md).

Drishti Android embeds the full Wave 1–4 Blood universal file-viewer engine (`libdrishti_core.so`, compiled with Blood `0.0.25` for `aarch64-unknown-linux-android28` / `arm64-v8a`) behind a thin C JNI bridge (`libdrishti_jni.so`) and a studio-dark Kotlin + Jetpack Compose UI.

## Sideload APK (Android 9+ / arm64-v8a)

- **Download:** [`drishti-v0.1.1-arm64.apk`](https://github.com/n4labsai/drishti_android/raw/v0.1.1/dist/drishti-v0.1.1-arm64.apk) (4.3 MB, R8-minified, v2-signed)
- **SHA-256:** `e0dc83fc70b39c76612d8b2c242f1d131d79ca4f186f31337e0e31c33d2c3226`
- Install directly on an Android 9+ (`arm64-v8a`) device (upgrades cleanly over v0.1.0) or via `adb install -r dist/drishti-v0.1.1-arm64.apk`.

## Architecture

```text
Android Intent (ACTION_VIEW / ACTION_SEND) or SAF Picker (File / Folder)
                           │
                           ▼
        Jetpack Compose UI (Studio-Dark Material 3)
        ├─ Collapsible Sidebar Drawer (SAF Folder Tree / Built-in Samples / Recents)
        ├─ Top Toolbar + Scrollable Sheet/Page/Slide/Chapter Pill Bar + Search
        ├─ Styled Document/Table/Code/ZIP Viewer & Pinch-Zoom Image Viewer
        └─ Live Telemetry HUD (Blood parse+render ms · Process RSS)
                           │
                DRSH v1 Little-Endian Binary Envelope / RGBA8888
                           │
                           ▼
        C JNI Bridge (app/src/main/cpp/drishti_jni.c)
        └─ blood_thread_enter/leave + trap checking + /proc/self/statm RSS
                           │
                           ▼
        Blood Native Engine (blood_core/ -> libdrishti_core.so, arm64-v8a)
        ├─ Detection (magic bytes, ISO BMFF brand sniff, ODF/EPUB mimetype, ext)
        ├─ Wave 1: Text & syntax highlight, Markdown, CSV/TSV, JSON, XLSX, PNG/JPEG/GIF/WebP, ZIP
        ├─ Wave 2: PDF (FlateDecode + /ToUnicode CMaps), DOCX, PPTX
        ├─ Wave 3: RTF, ODT, ODS, ODP, EPUB
        └─ Wave 4: YAML, TOML, XML (--depth, soft parse-error fallback)
```

## Parser & Engine Improvements Included

Compared to upstream `drishti_viewer` v0.1.0, `blood_core/` includes fixes and regression tests for:
- **Stack-overflow guards** in XML (`128` levels), TOML (`64` levels), and YAML flow collections (`64` levels) — all degrade softly instead of crashing with `SIGSEGV`.
- **TOML Unicode escapes** (`\uXXXX` and `\UXXXXXXXX`) decoded to UTF-8 scalars.
- **RTF escaped braces** (`\{` / `\}`) inside skipped destinations no longer corrupt group depth or leak text.
- **ISO BMFF `ftyp` brand sniffing** distinguishes `.m4a`/`.m4b` audio and `.avif`/`.heic` images from video.
- **JSON** supports UTF-8 BOM, line budgets, and ANSI syntax highlighting without double-formatting.
- **Table cell sanitization** keeps multiline CSV/XLSX cells aligned.
- **Corrupt multi-part files** (PDF/XLSX/ODS/PPTX/ODP/EPUB) return structured error envelopes cleanly displayed in the UI.

## Building from Source

### Prerequisites
- Blood `0.0.25` (`export PATH="$HOME/.blood/bin:$PATH"`)
- Android SDK (API 35), Android NDK `28.2.13676358`, CMake `3.22.1`, JDK 17+, Gradle `8.8`

### 1. Test & cross-compile the Blood core (`arm64-v8a`)

```sh
cd blood_core
blood pkg fetch
blood test
blood lint
cd ..
./build_blood_android.sh
```

This generates:
- `app/src/main/jniLibs/arm64-v8a/libdrishti_core.so`
- `app/src/main/cpp/drishti_core.h`

### 2. Run JVM tests & build the Android Debug APK

```sh
gradle testDebugUnitTest assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk` (`arm64-v8a`, Android 9+ / API 28+).
