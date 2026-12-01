# Privacy Policy — GPS Camera

**Effective date:** December 1, 2026

GPS Camera is built with privacy as a core invariant. The application operates completely offline on your device.

## 1. Data Collection

GPS Camera **does not collect, transmit, sell, or share** any personal data, usage analytics, crash diagnostics, advertising identifiers, or location history.

- No user accounts or registration.
- No remote servers or cloud uploads.
- No `INTERNET` permission in the Android manifest.

## 2. Permissions Used

- **Camera (`CAMERA`):** Used strictly to display the live viewfinder preview and capture photographs when you tap the shutter button.
- **Location (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`):** Used strictly in the foreground while the camera screen is open to display accuracy, embed optional GPS EXIF metadata, and render optional watermark coordinates. Location listeners stop immediately when you open Settings, background the app, or close it.
- **Legacy Storage (`WRITE_EXTERNAL_STORAGE`, Android 8–9 only):** Used on API 26–28 solely to save captured photographs into `Pictures/GPS Camera/` via `MediaStore`. Not requested on Android 10+.

## 3. Photo Metadata & Sharing Warning

When **Embed GPS EXIF in saved photos** is enabled, saved JPEG files contain standard EXIF headers (latitude, longitude, altitude, UTC GPS timestamp, and local capture timestamp).

> **Important:** Any recipient of a photo you share can read embedded EXIF GPS metadata. By default, **Remove GPS metadata before sharing** is enabled so shared copies created through the in-app Share action have all GPS EXIF tags stripped before leaving your device.

## 4. Local Storage & Cleanup

- Captured photographs are saved locally in `Pictures/GPS Camera/` via Android `MediaStore`.
- Preferences are stored locally in `DataStore` (`gps_camera_prefs`) with cloud backup and device-transfer extraction disabled.
- Temporary capture and share scratch files are stored in private app cache (`cacheDir`) and deleted automatically after processing or via **Settings → Clear temporary cache**.
