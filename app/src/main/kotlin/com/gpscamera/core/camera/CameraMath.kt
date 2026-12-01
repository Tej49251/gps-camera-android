package com.gpscamera.core.camera

import android.view.Surface
import androidx.camera.core.ImageCapture
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import kotlin.math.roundToInt

data class CaptureQualitySpec(
    val captureMode: Int,
    val jpegQuality: Int
)

object CameraMath {

    fun mapPhotoQuality(quality: PhotoQuality): CaptureQualitySpec = when (quality) {
        PhotoQuality.High -> CaptureQualitySpec(
            captureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY,
            jpegQuality = 95
        )
        PhotoQuality.Balanced -> CaptureQualitySpec(
            captureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY,
            jpegQuality = 88
        )
        PhotoQuality.StorageSaver -> CaptureQualitySpec(
            captureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY,
            jpegQuality = 78
        )
    }

    fun mapFlashMode(mode: FlashMode): Int = when (mode) {
        FlashMode.Auto -> ImageCapture.FLASH_MODE_AUTO
        FlashMode.On -> ImageCapture.FLASH_MODE_ON
        FlashMode.Off -> ImageCapture.FLASH_MODE_OFF
    }

    fun clampZoom(requested: Float, minZoom: Float, maxZoom: Float): Float {
        val safeMax = maxOf(minZoom, maxZoom)
        return requested.coerceIn(minZoom, safeMax)
    }

    fun buildZoomPresets(minZoom: Float, maxZoom: Float): List<Float> {
        val presets = buildList {
            if (minZoom <= 0.65f) {
                add(0.6f)
            } else if (minZoom < 0.95f) {
                add(((minZoom * 10f).roundToInt() / 10f))
            }
            add(1.0f)
            if (maxZoom >= 2.0f) {
                add(2.0f)
            }
        }
        return presets.distinct()
    }

    fun calculateSampleSize(width: Int, height: Int, targetPx: Int): Int {
        if (width <= 0 || height <= 0 || targetPx <= 0) return 1
        var inSampleSize = 1
        val maxDimension = maxOf(width, height)
        while ((maxDimension / inSampleSize) > targetPx * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    fun orientationDegreesToSurfaceRotation(degrees: Int): Int {
        if (degrees < 0) return Surface.ROTATION_0
        return when {
            degrees in 45..134 -> Surface.ROTATION_270
            degrees in 135..224 -> Surface.ROTATION_180
            degrees in 225..314 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
    }
}
