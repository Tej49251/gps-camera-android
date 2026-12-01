package com.gpscamera

import com.gpscamera.core.common.AppDestination
import com.gpscamera.core.common.CameraLens
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkTextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainViewModelTest {
    @Test
    fun navigationSwitchesBetweenCameraAndSettings() {
        val viewModel = MainViewModel()
        assertEquals(AppDestination.Camera, viewModel.uiState.value.destination)

        viewModel.openSettings()
        assertEquals(AppDestination.Settings, viewModel.uiState.value.destination)

        viewModel.navigateToCamera()
        assertEquals(AppDestination.Camera, viewModel.uiState.value.destination)
    }

    @Test
    fun cameraControlsCycleAndUpdateState() {
        val viewModel = MainViewModel()
        assertEquals(FlashMode.Auto, viewModel.uiState.value.camera.flashMode)

        viewModel.cycleFlashMode()
        assertEquals(FlashMode.On, viewModel.uiState.value.camera.flashMode)
        viewModel.cycleFlashMode()
        assertEquals(FlashMode.Off, viewModel.uiState.value.camera.flashMode)
        viewModel.cycleFlashMode()
        assertEquals(FlashMode.Auto, viewModel.uiState.value.camera.flashMode)

        assertEquals(CameraLens.Rear, viewModel.uiState.value.camera.cameraLens)
        viewModel.switchCameraLens()
        assertEquals(CameraLens.Front, viewModel.uiState.value.camera.cameraLens)

        viewModel.selectZoom(2.0f)
        assertEquals(2.0f, viewModel.uiState.value.camera.selectedZoom)
    }

    @Test
    fun settingsUpdatesReflectInState() {
        val viewModel = MainViewModel()

        viewModel.selectPhotoQuality(PhotoQuality.Balanced)
        assertEquals(PhotoQuality.Balanced, viewModel.uiState.value.settings.photoQuality)

        viewModel.setWatermarkEnabled(false)
        assertFalse(viewModel.uiState.value.settings.watermark.enabled)

        viewModel.selectWatermarkPosition(WatermarkPosition.BottomRight)
        assertEquals(WatermarkPosition.BottomRight, viewModel.uiState.value.settings.watermark.position)

        viewModel.selectWatermarkTextSize(WatermarkTextSize.Large)
        assertEquals(WatermarkTextSize.Large, viewModel.uiState.value.settings.watermark.textSize)

        viewModel.setWatermarkAltitudeVisible(true)
        assertTrue(viewModel.uiState.value.settings.watermark.showAltitude)

        viewModel.setEmbedGpsExif(false)
        assertFalse(viewModel.uiState.value.settings.embedGpsExif)

        viewModel.setStripGpsMetadataOnShare(false)
        assertFalse(viewModel.uiState.value.settings.stripGpsMetadataOnShare)

        viewModel.resetSettingsToDefaults()
        assertEquals(PhotoQuality.High, viewModel.uiState.value.settings.photoQuality)
        assertTrue(viewModel.uiState.value.settings.embedGpsExif)
        assertTrue(viewModel.uiState.value.settings.stripGpsMetadataOnShare)
    }
}
