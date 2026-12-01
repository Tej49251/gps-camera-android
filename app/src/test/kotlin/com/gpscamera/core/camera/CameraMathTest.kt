package com.gpscamera.core.camera

import android.view.Surface
import androidx.camera.core.ImageCapture
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraMathTest {
    @Test
    fun mapPhotoQualityMapsExpectedCaptureModes() {
        val high = CameraMath.mapPhotoQuality(PhotoQuality.High)
        assertEquals(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY, high.captureMode)
        assertEquals(95, high.jpegQuality)

        val balanced = CameraMath.mapPhotoQuality(PhotoQuality.Balanced)
        assertEquals(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY, balanced.captureMode)
        assertEquals(88, balanced.jpegQuality)

        val saver = CameraMath.mapPhotoQuality(PhotoQuality.StorageSaver)
        assertEquals(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY, saver.captureMode)
        assertEquals(78, saver.jpegQuality)
    }

    @Test
    fun mapFlashModeMapsAllModes() {
        assertEquals(ImageCapture.FLASH_MODE_AUTO, CameraMath.mapFlashMode(FlashMode.Auto))
        assertEquals(ImageCapture.FLASH_MODE_ON, CameraMath.mapFlashMode(FlashMode.On))
        assertEquals(ImageCapture.FLASH_MODE_OFF, CameraMath.mapFlashMode(FlashMode.Off))
    }

    @Test
    fun clampZoomRespectsBounds() {
        assertEquals(0.6f, CameraMath.clampZoom(0.2f, 0.6f, 4.0f))
        assertEquals(2.5f, CameraMath.clampZoom(2.5f, 0.6f, 4.0f))
        assertEquals(4.0f, CameraMath.clampZoom(8.0f, 0.6f, 4.0f))
    }

    @Test
    fun buildZoomPresetsAdaptsToDeviceSupport() {
        assertEquals(listOf(0.6f, 1.0f, 2.0f), CameraMath.buildZoomPresets(0.6f, 4.0f))
        assertEquals(listOf(1.0f, 2.0f), CameraMath.buildZoomPresets(1.0f, 4.0f))
        assertEquals(listOf(1.0f), CameraMath.buildZoomPresets(1.0f, 1.5f))
        assertEquals(listOf(0.8f, 1.0f, 2.0f), CameraMath.buildZoomPresets(0.8f, 3.0f))
    }

    @Test
    fun calculateSampleSizeProducesPowerOfTwo() {
        assertEquals(16, CameraMath.calculateSampleSize(4000, 3000, 128))
        assertEquals(1, CameraMath.calculateSampleSize(200, 150, 128))
        assertEquals(1, CameraMath.calculateSampleSize(0, 0, 128))
    }

    @Test
    fun orientationDegreesMapToExpectedSurfaceRotation() {
        assertEquals(Surface.ROTATION_0, CameraMath.orientationDegreesToSurfaceRotation(0))
        assertEquals(Surface.ROTATION_270, CameraMath.orientationDegreesToSurfaceRotation(90))
        assertEquals(Surface.ROTATION_180, CameraMath.orientationDegreesToSurfaceRotation(180))
        assertEquals(Surface.ROTATION_90, CameraMath.orientationDegreesToSurfaceRotation(270))
        assertEquals(Surface.ROTATION_0, CameraMath.orientationDegreesToSurfaceRotation(-1))
    }
}
