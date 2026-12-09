# NB Downloader – All in One

**Project Owner & Creator:** Nilesh Baria  
**Package Name:** `com.nb.downloader`  
**Minimum SDK:** 24 (Android 7.0) • **Target / Compile SDK:** 36 (Android 16)

NB Downloader is a native Android video downloader and local media player built with **Kotlin**, **Jetpack Compose**, **Material 3**, **AndroidX Media3 ExoPlayer**, **WorkManager**, **Room**, and **Android Scoped Storage MediaStore**.

---

## Key Features

- **Futuristic Obsidian & Neon Cyan UI**: Pure black canvas, glowing neon cyan accents, original NB crown + download arrow emblem, bundled Orbitron / Space Grotesk / JetBrains Mono typography, and responsive adaptive layouts (`NavigationBar` on phones, `NavigationRail` on tablets/foldables).
- **Modular Link Processor (`VideoLinkDetector`)**:
  - Real OkHttp `HEAD` / `Range GET` inspection for public direct video URLs (`MP4`, `WebM`, `MKV`, `MOV`).
  - Authorized unencrypted HLS (`.m3u8`) master and media playlist parsing with bandwidth-based file size estimation.
  - Android Share Intent (`ACTION_SEND`) integration to catch links shared from browsers.
  - Honest unsupported/protected-source messaging — never fakes downloads or bypasses DRM, encryption, paywalls, or platform protections.
- **Dynamic Quality Selector**: Displays only the qualities actually provided by the authorized source (`360p`, `480p`, `720p`, `1080p`, `1440p`, `2160p`, `Original`, `Auto`) with estimated file sizes when available.
- **WorkManager Download Engine (`DownloadManager` + `DownloadWorker`)**:
  - Reliable background downloads with Android 14+ `dataSync` foreground service notifications.
  - Real-time progress percentage, live speed (`KB/s` / `MB/s`), multi-download queue, cancel, and automatic retry recovery.
  - HTTP `Range` pause & resume enabled only when the source server advertises `Accept-Ranges: bytes`.
  - Saves completed videos directly to **`Movies/NB Downloader`** via Android Scoped Storage `MediaStore`.
- **Media3 ExoPlayer Video Player (`VideoPlayerScreen`)**:
  - Play/Pause, ±10s seek (buttons & double-tap), interactive scrubber, fullscreen landscape rotation, and Picture-in-Picture (PiP) where supported.
  - Playback speed selector (`0.5x` – `2.0x`), embedded/HLS subtitle track picker, swipe & slider Brightness and Volume controls.
  - Persistent Resume Watching timestamps in Room + Previous / Next video navigation across your local library.
  - Zero-permission Android Photo Picker import to play any local device video.
- **Privacy & Storage First**: Local-only Room database and MediaStore storage, zero video uploads, zero tracking, zero stored third-party passwords, and no API keys embedded in source code or APK.

---

## Project Structure

```text
.
├── .github/workflows/build-apk.yml
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/nb/downloader/
│       │   ├── MainActivity.kt
│       │   ├── NBDownloaderApp.kt
│       │   ├── data/
│       │   │   ├── DownloadRepository.kt
│       │   │   └── local/
│       │   │       ├── NBDatabase.kt
│       │   │       └── SettingsStore.kt
│       │   ├── download/
│       │   │   ├── DownloadManager.kt
│       │   │   └── DownloadWorker.kt
│       │   ├── network/
│       │   │   └── VideoLinkDetector.kt
│       │   ├── storage/
│       │   │   └── StorageManager.kt
│       │   └── ui/
│       │       ├── components/NBComponents.kt
│       │       ├── navigation/Navigation.kt
│       │       ├── screens/
│       │       │   ├── HomeScreen.kt
│       │       │   ├── DownloadScreen.kt
│       │       │   ├── MyVideosScreen.kt
│       │       │   ├── VideoPlayerScreen.kt
│       │       │   └── SettingsScreen.kt
│       │       ├── theme/
│       │       │   ├── Colors.kt
│       │       │   ├── Theme.kt
│       │       │   └── Type.kt
│       │       └── viewmodel/MainViewModel.kt
│       └── res/
│           ├── drawable/
│           ├── font/
│           ├── mipmap-*/
│           └── values/
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
└── README.md
```

---

## Building the APK

### Local Build
```bash
./gradlew :app:assembleDebug
```
The output APK is generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Automated Cloud Build (GitHub Actions)
Push this repository to GitHub or trigger **Actions → Build NB Downloader Debug APK → Run workflow**. The workflow installs JDK 17 and Android SDK 36, compiles the APK, and uploads `app/build/outputs/apk/debug/app-debug.apk` as a downloadable GitHub artifact.

---

## License & Credit
Created for **Nilesh Baria**. Intended strictly for downloading and playing authorized, non-DRM media content that you have permission to save locally.
