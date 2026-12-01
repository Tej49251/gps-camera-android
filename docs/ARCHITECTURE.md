# Architecture Overview

GPS Camera uses a lightweight, feature-oriented Kotlin architecture with unidirectional `StateFlow` state management and zero dependency-injection framework overhead.

## Package Structure

```text
com.gpscamera/
├── MainActivity.kt              # Edge-to-edge host, navigation Crossfade, onTrimMemory hook
├── MainViewModel.kt             # Coordinates camera, location, EXIF, watermark, storage, DataStore
├── core/
│   ├── camera/
│   │   ├── CameraEngine.kt      # CameraX Preview + ImageCapture lifecycle & sampled thumbnails
│   │   └── CameraMath.kt        # Quality/flash mapping, zoom clamping/presets, rotation math
│   ├── common/
│   │   └── AppModels.kt         # Shared immutable enums and WatermarkConfig
│   ├── location/
│   │   ├── LocationData.kt      # LocationData snapshot and freshFix staleness guard
│   │   ├── LocationEngine.kt    # Native LocationManager (GPS + coarse/fallback, foreground-only)
│   │   └── LocationEvaluator.kt # Accuracy bands, freshness check, isBetterLocation, formatters
│   ├── metadata/
│   │   └── ExifMetadataManager.kt # AndroidX ExifInterface writer, independent reader, GPS scrubber
│   ├── storage/
│   │   └── PhotoStorage.kt      # MediaStore saver (Pictures/GPS Camera/), viewer & share intents
│   └── watermark/
│       ├── WatermarkFormatter.kt # Watermark line builder & resolution-proportional metrics
│       └── WatermarkRenderer.kt  # Single-pass upright Bitmap/Canvas watermark renderer
├── data/
│   └── preferences/
│       ├── PreferencesStore.kt          # PreferencesStore interface + InMemoryPreferencesStore
│       └── UserPreferencesRepository.kt # Process-singleton DataStore<Preferences> repository
├── design/
│   ├── components/              # Reusable Material 3 controls, GPS pill, watermark overlay
│   └── theme/                   # Dark-first Color, Type, Spacing, Theme tokens
└── feature/
    ├── camera/                  # CameraUiState & CameraScreen (scoped recomposition layers)
    └── settings/                # SettingsUiState & SettingsScreen
```

## Capture & Processing Pipeline

1. **Shutter tap:** `MainViewModel.capturePhoto` validates GPS policy (`allowCaptureWithoutGps`) and captures a raw JPEG into private `cacheDir` via CameraX `ImageCapture` (`Dispatchers.IO` executor).
2. **Immediate shutter readiness:** A `128 px` EXIF-oriented `RGB_565` thumbnail is decoded and `isCapturing` clears immediately so repeated captures remain responsive.
3. **EXIF + Watermark + MediaStore (`Dispatchers.IO`):**
   - `ExifMetadataManager` writes capture timestamps and (if `embedGpsExif` is enabled and a fresh fix exists) standard GPS EXIF tags.
   - If watermark lines are present:
     - When `saveOriginalWithoutWatermark` is enabled, the EXIF-tagged unwatermarked original is saved first as `IMG_*_ORIG.jpg`.
     - Serialized via `watermarkMutex` (preventing concurrent full-resolution bitmap allocations on 4 GB RAM devices), `WatermarkRenderer` decodes upright (`ImageDecoder` software mutable on API 28+), renders the compact translucent watermark pill, encodes once, normalizes `TAG_ORIENTATION` to `ORIENTATION_NORMAL`, copies camera tags, writes GPS EXIF, and saves `IMG_*.jpg` via `MediaStore`.
   - All temporary cache files are deleted in `finally`.

## Resource & Lifecycle Discipline

- **CameraX:** Only `Preview` and `ImageCapture` are bound; `unbind()` runs when leaving `CameraScreen`, and `ProcessCameraProvider` stops hardware when `Lifecycle` drops below `STARTED`.
- **LocationManager:** Registered on `ON_START`, unregistered on `ON_STOP` and `onDispose`; uses a one-shot staleness coroutine timer instead of periodic polling.
- **Memory:** `MainActivity.onTrimMemory` purges share cache files and releases the in-memory thumbnail preview under background memory pressure while keeping `latestPhotoUri`.
