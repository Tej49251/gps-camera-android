# Contributing to GPS Camera

Thank you for helping keep GPS Camera fast, lightweight, and privacy-respecting.

## Core Engineering Rules

1. **Kotlin only:** Do not add Java (`.java`) source files anywhere in `src/main`, `src/test`, or `src/androidTest`.
2. **Offline-first & zero tracking:** Never add `INTERNET`, analytics, ads, telemetry, remote crash reporting, or background location services.
3. **Minimal dependencies:** Do not introduce heavy third-party libraries, DI frameworks (Hilt/Dagger), ORMs (Room), networking clients (Retrofit/OkHttp), or icon packs (`material-icons-extended`) without clear justification.
4. **Low-RAM & battery conscious:**
   - Keep `ImageAnalysis` disabled unless strictly needed.
   - Never hold full-resolution `Bitmap` instances longer than a single processing pass; always recycle temporary bitmaps and delete scratch files in `finally`.
   - Stop `LocationManager` updates and unbind CameraX immediately when inactive.
5. **Never fabricate telemetry:** Never invent missing GPS coordinates, altitudes, accuracy values, or location labels, and never silently attach stale fixes.

## Development Workflow

1. Fork the repository and create a branch from `main`.
2. Make focused changes following existing package structure (`core/`, `data/`, `design/`, `feature/`).
3. Verify your changes before opening a pull request:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
   ```
4. Ensure no `.java` files, keystore files, `local.properties`, or personal test artifacts are committed.

## License

By contributing, you agree that your contributions will be licensed under the [Apache License 2.0](LICENSE).
