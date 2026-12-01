package com.gpscamera

import android.content.ActivityNotFoundException
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gpscamera.core.camera.CameraEngine
import com.gpscamera.core.camera.CameraMath
import com.gpscamera.core.camera.CaptureOutcome
import com.gpscamera.core.common.AppDestination
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkFontFamily
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
import com.gpscamera.core.location.LocationEngine
import com.gpscamera.core.location.LocationPermissionLevel
import com.gpscamera.core.location.ValidatedLocationSnapshot
import com.gpscamera.core.metadata.ExifMetadataManager
import com.gpscamera.core.storage.PhotoStorage
import com.gpscamera.core.storage.StorageSaveResult
import com.gpscamera.core.watermark.WatermarkFormatter
import com.gpscamera.core.watermark.WatermarkRenderer
import com.gpscamera.data.preferences.InMemoryPreferencesStore
import com.gpscamera.data.preferences.PreferencesStore
import com.gpscamera.data.preferences.UserPreferencesRepository
import com.gpscamera.feature.camera.CameraUiState
import com.gpscamera.feature.settings.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Immutable
data class MainUiState(
    val destination: AppDestination = AppDestination.Camera,
    val camera: CameraUiState = CameraUiState(),
    val settings: SettingsUiState = SettingsUiState(),
    val showShareExifWarning: Boolean = false,
    val transientMessage: String? = null
)

