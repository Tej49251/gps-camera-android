# GPS Camera

A lightweight, fast, offline-first, privacy-focused GPS camera application for Android — built 100% in Kotlin with Jetpack Compose, Material 3, CameraX, native Android `LocationManager`, AndroidX `ExifInterface`, and `MediaStore`.

Repository: https://github.com/Tej49251/gps-camera-android  
License: [Apache License 2.0](LICENSE)

---

## Core Principles

- **Offline-first & private:** Zero `INTERNET` permission, zero ads, zero analytics, zero tracking, zero cloud uploads, and zero background services.
- **Native GPS accuracy:** Uses Android `LocationManager` (`GPS_PROVIDER` + coarse/fallback provider when needed), detects stale coordinates (> 60s), displays signal accuracy bands (`0–10 m` Excellent, `10–25 m` Good, `25–50 m` Fair, `> 50 m` Weak), and stops all location listeners when leaving the camera or backgrounding the app.
- **Real EXIF metadata & privacy-safe sharing:** Embeds standard GPS EXIF tags via AndroidX `ExifInterface` (`TAG_GPS_LATITUDE`, `TAG_GPS_LONGITUDE`, `TAG_GPS_ALTITUDE`, UTC date/time, `TAG_DATETIME_ORIGINAL`, `TAG_GPS_PROCESSING_METHOD`, `TAG_GPS_H_POSITIONING_ERROR`) and offers one-tap GPS metadata stripping before sharing.
- **Minimal watermark:** Clean, compact overlay with configurable visibility (coordinates, timestamp, accuracy, altitude, location label), bottom-left/right placement, text size, and an option to also save the unwatermarked original (`_ORIG`).
- **System Gallery integration:** Saves directly to `Pictures/GPS Camera/` via `MediaStore` and opens captures in the phone's existing Gallery/Photos viewer—no duplicated in-app gallery database.
- **Lightweight footprint:** **2.13 MB** universal release APK (R8 + resource shrinking), **4.64 MB** unsplit AAB, and **100% Kotlin** source code.

---

## Permissions

GPS Camera declares only the minimum permissions required to operate:

| Permission | Purpose | Scope |
|---|---|---|
| `CAMERA` | Live viewfinder preview and JPEG capture | Active only while Camera screen is visible |
| `ACCESS_FINE_LOCATION` | Satellite GPS coordinates, altitude, and accuracy | Foreground-only (`ON_START` to `ON_STOP`) |
| `ACCESS_COARSE_LOCATION` | Approximate fallback when user grants coarse-only access | Foreground-only (`ON_START` to `ON_STOP`) |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) | Legacy `MediaStore` write into `Pictures/GPS Camera/` on Android 8–9 | Never requested on Android 10+ |

No `INTERNET`, `ACCESS_BACKGROUND_LOCATION`, `RECORD_AUDIO`, or contacts permissions are declared.

---

## Tech Stack

- **Language:** Kotlin only (`2.4.21` Compose compiler plugin, built-in AGP `9.5.2` Kotlin)
- **UI:** Jetpack Compose + Material 3 (`compose-bom:2026.09.00`)
- **Camera:** CameraX `1.7.0` (`Preview` + `ImageCapture` only; no `ImageAnalysis`)
- **GPS:** Native `android.location.LocationManager`
- **Metadata:** `androidx.exifinterface:exifinterface:1.4.2`
- **Storage:** Android `MediaStore` + `FileProvider` (scoped share cache)
- **Preferences:** `androidx.datastore:datastore-preferences:1.3.0`
- **Build:** Gradle `9.6.0` Kotlin DSL, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`

---

## Building from Source

### Prerequisites

- Android Studio (`2026.2.2` or newer) with its bundled JBR (JDK 17+ / JBR 25)
- Android SDK Platform `37` (`android-37.0`) and Build Tools `36.0.0`

### Local Configuration

Create `local.properties` at the repository root (gitignored) pointing to your Android SDK:

```properties
sdk.dir=C\:\\Users\\<user>\\AppData\\Local\\Android\\Sdk
```

### Gradle Commands

```bash
# Run JVM unit tests (23 tests)
./gradlew testDebugUnitTest

# Run Android Lint
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug

# Build R8-shrunk release APK and AAB
./gradlew assembleRelease bundleRelease

# Run on-device instrumented tests (requires connected device or emulator)
./gradlew connectedDebugAndroidTest
```

On Windows PowerShell using Android Studio's bundled JBR:

```powershell
$env:JAVA_HOME = "A:\AS\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
```

---

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Privacy Policy](docs/PRIVACY.md)
- [Security Policy](SECURITY.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Screenshots](docs/screenshots/README.md)

---

## License

```text
Copyright 2026 Tej49251 and GPS Camera Contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0
```
