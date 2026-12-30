# Drishti Android status and handoff (for Antigravity)

Last updated: 2026-12-30 (SGT). Owner: N4 Labs (`@n4labsai`).

## Current state

- App version **v0.1.1** (`d279d23`, latest commit `44420a5`), with a signed arm64-v8a sideload APK in `dist/drishti-v0.1.1-arm64.apk` (4.3 MB).
- Architecture: Jetpack Compose UI, then the C JNI bridge (`app/src/main/cpp/drishti_jni.c`, using the DRSH v1 binary envelope / RGBA8888), then the Blood core `blood_core/` built as `libdrishti_core.so` for `aarch64-unknown-linux-android28`.
- `blood_core/` is a fork of the desktop viewer at **Wave 1-4** (text/code, MD, CSV/TSV, JSON, XLSX, PNG/JPEG/GIF/WebP, ZIP, PDF, DOCX, PPTX, RTF, ODT/ODS/ODP, EPUB, YAML, TOML, XML) with Android API glue in `android_api.blood`.
- v0.1.1 added a responsive MD/TXT/DOCX layout, a Back navigation stack, and an HTML Page/Source/Split view (`HtmlViewerPane.kt`, `DOC_FLAG_HTML`).

## Task for Antigravity: Android v0.2.0 with the desktop v0.11.1 core

The desktop viewer [n4labsai/drishti_viewer](https://github.com/n4labsai/drishti_viewer) is at **v0.11.1** with Waves 5-13: INI, SQLite, Parquet, Arrow, Avro, WAV, MP3, FLAC, OGG/Opus, M4A, AAC, MP4, MOV, MKV/WebM, AVI, tar, gzip, zstd, 7z, RAR, xz, bz2, SVG, BMP, TIFF, ICO, AVIF, HEIC, fonts, ELF, hex, ICS, EML and MBOX. Read its `STATUS.md` first.

1. Sync `blood_core/` from `drishti_viewer` `main`. Keep `android_api.blood` and the Android-specific fixes, drop the desktop-only GUI and FFI files (`gui_*`, `native/`), and resolve differences in `detect.blood`, `kind.blood` and `view.blood`.
2. Extend the DRSH envelope and JNI bridge for the new view kinds: tables (SQLite/Parquet/Arrow/Avro/archives/mbox/ics), metadata plus waveform (audio), metadata plus track table (video), image RGBA (BMP/TIFF/ICO/SVG raster), and hex.
3. There is no ffmpeg on Android. Previews that depend on it (waveforms for compressed audio, video thumbnails, HEIC/AVIF) should use Android `MediaMetadataRetriever` / `ImageDecoder` on the Kotlin side, or show metadata with a note. Use `MediaPlayer`/ExoPlayer for play.
4. Update intent filters and MIME types in `AndroidManifest.xml` for all the new extensions, and add format badges to the Compose UI.
5. Build:
   ```sh
   export PATH="$HOME/.blood/bin:$PATH"   # Blood 0.0.25
   cd blood_core && blood pkg fetch && blood test && blood lint && cd ..
   ./build_blood_android.sh               # needs ANDROID_NDK_HOME (NDK 28.2.13676358)
   gradle testDebugUnitTest assembleDebug # SDK 35, CMake 3.22.1, JDK 17, Gradle 8.8
   ```
6. Test on an arm64 emulator or device with each format's fixtures, then build a signed release APK (`dist/drishti-v0.2.0-arm64.apk`). Update README with the download link and SHA-256, tag `v0.2.0`, and merge to `main`.

Follow the conventions in `drishti_viewer/STATUS.md` section 4 (read-only, budgets, hostile-input guards, regression tests).
