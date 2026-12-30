# Drishti for Android

**See any file, instantly — now on Android, powered by [Blood](https://github.com/anomalyco/blood).**

**Status and handoff:** see [STATUS.md](STATUS.md).

Drishti Android embeds the full **Wave 1–13** Blood universal file-viewer engine (`libdrishti_core.so`, rebased on `drishti_viewer` v0.11.2 and compiled with Blood `0.0.25` for `aarch64-unknown-linux-android28` / `arm64-v8a`) behind a thin C JNI bridge (`libdrishti_jni.so`) and a studio-dark Kotlin + Jetpack Compose UI.

## Sideload APK (Android 9+ / arm64-v8a)

- **Download:** [`drishti-v0.2.0-arm64.apk`](https://github.com/n4labsai/drishti_android/raw/v0.2.0/dist/drishti-v0.2.0-arm64.apk) (5.7 MB, R8-minified, v2-signed)
- **SHA-256:** `486bba88027c8d1fa0acfae2b0d2fd3a5b28b093b2fabf5632779d56605554b1`
- Install directly on an Android 9+ (`arm64-v8a`) device (upgrades cleanly over v0.1.0 / v0.1.1) or via `adb install -r dist/drishti-v0.2.0-arm64.apk`.

## What's New in v0.2.0 (Wave 5–13 Rebase)

- **Rebased `blood_core/` onto `drishti_viewer` v0.11.2 (Waves 1–13, 60+ formats):**
  - **Wave 5 (Config & Databases):** INI (`.ini`/`.cfg`/`.conf`/`.editorconfig`), SQLite 3 (`.sqlite`/`.sqlite3`/`.db`) with interactive `All | table1 | table2…` pill tabs.
  - **Wave 6 (Columnar & Serialization):** Apache Parquet, Apache Arrow IPC / Feather, Apache Avro.
  - **Waves 7–9 (Audio & Video):** WAV, MP3, FLAC, OGG/Vorbis, Opus, M4A, AAC, MP4, MOV, MKV, WebM, AVI — pure-Blood metadata, track tables, and WAV/FLAC waveforms paired with a native Android **`MediaPlayerPane`** (play/pause/seek, embedded audio cover art, and hardware-accelerated video storyboard thumbnails via `MediaMetadataRetriever` — zero `ffmpeg` required).
  - **Waves 10–11 (Archives & Compression):** TAR, GZIP (`.tar.gz`/`.tgz`), Zstandard (`.tar.zst`/`.tzst`), XZ (`.tar.xz`/`.txz`), Bzip2 (`.tar.bz2`/`.tbz2`), 7-Zip, RAR — interactive entry browsing & member inspection for ZIP, TAR, and compressed tarballs.
  - **Wave 12 (Expanded Images & Vector):** BMP, TIFF (including BigTIFF, PackBits, Deflate, and fixed TIFF 6.0 LZW), ICO/CUR, SVG (sandboxed pure-Blood rasterizer — `<script>` never executed), WebP, AVIF, and HEIC with a **`Preview | Details`** pill toggle and native Android `ImageDecoder` (API 28+) fallback for AVIF/HEIC/animated WebP.
  - **Wave 13 (Fonts, Binaries, Mail, Calendar):** TrueType/OpenType/WOFF/TTC fonts (**`Specimen | Metadata`** toggle with pure-Blood glyph rasterization), ELF binaries, hex dump (`HEX`), iCalendar (`.ics`), RFC 5322 email (`.eml`), and interactive **MBOX** mailbox browsing (tap any message to read as `.eml`, press Back to return).
- **Compile-time sandboxed FFI:** Android Blood entry points run under Blood's in-memory `std.sys.MemFs` effect handler (zero host filesystem or subprocess access), with zero `INTERNET` permission in `AndroidManifest.xml`.
- **53 built-in sample files** bundled in the drawer covering Waves 1–13 (`280 KiB` total).

## Architecture

```text
Android Intent (ACTION_VIEW / ACTION_SEND) or SAF Picker (File / Folder)
                           │
                           ▼
        Jetpack Compose UI (Studio-Dark Material 3)
        ├─ Collapsible Sidebar Drawer (SAF Folder Tree / 53 Samples / Recents)
        ├─ Top Toolbar + Part/Table/HTML/Preview-Details Pills + Search
        ├─ Styled Document/Table/Code/Archive/MBOX Viewer
        ├─ Pinch-Zoom Image/SVG/Font Viewer (+ Android ImageDecoder fallback)
        ├─ Native Audio/Video Player + Cover Art / Storyboard (MediaPlayer + MediaMetadataRetriever)
        └─ Live Telemetry HUD (Blood parse+render ms · Process RSS)
                           │
                DRSH v1 Little-Endian Binary Envelope / RGBA8888
                           │
                           ▼
        C JNI Bridge (app/src/main/cpp/drishti_jni.c)
        └─ blood_thread_enter/leave + trap checking + /proc/self/statm RSS
                           │
                           ▼
        Blood Native Engine (blood_core/ -> libdrishti_core.so, arm64-v8a, MemFs sandbox)
        ├─ Detection (magic bytes, ISO BMFF brand sniff, EBML/Ogg/ZIP/TAR sniff, ext)
        ├─ Waves 1–4: Text/Code, MD, CSV/TSV, JSON, XLSX, PNG/JPEG/GIF/WebP, ZIP,
        │             PDF, DOCX, PPTX, RTF, ODT/ODS/ODP, EPUB, YAML, TOML, XML
        ├─ Waves 5–6: INI, SQLite, Parquet, Arrow/Feather, Avro
        ├─ Waves 7–9: WAV, MP3, FLAC, OGG/Opus, M4A, AAC, MP4, MOV, MKV/WebM, AVI
        ├─ Waves 10–11: TAR, GZIP, Zstd, 7z, RAR, XZ, Bzip2
        └─ Waves 12–13: SVG, BMP, TIFF (LZW/Deflate/PackBits), ICO, AVIF, HEIC,
                        TTF/OTF/TTC/WOFF, ELF, Hex, ICS, EML, MBOX
```

## Building from Source

### Prerequisites
- Blood `0.0.25` (`export PATH="$HOME/.blood/bin:$PATH"`)
- Android SDK (API 35), Android NDK `28.2.13676358`, CMake `3.22.1`, JDK 17+, Gradle `8.8`

### 1. Test, lint & cross-compile the Blood core (`arm64-v8a`)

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

### 2. Run JVM unit tests & build Android APKs

```sh
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

Output APKs:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Signed release: `app/build/outputs/apk/release/app-release.apk` (`arm64-v8a`, Android 9+ / API 28+).
