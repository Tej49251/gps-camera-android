package com.gpscamera.feature.settings

import androidx.compose.runtime.Immutable
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkConfig

@Immutable
data class SettingsUiState(
    val photoQuality: PhotoQuality = PhotoQuality.High,
    val watermark: WatermarkConfig = WatermarkConfig(),
    val saveOriginalWithoutWatermark: Boolean = true,
    val allowCaptureWithoutGps: Boolean = true,
    val preferHighAccuracyGps: Boolean = true,
    val enableAddressLookup: Boolean = true,
    val embedGpsExif: Boolean = true,
    val stripGpsMetadataOnShare: Boolean = true,
    val appVersion: String = "1.0.0"
)
