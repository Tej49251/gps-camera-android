package com.gpscamera.feature.camera

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.gpscamera.core.common.CameraLens
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.GpsSignalQuality

@Immutable
data class CameraUiState(
    val flashMode: FlashMode = FlashMode.Auto,
    val cameraLens: CameraLens = CameraLens.Rear,
    val selectedZoom: Float = 1.0f,
    val zoomPresets: List<Float> = listOf(1.0f),
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val hasFlashUnit: Boolean = true,
    val isCameraBound: Boolean = false,
    val isCapturing: Boolean = false,
    val cameraError: String? = null,
    val gpsQuality: GpsSignalQuality = GpsSignalQuality.Acquiring,
    val accuracyMeters: Int? = null,
    val latestThumbnail: ImageBitmap? = null,
    val latestPhotoUri: Uri? = null,
    val captureCount: Int = 0
)
