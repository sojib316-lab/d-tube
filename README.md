<div align="center">

# ▶️ D Tube

### Browse. Download. Play. All in one Android app.

A native Android media downloader, privacy-shield browser, file manager,
and Media3 music & video player — built with Kotlin and Jetpack Compose.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/sojib316-lab/d-tube/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Build](https://img.shields.io/github/actions/workflow/status/sojib316-lab/d-tube/build-apk.yml?label=APK%20Build)](https://github.com/sojib316-lab/d-tube/actions)
[![Version](https://img.shields.io/badge/version-1.0.0-blue)](https://github.com/sojib316-lab/d-tube/releases/latest)

**[⬇️ Download the latest APK](https://github.com/sojib316-lab/d-tube/releases/latest)**

</div>

---

## ✨ Features

| Area | What it does |
| --- | --- |
| 🌐 **Browser** | Built-in web browser for finding and opening media pages |
| 🛡️ **Privacy Shields** | Blocks known ad and tracker domains, with custom blocklist support |
| ⬇️ **Downloader** | Detects downloadable media URLs and downloads in the background with WorkManager, progress notifications included |
| 🎬 **Video Player** | Media3 / ExoPlayer video playback with picture-in-picture support |
| 🎵 **Music Player** | Local music library with background playback through a Media3 session service |
| 📁 **File Manager** | Browse, open and manage downloaded and local media files |
| 📚 **Local Library** | Scans on-device audio and video into a Room database |
| ⚙️ **Settings** | Theme and app preferences stored with DataStore |

## 📱 Screens

- **Home** — quick access to your media and downloads
- **Browser** — surf the web with Shields protection
- **Downloads** — track active and finished downloads
- **Videos / Music** — your local media libraries
- **Files** — manage everything you saved
- **Shields** — see what is blocked and add your own domains
- **Settings** — tune the app to your taste

## ⬇️ Download

Grab `D-Tube.apk` from the **[latest release](https://github.com/sojib316-lab/d-tube/releases/latest)** and install it on any Android 8.0+ phone.

> The APK is a **debug build** produced automatically by GitHub Actions on every push to `main`. It installs directly for testing; it is not a Play Store signed release.

## 🛠️ Build from source

Requirements: Android Studio (or JDK 17 + Android SDK 36).

```bash
git clone https://github.com/sojib316-lab/d-tube.git
cd d-tube
./gradlew :app:assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

Run the unit tests with:

```bash
./gradlew :app:testDebugUnitTest
```

## 🧱 Tech stack

- **Kotlin** + **Jetpack Compose** + **Material 3**
- **Media3 / ExoPlayer** for music and video, with a media session service
- **Room** for the local media, download and blocklist database
- **WorkManager** for reliable background downloads
- **OkHttp** for networking and media analysis
- **DataStore** for settings, **Coil** for images
- Min SDK **26** (Android 8.0) · Target SDK **36** · Version **1.0.0**

## 🔐 Permissions

D Tube asks only for what its features need: internet and network state for browsing/downloading, notifications and foreground service for download progress and background playback, and media access to scan your local audio and video library.

## 🤝 Contributing

Issues and pull requests are welcome. If D Tube is useful to you, a ⭐ on the repo helps a lot!

---

<div align="center">

Made with ❤️ by [MD Sojib](https://github.com/sojib316-lab)

</div>
