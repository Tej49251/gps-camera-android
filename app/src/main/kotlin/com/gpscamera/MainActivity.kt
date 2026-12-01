package com.gpscamera

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpscamera.core.common.AppDestination
import com.gpscamera.design.theme.GpsCameraTheme
import com.gpscamera.feature.camera.CameraScreen
import com.gpscamera.feature.settings.SettingsScreen

class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            GpsCameraTheme {
                LaunchedEffect(mainViewModel) {
                    mainViewModel.observePreferences()
                    mainViewModel.cleanupStaleCache(applicationContext)
                }
                val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()

                Crossfade(
                    targetState = uiState.destination,
                    animationSpec = tween(durationMillis = 160),
                    label = "rootDestination"
                ) { destination ->
                    when (destination) {
                        AppDestination.Camera -> {
                            CameraScreen(
                                uiState = uiState.camera,
                                photoQuality = uiState.settings.photoQuality,
                                watermarkConfig = uiState.settings.watermark,
                                preferHighAccuracyGps = uiState.settings.preferHighAccuracyGps,
                                enableAddressLookup = uiState.settings.enableAddressLookup,
                                allowCaptureWithoutGps = uiState.settings.allowCaptureWithoutGps,
                                cameraEngine = mainViewModel.cameraEngine,
                                locationEngine = mainViewModel.locationEngine,
                                showShareExifWarning = uiState.showShareExifWarning,
                                transientMessage = uiState.transientMessage,
                                onConsumeTransientMessage = mainViewModel::consumeTransientMessage,
                                onShowMessage = mainViewModel::showTransientMessage,
                                onCycleFlash = mainViewModel::cycleFlashMode,
                                onSwitchLens = mainViewModel::switchCameraLens,
                                onSelectZoom = mainViewModel::selectZoom,
                                onShutterClick = { mainViewModel.capturePhoto(this@MainActivity) },
                                onThumbnailClick = { mainViewModel.openLatestPhoto(this@MainActivity) },
                                onShareLatestPhoto = { mainViewModel.requestShareLatestPhoto(this@MainActivity) },
                                onShareConfirmedStripGps = {
                                    mainViewModel.executeShareLatestPhoto(this@MainActivity, stripGps = true)
                                },
                                onShareConfirmedIncludeExif = {
                                    mainViewModel.executeShareLatestPhoto(this@MainActivity, stripGps = false)
                                },
                                onDismissShareWarning = mainViewModel::dismissShareExifWarning,
                                onOpenSettings = mainViewModel::openSettings
                            )
                        }

                        AppDestination.Settings -> {
                            SettingsScreen(
                                uiState = uiState.settings,
                                transientMessage = uiState.transientMessage,
                                onConsumeTransientMessage = mainViewModel::consumeTransientMessage,
                                onNavigateBack = mainViewModel::navigateToCamera,
                                onSelectPhotoQuality = mainViewModel::selectPhotoQuality,
                                onToggleSaveOriginal = mainViewModel::setSaveOriginalWithoutWatermark,
                                onToggleWatermarkEnabled = mainViewModel::setWatermarkEnabled,
                                onSelectWatermarkStyle = mainViewModel::selectWatermarkStyle,
                                onSelectWatermarkFont = mainViewModel::selectWatermarkFont,
                                onChangeHeadingScale = mainViewModel::setWatermarkHeadingScale,
                                onSelectWatermarkPosition = mainViewModel::selectWatermarkPosition,
                                onChangeBackgroundOpacity = mainViewModel::setWatermarkBackgroundOpacity,
                                onToggleTextShadow = mainViewModel::setWatermarkTextShadowEnabled,
                                onToggleWatermarkLocation = mainViewModel::setWatermarkLocationVisible,
                                onToggleWatermarkCoordinates = mainViewModel::setWatermarkCoordinatesVisible,
                                onToggleWatermarkDateTime = mainViewModel::setWatermarkDateTimeVisible,
                                onToggleWatermarkAccuracy = mainViewModel::setWatermarkAccuracyVisible,
                                onToggleWatermarkAltitude = mainViewModel::setWatermarkAltitudeVisible,
                                onToggleWatermarkCompass = mainViewModel::setWatermarkCompassVisible,
                                onToggleAllowCaptureWithoutGps = mainViewModel::setAllowCaptureWithoutGps,
                                onToggleHighAccuracyGps = mainViewModel::setPreferHighAccuracyGps,
                                onToggleAddressLookup = mainViewModel::setEnableAddressLookup,
                                onToggleEmbedGpsExif = mainViewModel::setEmbedGpsExif,
                                onToggleStripMetadataOnShare = mainViewModel::setStripGpsMetadataOnShare,
                                onClearTemporaryCache = {
                                    mainViewModel.clearTemporaryCache(this@MainActivity)
                                },
                                onResetSettings = mainViewModel::resetSettingsToDefaults
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        mainViewModel.onTrimMemory(this, level)
    }
}
