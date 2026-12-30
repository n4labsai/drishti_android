# Drishti Android status and handoff (for Antigravity)

Last updated: 2026-12-30 (SGT). Owner: N4 Labs (`@n4labsai`).

## Current state

- App version **v0.2.0** (`versionCode = 3`, branch `v0.2.0-wave13-core`), with a v2-signed arm64-v8a sideload APK in `dist/drishti-v0.2.0-arm64.apk` (5.7 MB, SHA-256 `486bba88027c8d1fa0acfae2b0d2fd3a5b28b093b2fabf5632779d56605554b1`).
- Architecture: Jetpack Compose UI (`MediaPlayerPane`, `ImageViewerPane`, `HtmlViewerPane`, `DocumentContentView`, `SidebarDrawer`), thin C JNI bridge (`app/src/main/cpp/drishti_jni.c`, DRSH v1 binary envelope + RGBA8888), and the Wave 1–13 Blood core (`blood_core/` -> `libdrishti_core.so`, `3.62 MB`, compiled with Blood `0.0.25` for `aarch64-unknown-linux-android28`).
- `blood_core/` is synced to desktop `drishti_viewer` **v0.11.2** (**Waves 1–13**, including all peer-test hardening fixes from `drishti_viewer` PR #26: TIFF 6.0 LZW early-change decoder, O(1) `tar_list` streaming, 200 MiB zstd RSS fix, hostile fuzz guards, and sandboxed `std.sys.MemFs` effect execution on Android).

## Completed in v0.2.0

1. **Synced Wave 1–13 Blood core:** All 91 `.blood` core/viewer/test modules and 295 fixtures synced from `drishti_viewer` v0.11.2, dropping desktop-only GUI/TUI/CLI files (`main.blood`, `interactive.blood`, `nav*`, `gui.blood`, `gui_host*`, `gui_layout*`, `gui_model*`, `gui_telemetry*`, `gui_tests*`, `native/`).
2. **Extended `android_api.blood` & DRSH v1 envelope (`0.2.0-android (core 0.11.2)`):**
   - Added `DOC_FLAG_MEDIA` (`128`) for Wave 7–9 audio/video formats.
   - Added pure-Blood RGBA8888 decoding in `drishti_decode_image` for BMP, TIFF (including LZW), ICO, SVG, and TTF/OTF/WOFF fonts in addition to PNG/JPEG/GIF/WebP, while returning `-1` for AVIF/HEIC/unsupported variants so Kotlin falls back to Android's native `ImageDecoder` (API 28+).
   - Added SQLite table pill navigation (`["All", ...tables]`), interactive archive browsing & extraction for TAR / `.tar.gz` / `.tar.zst` / `.tar.xz` / `.tar.bz2`, and interactive MBOX message browsing (tap any message to inspect as `.eml`).
   - Enforced `provide { std.sys.MemFs }` inside Android FFI entry points so Blood cannot touch the host filesystem or spawn subprocesses.
   - Exposed `gui_badge` / `gui_badge_for_path` covering all 60+ formats.
3. **Upgraded Android UI & native media/image previews (zero `ffmpeg`):**
   - Added `MediaPlayerPane.kt` using `android.media.MediaPlayer` (play/pause/seek with `DisposableEffect` cleanup) and `MediaMetadataRetriever` (video storyboard thumbnails + embedded audio cover art) above Blood's parsed metadata, track tables, and WAV/FLAC waveforms.
   - Added **`Preview | Details`** (and **`Specimen | Metadata`** for fonts) pill toggles in `DrishtiApp.kt` for hybrid visual/metadata formats (BMP, TIFF, ICO, WebP, SVG, AVIF, HEIC, Font).
   - Added studio-dark badge colors in `DrishtiTheme.kt` for all Wave 5–13 formats, responsive wrap defaults for EML/ICS/INI, duplicate-safe keys in `ZipArchiveListView`, and 53 bundled sample assets covering Waves 1–13.
4. **Verified builds & tests:**
   - `blood_core`: **242/242** `blood test` passed, **0** `blood lint` findings.
   - Cross-compile: `./build_blood_android.sh` produced `app/src/main/jniLibs/arm64-v8a/libdrishti_core.so` (`3,616,424` bytes) and `app/src/main/cpp/drishti_core.h`.
   - Android Gradle: `./gradlew testDebugUnitTest assembleDebug assembleRelease` passed (all JVM unit tests + R8 minified release APK + `apksigner verify` v2 verified).

## Next / Optional Follow-Ups

- Device / arm64 emulator interactive smoke test on physical hardware across all 53 bundled samples (including real device `MediaPlayer` playback and `ImageDecoder` AVIF/HEIC hardware decode).
- Optional video playback surface (`SurfaceView`/`TextureView` toggle inside `MediaPlayerPane`) in addition to the storyboard strip + audio track playback.
- Optional Android release signing keystore (`signingConfigs.release`) if publishing to Play Store / F-Droid.