class MainViewModel(
    private val preferencesStore: PreferencesStore = InMemoryPreferencesStore()
) : ViewModel() {
    val cameraEngine: CameraEngine = CameraEngine()
    val locationEngine: LocationEngine = LocationEngine()
    private val watermarkMutex = Mutex()
    private var isObservingPreferences = false

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    override fun onCleared() {
        cameraEngine.release()
        locationEngine.release()
    }

    fun observePreferences() {
        if (isObservingPreferences) return
        isObservingPreferences = true
        viewModelScope.launch {
            preferencesStore.preferences.collect { stored ->
                cameraEngine.setFlashMode(stored.flashMode)
                _uiState.update { state ->
                    state.copy(
                        camera = state.camera.copy(flashMode = stored.flashMode),
                        settings = stored.settings
                    )
                }
            }
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(destination = AppDestination.Settings) }
    }

    fun navigateToCamera() {
        _uiState.update { it.copy(destination = AppDestination.Camera) }
    }

    fun cycleFlashMode() {
        val next = _uiState.value.camera.flashMode.next()
        cameraEngine.setFlashMode(next)
        _uiState.update { state ->
            state.copy(camera = state.camera.copy(flashMode = next))
        }
        persistAction { preferencesStore.setFlashMode(next) }
    }

    fun switchCameraLens() {
        _uiState.update { state ->
            state.copy(camera = state.camera.copy(cameraLens = state.camera.cameraLens.toggled()))
        }
    }

    fun selectZoom(zoom: Float) {
        cameraEngine.setZoomRatio(zoom)
        _uiState.update { state ->
            state.copy(camera = state.camera.copy(selectedZoom = zoom))
        }
    }

    fun capturePhoto(context: Context) {
        if (_uiState.value.camera.isCapturing) return
        val appContext = context.applicationContext
        val currentSettings = _uiState.value.settings
        val locState = locationEngine.state.value

        if (!currentSettings.allowCaptureWithoutGps && locState.freshFix == null) {
            if (locState.permissionLevel == LocationPermissionLevel.None || !locState.isLocationEnabled) {
                _uiState.update {
                    it.copy(
                        transientMessage = "GPS unavailable — enable location or allow capture without GPS in Settings"
                    )
                }
                return
            }
        }

        if (PhotoStorage.needsLegacyWritePermission(appContext)) {
            _uiState.update {
                it.copy(transientMessage = "Storage permission required on Android 8–9 to save photos")
            }
            return
        }

        _uiState.update { state ->
            state.copy(camera = state.camera.copy(isCapturing = true))
        }

        viewModelScope.launch {
            val captureTimeMillis = System.currentTimeMillis()
            when (val outcome = cameraEngine.captureToTempFile(appContext)) {
                is CaptureOutcome.TempFileReady -> {
                    _uiState.update { state ->
                        state.copy(
                            camera = state.camera.copy(
                                isCapturing = false,
                                latestThumbnail = outcome.thumbnail ?: state.camera.latestThumbnail
                            )
                        )
                    }

                    val snapshot = locationEngine.captureValidatedSnapshot(
                        context = appContext,
                        captureTimeMillis = captureTimeMillis,
                        enableAddressLookup = currentSettings.enableAddressLookup
                    )

                    if (!currentSettings.allowCaptureWithoutGps && snapshot.location == null) {
                        withContext(Dispatchers.IO) { runCatching { outcome.file.delete() } }
                        _uiState.update {
                            it.copy(
                                transientMessage = if (snapshot.timedOut) {
                                    "GPS fix timed out — enable capture without GPS in Settings"
                                } else {
                                    "Waiting for fresh GPS fix"
                                }
                            )
                        }
                        return@launch
                    }

                    val saveResult = processAndSavePhoto(
                        appContext = appContext,
                        rawFile = outcome.file,
                        snapshot = snapshot,
                        settings = currentSettings
                    )

                    when (saveResult) {
                        is StorageSaveResult.Success -> {
                            val gpsNote = when {
                                snapshot.location == null && snapshot.timedOut ->
                                    "Saved without GPS (fix timed out)"
                                snapshot.location == null ->
                                    "Saved without GPS fix"
                                !currentSettings.embedGpsExif ->
                                    "Saved (EXIF GPS embedding off)"
                                else -> {
                                    val accSuffix = snapshot.location.horizontalAccuracyMeters?.let {
                                        " (±${it.roundToInt()} m)"
                                    }.orEmpty()
                                    "Saved with GPS$accSuffix"
                                }
                            }
                            _uiState.update { state ->
                                state.copy(
                                    camera = state.camera.copy(
                                        latestPhotoUri = saveResult.uri,
                                        captureCount = state.camera.captureCount + 1
                                    ),
                                    transientMessage = gpsNote
                                )
                            }
                        }

                        StorageSaveResult.LegacyStoragePermissionRequired -> {
                            _uiState.update {
                                it.copy(transientMessage = "Storage permission required to save into Pictures/GPS Camera")
                            }
                        }

                        is StorageSaveResult.Error -> {
                            _uiState.update {
                                it.copy(transientMessage = saveResult.message)
                            }
                        }
                    }
                }

                is CaptureOutcome.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            camera = state.camera.copy(isCapturing = false),
                            transientMessage = outcome.message
                        )
                    }
                }
            }
        }
    }

    private suspend fun processAndSavePhoto(
        appContext: Context,
        rawFile: File,
        snapshot: ValidatedLocationSnapshot,
        settings: SettingsUiState
    ): StorageSaveResult = withContext(Dispatchers.IO) {
        var watermarkedFile: File? = null
        val exifLocation = if (settings.embedGpsExif) snapshot.location else null
        val captureTimeMillis = snapshot.captureTimeMillis
        try {
            ExifMetadataManager.writeCaptureMetadata(
                jpegFile = rawFile,
                captureTimeMillis = captureTimeMillis,
                location = exifLocation
            )

            val watermarkContent = WatermarkFormatter.buildContent(
                config = settings.watermark,
                snapshot = snapshot
            )

            if (!settings.watermark.enabled || watermarkContent.isEmpty) {
                return@withContext PhotoStorage.saveJpegToMediaStore(
                    context = appContext,
                    sourceJpegFile = rawFile,
                    captureTimeMillis = captureTimeMillis
                )
            }

            var originalSaveResult: StorageSaveResult? = null
            if (settings.saveOriginalWithoutWatermark) {
                originalSaveResult = PhotoStorage.saveJpegToMediaStore(
                    context = appContext,
                    sourceJpegFile = rawFile,
                    captureTimeMillis = captureTimeMillis,
                    filenameSuffix = "_ORIG"
                )
            }

            val wmFile = File.createTempFile("gpscam_wm_", ".jpg", appContext.cacheDir)
            watermarkedFile = wmFile
            val jpegQuality = CameraMath.mapPhotoQuality(settings.photoQuality).jpegQuality
            val rendered = watermarkMutex.withLock {
                WatermarkRenderer.renderToFile(
                    context = appContext,
                    sourceJpegFile = rawFile,
                    destJpegFile = wmFile,
                    content = watermarkContent,
                    config = settings.watermark,
                    jpegQuality = jpegQuality
                )
            }

            if (rendered) {
                ExifMetadataManager.writeWatermarkedMetadata(
                    sourceJpegFile = rawFile,
                    destJpegFile = wmFile,
                    captureTimeMillis = captureTimeMillis,
                    location = exifLocation
                )
                return@withContext PhotoStorage.saveJpegToMediaStore(
                    context = appContext,
                    sourceJpegFile = wmFile,
                    captureTimeMillis = captureTimeMillis
                )
            }

            originalSaveResult ?: PhotoStorage.saveJpegToMediaStore(
                context = appContext,
                sourceJpegFile = rawFile,
                captureTimeMillis = captureTimeMillis
            )
        } finally {
            runCatching { rawFile.delete() }
            runCatching { watermarkedFile?.delete() }
        }
    }

    fun openLatestPhoto(context: Context) {
        val uri = _uiState.value.camera.latestPhotoUri ?: return
        val intent = PhotoStorage.buildViewIntent(uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showTransientMessage("No gallery or photo viewer app available")
        }
    }

    fun requestShareLatestPhoto(context: Context) {
        if (_uiState.value.camera.latestPhotoUri == null) return
        val stripGps = _uiState.value.settings.stripGpsMetadataOnShare
        if (stripGps) {
            executeShareLatestPhoto(context, stripGps = true)
        } else {
            _uiState.update { it.copy(showShareExifWarning = true) }
        }
    }

    fun dismissShareExifWarning() {
        _uiState.update { it.copy(showShareExifWarning = false) }
    }

    fun executeShareLatestPhoto(context: Context, stripGps: Boolean) {
        _uiState.update { it.copy(showShareExifWarning = false) }
        val uri = _uiState.value.camera.latestPhotoUri ?: return
        viewModelScope.launch {
            val shareIntent = PhotoStorage.prepareShareIntent(
                context = context.applicationContext,
                photoUri = uri,
                stripGpsMetadata = stripGps
            )
            if (shareIntent == null) {
                showTransientMessage("Unable to prepare photo for sharing")
                return@launch
            }
            val title = if (stripGps) {
                "Share photo (GPS metadata removed)"
            } else {
                "Share photo (includes EXIF metadata)"
            }
            val chooser = Intent.createChooser(shareIntent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(chooser)
            } catch (_: ActivityNotFoundException) {
                showTransientMessage("No sharing app available")
            }
        }
    }

    fun clearTemporaryCache(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                PhotoStorage.clearShareCache(appContext)
                appContext.cacheDir.listFiles()?.forEach { file ->
                    if (file.name.startsWith("gpscam_")) {
                        runCatching { file.delete() }
                    }
                }
            }
            showTransientMessage("Temporary cache cleared")
        }
    }

    fun cleanupStaleCache(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            val cutoffMs = System.currentTimeMillis() - STALE_CACHE_AGE_MS
            File(appContext.cacheDir, "share").listFiles()?.forEach { file ->
                if (file.lastModified() < cutoffMs) {
                    runCatching { file.delete() }
                }
            }
            appContext.cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("gpscam_") && file.lastModified() < cutoffMs) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(context: Context, level: Int) {
        val appContext = context.applicationContext
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                PhotoStorage.clearShareCache(appContext)
            }
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            _uiState.update { state ->
                if (state.camera.latestThumbnail != null) {
                    state.copy(camera = state.camera.copy(latestThumbnail = null))
                } else {
                    state
                }
            }
        }
    }

    fun resetSettingsToDefaults() {
        _uiState.update { state ->
            state.copy(
                settings = SettingsUiState(),
                transientMessage = "Settings reset to defaults"
            )
        }
        persistAction { preferencesStore.resetToDefaults() }
    }

    fun showTransientMessage(message: String) {
        _uiState.update { it.copy(transientMessage = message) }
    }

    fun consumeTransientMessage() {
        _uiState.update { it.copy(transientMessage = null) }
    }

    fun selectPhotoQuality(quality: PhotoQuality) {
        updateSettings { it.copy(photoQuality = quality) }
    }

    fun setSaveOriginalWithoutWatermark(enabled: Boolean) {
        updateSettings { it.copy(saveOriginalWithoutWatermark = enabled) }
    }

    fun setWatermarkEnabled(enabled: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(enabled = enabled)) }
    }

    fun selectWatermarkStyle(style: WatermarkStyle) {
        updateSettings { it.copy(watermark = it.watermark.copy(style = style)) }
    }

    fun selectWatermarkFont(fontFamily: WatermarkFontFamily) {
        updateSettings { it.copy(watermark = it.watermark.copy(fontFamily = fontFamily)) }
    }

    fun setWatermarkHeadingScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.65f)
        updateSettings { it.copy(watermark = it.watermark.copy(headingScale = clamped)) }
    }

    fun selectWatermarkPosition(position: WatermarkPosition) {
        updateSettings { it.copy(watermark = it.watermark.copy(position = position)) }
    }

    fun setWatermarkBackgroundOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0f, 0.90f)
        updateSettings { it.copy(watermark = it.watermark.copy(backgroundOpacity = clamped)) }
    }

    fun setWatermarkTextShadowEnabled(enabled: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(textShadowEnabled = enabled)) }
    }

    fun setWatermarkLocationVisible(visible: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(showLocationLabel = visible)) }
    }

    fun setWatermarkCoordinatesVisible(visible: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(showCoordinates = visible)) }
    }

    fun setWatermarkDateTimeVisible(visible: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(showDateTime = visible)) }
    }

    fun setWatermarkAccuracyVisible(visible: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(showAccuracy = visible)) }
    }

    fun setWatermarkAltitudeVisible(visible: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(showAltitude = visible)) }
    }

    fun setWatermarkCompassVisible(visible: Boolean) {
        updateSettings { it.copy(watermark = it.watermark.copy(showCompassDirection = visible)) }
    }

    fun setAllowCaptureWithoutGps(allowed: Boolean) {
        updateSettings { it.copy(allowCaptureWithoutGps = allowed) }
    }

    fun setPreferHighAccuracyGps(preferred: Boolean) {
        updateSettings { it.copy(preferHighAccuracyGps = preferred) }
    }

    fun setEnableAddressLookup(enabled: Boolean) {
        updateSettings { it.copy(enableAddressLookup = enabled) }
    }

    fun setEmbedGpsExif(enabled: Boolean) {
        updateSettings { it.copy(embedGpsExif = enabled) }
    }

    fun setStripGpsMetadataOnShare(strip: Boolean) {
        updateSettings { it.copy(stripGpsMetadataOnShare = strip) }
    }

    private fun updateSettings(transform: (SettingsUiState) -> SettingsUiState) {
        _uiState.update { state ->
            state.copy(settings = transform(state.settings))
        }
        persistAction { preferencesStore.updateSettings(transform) }
    }

    private fun persistAction(block: suspend () -> Unit) {
        if (preferencesStore is InMemoryPreferencesStore) return
        viewModelScope.launch {
            block()
        }
    }

    companion object {
        private const val STALE_CACHE_AGE_MS = 5 * 60 * 1000L

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(
                        preferencesStore = UserPreferencesRepository.getInstance(appContext)
                    ) as T
                }
            }
        }
    }
}
