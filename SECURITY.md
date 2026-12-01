# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in GPS Camera (for example, unintended metadata leakage, unsafe temporary file exposure, or exported component issues), please do not open a public issue with exploit details.

Instead, report it privately through GitHub Security Advisories on:
https://github.com/Tej49251/gps-camera-android/security/advisories

## Security & Privacy Architecture

- **No network surface:** The app does not declare `android.permission.INTERNET` and makes zero network requests.
- **Non-exported components:** Only `MainActivity` is exported as the launcher entry point. `FileProvider` is configured with `android:exported="false"` and scoped strictly to `cache/share/`.
- **Backup disabled:** `android:allowBackup="false"`, `data_extraction_rules.xml`, and `backup_rules.xml` exclude app preferences and temporary files from cloud backups and device-to-device transfers.
- **No sensitive logging:** Production builds strip debug logs via R8, and precise coordinates are never written to system logs.
- **EXIF recipient awareness:** GPS metadata embedded in saved JPEGs is readable by recipients when shared. GPS Camera enables GPS metadata stripping before sharing by default and displays an explicit confirmation notice if stripping is disabled.
